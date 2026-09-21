package com.itemsmith.mixin;

import com.itemsmith.compat.legendarytooltips.LegendaryTooltipsBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops Legendary Tooltips drawing on a window it does not own.
 *
 * <p>Returning its own {@code NO_BORDER} from the frame lookup was not enough, and the reason
 * is plain in its bytecode: {@code drawBorder} draws the name separator first and only then
 * checks the frame index, returning early for {@code STANDARD_BORDER} and {@code NO_BORDER}.
 * So the ornate frame went away and the separator stayed -- the line that appeared under the
 * title of a panel that had already drawn its own rule.</p>
 *
 * <p>Cancelling the method outright is the only way to take both. The decision cannot be made
 * from here, because one of the method's parameters is a type Itemsmith does not compile
 * against and an injector has to match the descriptor exactly; so the item is decided when the
 * tooltip is gathered, a moment earlier in the same frame, and this reads the answer.</p>
 */
@Mixin(targets = "com.anthonyhilyard.legendarytooltips.tooltip.TooltipDecor", remap = false)
public abstract class LegendaryBorderMixin {

    @Inject(method = "drawBorder", at = @At("HEAD"), cancellable = true, remap = false)
    private static void itemsmith$leaveOurWindowAlone(CallbackInfo callback) {
        if (LegendaryTooltipsBridge.frameSuppressed()) callback.cancel();
    }
}
