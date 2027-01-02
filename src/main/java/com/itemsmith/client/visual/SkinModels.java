package com.itemsmith.client.visual;

import com.itemsmith.Itemsmith;
import com.itemsmith.visual.ItemSkin;
import com.itemsmith.visual.SkinStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Swaps a skinned item's model for the skin, whatever the item underneath.
 *
 * <p>The obvious route -- {@code custom_model_data} overrides in the base item's model file --
 * needs a model file per base item, so a skin would work on a diamond sword and not on a
 * stick, and would fight any other mod that touched the same file. Instead every item model
 * is wrapped once at bake time, and the wrapper's override list asks the stack whether it
 * wears a skin before falling through to whatever the item would have done. Any base item,
 * no vanilla file touched, nothing to conflict with.</p>
 *
 * <p>The question is asked on the render hot path, for every item drawn. It is one component
 * lookup and one key check on an unsafe tag view, which is the same gate the aura uses on
 * every stack in range; anything costlier here would show up as frame time.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class SkinModels {

    private SkinModels() {}

    /** Baked skin models, resolved once per bake and dropped when the next bake starts. */
    private static final Map<ItemSkin, BakedModel> BAKED = new HashMap<>();

    /** Of the shipped models in {@link #BAKED}, those that can be drawn from a mesh. */
    private static final Map<BakedModel, QuadMesh> MESHES = new IdentityHashMap<>();

    @Nullable
    static QuadMesh mesh(BakedModel model) {
        return MESHES.get(model);
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(SkinModels::onRegisterAdditional);
        // First of all the bake listeners, so that a mod which wraps its own items (Create does,
        // and casts them back) ends up outside our wrapper rather than inside it.
        modBus.addListener(EventPriority.HIGHEST, SkinModels::onModifyBakingResult);
    }

    /** Our models are not bound to any item, so the bakery has to be told they exist. */
    private static void onRegisterAdditional(ModelEvent.RegisterAdditional event) {
        for (ItemSkin skin : ItemSkin.ALL) {
            event.register(location(skin));
        }
    }

    /**
     * Wraps every inventory model.
     *
     * <p>Only the {@code inventory} variant: block state models never render as a stack, and
     * wrapping them would be work for nothing on every block in the world.</p>
     */
    private static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        BAKED.clear();
        MESHES.clear();

        event.getModels().replaceAll((key, model) ->
                ModelResourceLocation.INVENTORY_VARIANT.equals(key.variant())
                        ? new SkinAware(model)
                        : model);
    }

    static ModelResourceLocation location(ItemSkin skin) {
        return ModelResourceLocation.standalone(
                ResourceLocation.fromNamespaceAndPath(Itemsmith.MOD_ID, skin.modelPath()));
    }

    /** The baked skin, or null when it failed to bake -- in which case the item stays itself. */
    @Nullable
    private static BakedModel bakedFor(ItemSkin skin) {
        // Not cached here: the server's set changes while the game runs.
        if (!skin.builtIn()) return CustomSkinModels.get(skin);

        return BAKED.computeIfAbsent(skin, key -> {
            BakedModel model = Minecraft.getInstance().getModelManager().getModel(location(key));
            // The manager hands back the missing-texture model rather than null; that is the
            // chequerboard, and an unskinned item is better than a chequered one.
            if (model == Minecraft.getInstance().getModelManager().getMissingModel()) return null;

            List<BakedQuad> quads = quads(model);
            if (QuadMesh.accepts(quads)) MESHES.put(model, new QuadMesh(quads));
            return model;
        });
    }

    /** Every quad, in the order and with the seed the item renderer asks for them. */
    private static List<BakedQuad> quads(BakedModel model) {
        RandomSource random = RandomSource.create();
        List<BakedQuad> quads = new ArrayList<>();
        for (Direction side : Direction.values()) {
            random.setSeed(42L);
            quads.addAll(model.getQuads(null, side, random));
        }
        random.setSeed(42L);
        quads.addAll(model.getQuads(null, null, random));
        return quads;
    }

    /** An item model that defers to the skin when the stack wears one. */
    @OnlyIn(Dist.CLIENT)
    private static final class SkinAware extends BakedModelWrapper<BakedModel> {

        private final ItemOverrides overrides;

        SkinAware(BakedModel original) {
            super(original);
            this.overrides = new SkinOverrides(original.getOverrides());
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }

    /**
     * The override list that asks the stack first.
     *
     * <p>Built on the empty override list rather than by copying the original's entries: the
     * original is kept and consulted after our check, so nothing it did is lost, and nothing
     * about its internals has to be understood here.</p>
     */
    @OnlyIn(Dist.CLIENT)
    private static final class SkinOverrides extends ItemOverrides {

        private final ItemOverrides original;

        SkinOverrides(ItemOverrides original) {
            // The protected no-arg constructor: the same one EMPTY is built with. It creates a
            // list with nothing in it, which is all this needs -- the real entries live in the
            // original, consulted after our check.
            super();
            this.original = original;
        }

        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                                  @Nullable LivingEntity entity, int seed) {
            ItemSkin skin = SkinStorage.read(stack);
            if (skin != null) {
                BakedModel baked = bakedFor(skin);
                if (baked != null) return baked;
            }
            return original.resolve(model, stack, level, entity, seed);
        }
    }
}
