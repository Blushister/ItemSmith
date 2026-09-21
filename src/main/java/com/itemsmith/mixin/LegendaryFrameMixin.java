package com.itemsmith.mixin;

import com.itemsmith.compat.Reflect;
import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets an item tell Legendary Tooltips not to frame it.
 *
 * <p>Legendary Tooltips picks a frame per item from its own config and draws it whatever
 * anybody else is doing, which is right for a mod whose whole job is framing tooltips. The
 * consequence on this pack was an Itemsmith panel -- with its own border, its own head row and
 * its own corner marks -- drawn inside an ornate frame that knew nothing about it.</p>
 *
 * <p>There is no interface for opting out, so this is the one place Itemsmith reaches into
 * another mod rather than asking it. It is deliberately the smallest possible reach: one
 * method, read only, and only ever to say "not this item". Every other item on the server,
 * including every item Itemsmith has never touched, is framed exactly as before.</p>
 *
 * <p>The injected signature names their method's own parameters, not loose Objects: Mixin
 * matches an injector against the target's descriptor, and a near miss is a mixin that fails
 * loudly at load rather than one that quietly does nothing. The return type is theirs, so it
 * is taken as an Object -- generics are erased by the time any of this runs.</p>
 *
 * <p>The mixin is not applied at all when Legendary Tooltips is absent -- see
 * {@link ItemsmithMixinPlugin} -- and the class is named as a string rather than imported,
 * because Itemsmith compiles and ships without that mod anywhere near it.</p>
 */
@Mixin(targets = "com.anthonyhilyard.legendarytooltips.config.LegendaryTooltipsConfig",
       remap = false)
public abstract class LegendaryFrameMixin {

    /** Their own "draw nothing" frame, fetched once through the usual door. */
    private static Object itemsmith$noBorder;
    private static boolean itemsmith$looked;

    @Inject(method = "getFrameDefinition", at = @At("HEAD"), cancellable = true, remap = false)
    private void itemsmith$skipFramesWeOwn(ItemStack stack, HolderLookup.Provider provider,
                                           CallbackInfoReturnable<Object> callback) {
        if (stack == null || stack.isEmpty()) return;

        ItemLabel label = LabelStorage.read(stack);
        if (label == null || !label.panel().decorated()) return;

        // Only items that asked somebody else to draw them. An item that chose Legendary
        // Tooltips is one Itemsmith wants framed, and says so by not interfering.
        if (TooltipHosts.hostFor(label) == TooltipHost.LEGENDARY_TOOLTIPS) return;

        Object noBorder = itemsmith$noBorder();
        if (noBorder != null) callback.setReturnValue(noBorder);
    }

    private static Object itemsmith$noBorder() {
        if (!itemsmith$looked) {
            itemsmith$looked = true;
            itemsmith$noBorder = Reflect.staticField(
                    "com.anthonyhilyard.legendarytooltips.config.LegendaryTooltipsConfig",
                    "NO_BORDER");
        }
        return itemsmith$noBorder;
    }
}
