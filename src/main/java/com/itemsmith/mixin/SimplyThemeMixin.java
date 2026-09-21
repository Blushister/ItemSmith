package com.itemsmith.mixin;

import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.compat.simplytooltips.SimplyTooltipsThemes;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives an Itemsmith item its own colours inside a Simply Tooltips window.
 *
 * <p>The editor's colour picker and border list did nothing at all, and the reason was not in
 * Itemsmith. Simply Tooltips takes a {@code TooltipTheme} on the model handed to it, and its
 * renderer never reads it: the look is resolved from its own registries, keyed on the stack --
 * a component theme, then an item theme, then a theme name, then a tag, then finally vanilla
 * rarity. The colours and the border travelled with every tooltip and were dropped on
 * arrival.</p>
 *
 * <p>Its theme registry has no way to add one from code -- themes come from resource packs and
 * the user's own config -- so there is nothing to register with and nothing to ask. This
 * intercepts the resolution instead, for Itemsmith items that chose this mod and for nothing
 * else, and hands back the same definition their own lookup would have produced with two
 * fields changed: the colours, and the border the item asked for.</p>
 */
@Mixin(targets = "net.sweenus.simplytooltips.client.render.TooltipRenderer", remap = false)
public abstract class SimplyThemeMixin {

    @Inject(method = "resolveTheme", at = @At("RETURN"), cancellable = true, remap = false)
    private static void itemsmith$dressOurOwn(ItemStack stack, Object model,
                                              CallbackInfoReturnable<Object> callback) {
        if (stack == null || stack.isEmpty()) return;

        ItemLabel label = LabelStorage.read(stack);
        if (label == null || !label.panel().decorated()) return;

        if (TooltipHosts.hostFor(label) != TooltipHost.SIMPLY_TOOLTIPS) return;

        // Injected at RETURN rather than HEAD so their own answer is in hand: everything about
        // the theme that Itemsmith has no opinion on -- the motif, the animations, the shape of
        // the item frame -- is kept exactly as they chose it.
        Object dressed = SimplyTooltipsThemes.restyle(callback.getReturnValue(), label);
        if (dressed != null) callback.setReturnValue(dressed);
    }
}
