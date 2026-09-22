package com.itemsmith.mixin;

import com.itemsmith.compat.TooltipHosts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps Legendary Tooltips' name separator out of a stack Itemsmith has rearranged.
 *
 * <p>That mod draws a line under what it counts as the title, counting lines from the top of
 * the tooltip. The count is right until something moves: a panel that puts a picture or a row
 * of tags above the name leaves it pointing at the wrong row, and the line comes out drawn
 * across an attribute halfway down the window.</p>
 *
 * <p>Separate from the mixin that stops its frame, and deliberately so. Both are drawn by the
 * same method, the separator first and the frame after a check on which frame was chosen, so
 * cancelling that method to be rid of one takes the other with it. An item handed to Legendary
 * Tooltips is one that wants its frame; it is only the separator that has to go, and the panel
 * is drawing rules of its own in any case.</p>
 */
@Mixin(targets = "com.anthonyhilyard.legendarytooltips.tooltip.TooltipDecor", remap = false)
public abstract class LegendarySeparatorMixin {

    @Inject(method = "drawSeparator", at = @At("HEAD"), cancellable = true, remap = false)
    private static void itemsmith$leaveTheRulesToThePanel(CallbackInfo callback) {
        if (TooltipHosts.arrangesRows()) callback.cancel();
    }
}
