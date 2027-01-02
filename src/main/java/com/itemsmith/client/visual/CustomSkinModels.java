package com.itemsmith.client.visual;

import com.itemsmith.Itemsmith;
import com.itemsmith.visual.ItemSkin;
import com.itemsmith.visual.model.ModelData;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The server's models on the client.
 *
 * <p>They arrive after resources are baked, so their textures cannot join the item atlas.
 * Each texture is its own dynamic texture, and the model is one render pass per texture.
 * Display transforms are borrowed from a shipped weapon: the grip of every model sits
 * at the same point, so the hands need nothing more, and the other places scale it to fit.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class CustomSkinModels {

    private CustomSkinModels() {}

    private static final Map<String, BakedModel> MODELS = new HashMap<>();
    private static final Map<String, ItemSkin> SKINS = new LinkedHashMap<>();
    private static final List<ResourceLocation> TEXTURES = new ArrayList<>();

    @Nullable
    static BakedModel get(ItemSkin skin) {
        return MODELS.get(skin.id());
    }

    /** Writes the vertices of a model that has a mesh; false when it has none. */
    public static boolean draw(BakedModel model, PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
        QuadMesh mesh = model instanceof Pass pass ? pass.mesh : SkinModels.mesh(model);
        if (mesh == null) return false;

        mesh.draw(pose, out, light, overlay);
        return true;
    }

    /** One payload from the server; must run on the client thread. */
    public static void accept(String name, byte[] bytes) {
        if (name.isEmpty()) {
            TEXTURES.forEach(Minecraft.getInstance().getTextureManager()::release);
            TEXTURES.clear();
            MODELS.clear();
            SKINS.clear();
            ItemSkin.replaceCustom(List.of());
            return;
        }
        try {
            ModelData data = ModelData.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes)));
            MODELS.put(name, build(name, data));
            SKINS.put(name, ItemSkin.custom(name, data.bottom(), data.height()));
            ItemSkin.replaceCustom(new ArrayList<>(SKINS.values()));
        } catch (IOException | RuntimeException e) {
            Itemsmith.LOGGER.warn("[Itemsmith] Server model {} could not be read: {}", name, e.getMessage());
        }
    }

    private static BakedModel build(String name, ModelData data) throws IOException {
        List<BakedModel> passes = new ArrayList<>();
        for (int texture = 0; texture < data.textures().size(); texture++) {
            passes.add(pass(name + "/" + texture, data.textures().get(texture), data, texture, false));
        }
        if (data.glow().length > 0) {
            passes.add(pass(name + "/glow", data.glow(), data, 0, true));
        }
        return new Outer(List.copyOf(passes), data.bottom(), data.height());
    }

    private static Pass pass(String path, byte[] png, ModelData data, int texture, boolean glow)
            throws IOException {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, "server_model/" + path);
        NativeImage image = NativeImage.read(png);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        TEXTURES.add(location);

        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(MissingTextureAtlasSprite.getLocation());
        List<BakedQuad> quads = new ArrayList<>();
        for (int i = 0; i < data.quads().size(); i++) {
            // Most faces of a model have nothing lit on them: drawing those again shows nothing.
            if (data.quadTextures()[i] == texture && (!glow || lit(image, data.quads().get(i)))) {
                quads.add(bake(data.quads().get(i), sprite, glow));
            }
        }
        return new Pass(quads, RenderType.entityCutoutNoCull(location));
    }

    /** Whether any pixel under the face would survive the cutout. */
    private static boolean lit(NativeImage image, float[] quad) {
        float minU = Math.min(quad[3], quad[13]);
        float maxU = Math.max(quad[3], quad[13]);
        float minV = Math.min(quad[4], quad[14]);
        float maxV = Math.max(quad[4], quad[14]);

        int right = Math.min(image.getWidth() - 1, (int) Math.ceil(maxU * image.getWidth()) - 1);
        int bottom = Math.min(image.getHeight() - 1, (int) Math.ceil(maxV * image.getHeight()) - 1);
        for (int y = Math.max(0, (int) (minV * image.getHeight())); y <= bottom; y++) {
            for (int x = Math.max(0, (int) (minU * image.getWidth())); x <= right; x++) {
                if ((image.getPixelRGBA(x, y) >>> 24) > 25) return true;
            }
        }
        return false;
    }

    private static BakedQuad bake(float[] quad, TextureAtlasSprite sprite, boolean glow) {
        Vector3f first = new Vector3f(quad[0], quad[1], quad[2]);
        Vector3f normal = new Vector3f(quad[5], quad[6], quad[7]).sub(first)
                .cross(new Vector3f(quad[10], quad[11], quad[12]).sub(first));
        if (normal.lengthSquared() > 0) normal.normalize();

        // The glow copy sits a hair above the face it lights, so the two never fight.
        float lift = glow ? 0.00125F : 0.0F;
        int packed = (Math.round(normal.x * 127) & 255)
                | (Math.round(normal.y * 127) & 255) << 8
                | (Math.round(normal.z * 127) & 255) << 16;

        int[] vertices = new int[32];
        for (int corner = 0; corner < 4; corner++) {
            int in = corner * 5;
            int out = corner * 8;
            vertices[out] = Float.floatToRawIntBits(quad[in] + normal.x * lift);
            vertices[out + 1] = Float.floatToRawIntBits(quad[in + 1] + normal.y * lift);
            vertices[out + 2] = Float.floatToRawIntBits(quad[in + 2] + normal.z * lift);
            vertices[out + 3] = -1;
            vertices[out + 4] = Float.floatToRawIntBits(quad[in + 3]);
            vertices[out + 5] = Float.floatToRawIntBits(quad[in + 4]);
            vertices[out + 6] = glow ? LightTexture.FULL_BRIGHT : 0;
            vertices[out + 7] = packed;
        }
        return new BakedQuad(vertices, -1, Direction.getNearest(normal.x, normal.y, normal.z), sprite, !glow);
    }

    private static BakedModel template() {
        return Minecraft.getInstance().getModelManager()
                .getModel(SkinModels.location(ItemSkin.BRAISE));
    }

    /** What the two kinds of model below have in common. */
    private abstract static class Flat implements BakedModel {
        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return true;
        }

        @Override
        public boolean usesBlockLight() {
            return template().usesBlockLight();
        }

        @Override
        public boolean isCustomRenderer() {
            return false;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return template().getParticleIcon();
        }

        @Override
        @SuppressWarnings("deprecation")
        public ItemTransforms getTransforms() {
            return template().getTransforms();
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }
    }

    private static final class Outer extends Flat {
        private final List<BakedModel> passes;

        private final float bottom;
        private final float height;

        Outer(List<BakedModel> passes, float bottom, float height) {
            this.passes = passes;
            this.bottom = bottom;
            this.height = height;
        }

        /** The hands keep the model at its size; everywhere else it is centred and made to fit. */
        @Override
        @SuppressWarnings("deprecation")
        public ItemTransforms getTransforms() {
            ItemTransforms base = template().getTransforms();
            return new ItemTransforms(base.thirdPersonLeftHand, base.thirdPersonRightHand,
                    base.firstPersonLeftHand, base.firstPersonRightHand,
                    fitted(base.head), fitted(base.gui), fitted(base.ground), fitted(base.fixed));
        }

        /** The shipped transforms suit a model two blocks tall standing on the floor. */
        private ItemTransform fitted(ItemTransform t) {
            float k = Math.min(1.0F, 2.0F / height);
            float centre = bottom + height / 2;
            Vector3f shift = new Vector3f(0.0F, t.scale.y() * (0.5F - k * (centre - 0.5F)), 0.0F)
                    .rotate(new Quaternionf().rotationXYZ((float) Math.toRadians(t.rotation.x()),
                            (float) Math.toRadians(t.rotation.y()), (float) Math.toRadians(t.rotation.z())));
            return new ItemTransform(new Vector3f(t.rotation), shift.add(t.translation),
                    new Vector3f(t.scale).mul(k), new Vector3f(t.rightRotation));
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return passes;
        }
    }

    private static final class Pass extends Flat {
        private final List<BakedQuad> quads;
        private final QuadMesh mesh;
        private final RenderType type;

        Pass(List<BakedQuad> quads, RenderType type) {
            this.quads = quads;
            this.mesh = QuadMesh.accepts(quads) ? new QuadMesh(quads) : null;
            this.type = type;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            return side == null ? quads : List.of();
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return List.of(type);
        }
    }
}
