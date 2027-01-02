package com.itemsmith.mixin;

import com.itemsmith.client.visual.CustomSkinModels;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the models of this mod, shipped or sent by a server, from their mesh instead of quad by quad.
 *
 * <p>The higher priority puts this ahead of renderers that take the same method over.</p>
 */
@Mixin(value = ItemRenderer.class, priority = 1100)
public abstract class SkinModelDrawMixin {

    @Inject(method = "renderModelLists", at = @At("HEAD"), cancellable = true)
    private void itemsmith$drawMesh(BakedModel model, ItemStack stack, int light, int overlay,
                                    PoseStack poses, VertexConsumer buffer, CallbackInfo callback) {
        if (CustomSkinModels.draw(model, poses.last(), buffer, light, overlay)) callback.cancel();
    }
}
