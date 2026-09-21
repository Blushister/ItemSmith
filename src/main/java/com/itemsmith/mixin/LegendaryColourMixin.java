package com.itemsmith.mixin;

import com.itemsmith.compat.legendarytooltips.LegendaryTooltipsBridge;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Gives an Itemsmith item its own colours in a Legendary Tooltips window.
 *
 * <p>This replaces an integration that never worked. Legendary Tooltips publishes four static
 * setters named {@code setCurrentTooltipBorderStart} and so on, and Itemsmith called them,
 * believing them to be an input. They are not: its own colour event calls them, to record what
 * it has already decided, and nothing reads them back. Every colour Itemsmith pushed through
 * them was overwritten a moment later by the rarity's.</p>
 *
 * <p>The colour event is the real decision, so that is where this substitutes -- at its
 * return, for Itemsmith items only, whichever mod is drawing the window. When Legendary
 * Tooltips owns it the frame comes out in the item's colour, which is what the editor's
 * picker has been promising; when Itemsmith owns it the background and border match the panel
 * drawn inside them instead of the item's loot rarity.</p>
 */
@Mixin(targets = "com.anthonyhilyard.legendarytooltips.LegendaryTooltips", remap = false)
public abstract class LegendaryColourMixin {

    @Inject(method = "onTooltipColorEvent", at = @At("RETURN"), cancellable = true, remap = false)
    private static void itemsmith$useOurColours(ItemStack stack, GuiGraphics graphics,
                                                int x, int y, Font font,
                                                int background, int borderStart, int borderEnd,
                                                int unused,
                                                List<ClientTooltipComponent> components,
                                                boolean comparison, int index,
                                                CallbackInfoReturnable<Object> callback) {
        Object ours = LegendaryTooltipsBridge.colours(stack, callback.getReturnValue());
        if (ours != null) callback.setReturnValue(ours);
    }
}
