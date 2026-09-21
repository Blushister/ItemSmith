package com.itemsmith.mixin;

import com.itemsmith.compat.simplytooltips.SimplyTooltipsThemes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives an Itemsmith item its own colours inside a Simply Tooltips window.
 *
 * <p>Its renderer never reads the {@code TooltipTheme} handed to it on the model: the look is
 * resolved from its own registries, keyed on the stack, and its theme registry has no way to
 * add one from code. So the resolution is intercepted at its return instead, and everything
 * Itemsmith has no opinion about -- the motif, the animations, the item frame's shape -- is
 * kept exactly as they chose it.</p>
 *
 * <p>The handler takes no parameters on purpose. One of the method's arguments is a type
 * Itemsmith does not compile against, and Mixin matches an injector against the target's whole
 * descriptor: declaring it as {@code Object} is not a near miss, it is a hard failure at the
 * moment the class loads, which is what crashed the editor the first time this was written.
 * A handler with no arguments is always valid, so the item is read from where the tooltip was
 * gathered a moment earlier in the same frame.</p>
 */
@Mixin(targets = "net.sweenus.simplytooltips.client.render.TooltipRenderer", remap = false)
public abstract class SimplyThemeMixin {

    @Inject(method = "resolveTheme", at = @At("RETURN"), cancellable = true, remap = false)
    private static void itemsmith$dressOurOwn(CallbackInfoReturnable<Object> callback) {
        Object dressed = SimplyTooltipsThemes.restyle(callback.getReturnValue());
        if (dressed != null) callback.setReturnValue(dressed);
    }
}
