package com.itemsmith.client.visual;

import com.itemsmith.visual.AuraStorage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Measures where a held item is, by walking the same transforms that draw it.
 *
 * <p>Draws nothing. It sits in the render pipeline purely to read a matrix: the transform
 * chain below is copied step for step from {@code ItemInHandLayer} and {@code ItemRenderer},
 * so the point it arrives at is not an estimate of where the item is -- it is where the item
 * is, animation and all.</p>
 *
 * <p>The particles are still spawned on a tick rather than here. A frame is the wrong unit
 * for emitting anything: it would tie how thick an aura looks to how fast the machine is.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class ItemAuraLayer<T extends AbstractClientPlayer, M extends EntityModel<T> & net.minecraft.client.model.ArmedModel>
        extends RenderLayer<T, M> {

    public ItemAuraLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int packedLight,
                       T player, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {

        // The cheap gate first. This runs for every rendered player, every frame, and almost
        // none of them are holding anything the editor has touched.
        capture(poseStack, player, player.getMainHandItem(), true);
        capture(poseStack, player, player.getOffhandItem(), false);
    }

    private void capture(PoseStack poseStack, T player, ItemStack stack, boolean mainHand) {
        if (!AuraStorage.mayHaveAura(stack)) return;

        HumanoidArm arm = mainHand ? player.getMainArm() : player.getMainArm().getOpposite();
        boolean left = arm == HumanoidArm.LEFT;

        poseStack.pushPose();
        try {
            // -- ItemInHandLayer.renderArmWithItem, verbatim ---------------------
            if (getParentModel() instanceof HumanoidModel<?> humanoid) {
                humanoid.translateToHand(arm, poseStack);
            } else {
                getParentModel().translateToHand(arm, poseStack);
            }
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            poseStack.translate((left ? -1 : 1) / 16.0F, 0.125F, -0.625F);

            // -- ItemRenderer.render, as far as the display transform ------------
            var model = Minecraft.getInstance().getItemRenderer()
                    .getModel(stack, player.level(), player, player.getId());

            model.applyTransform(left
                            ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                            : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    poseStack, left);
            poseStack.translate(-0.5F, -0.5F, -0.5F);

            record(poseStack.last().pose(), player, stack, mainHand);
        } finally {
            poseStack.popPose();
        }
    }

    /**
     * Reads the item's placement out of the finished matrix.
     *
     * <p>An item model is a unit cube in its own space, and a handheld one is drawn along the
     * diagonal of that cube -- which is why a sword's tip is a corner and not a face. Two
     * corners give the blade; their midpoint gives the middle of the item and the distance
     * between them gives its length, all in world units, without a constant anywhere.</p>
     */
    private void record(Matrix4f pose, T player, ItemStack stack, boolean mainHand) {
        // Every skin knows its own long axis, measured from its boxes at import time. A plain
        // item is a sprite, whose blade runs along the model-space diagonal. Measuring the
        // wrong pair puts the figure across the weapon instead of along it, which is the one
        // error this whole layer exists to remove.
        com.itemsmith.visual.ItemSkin skin = com.itemsmith.visual.SkinStorage.read(stack);
        float[] h = skin != null ? skin.hilt() : new float[]{0.15F, 0.15F, 0.5F};
        float[] t = skin != null ? skin.tip() : new float[]{0.85F, 0.85F, 0.5F};

        Vec3 hilt = at(pose, h[0], h[1], h[2]);
        Vec3 tip = at(pose, t[0], t[1], t[2]);

        Vec3 along = tip.subtract(hilt);
        double length = along.length();
        if (length < 1.0E-4D) return;

        // The pose is relative to the camera, which is where the whole scene is drawn from.
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 centre = hilt.add(along.scale(0.5D)).add(camera);

        HeldItemTracker.record(player.getUUID(), mainHand, new HeldItemTracker(
                centre, along.scale(1 / length), length,
                player.level().getGameTime()));
    }

    private static Vec3 at(Matrix4f pose, float x, float y, float z) {
        Vector4f point = pose.transform(new Vector4f(x, y, z, 1.0F));
        return new Vec3(point.x(), point.y(), point.z());
    }
}
