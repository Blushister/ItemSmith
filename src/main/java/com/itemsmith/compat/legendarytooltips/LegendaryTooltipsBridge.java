package com.itemsmith.compat.legendarytooltips;

import com.itemsmith.compat.Reflect;
import com.itemsmith.compat.TooltipHost;
import com.itemsmith.compat.TooltipHosts;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.LabelStorage;
import com.itemsmith.visual.PanelLayout;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Constructor;

/**
 * Where Itemsmith and Legendary Tooltips meet.
 *
 * <p>The first version of this class was wrong, and wrong in a way worth recording. Legendary
 * Tooltips publishes four public static setters -- {@code setCurrentTooltipBorderStart} and
 * its three siblings -- and they read exactly like an integration point. They are not. Its own
 * colour event calls them to record what it has already decided, and nothing anywhere reads
 * them back. Every colour pushed through them was discarded, which is why choosing Legendary
 * Tooltips in the editor looked identical to not choosing it.</p>
 *
 * <p>What actually decides a Legendary Tooltips window is two methods: the colour event, whose
 * return value Iceberg applies, and {@code TooltipDecor.drawBorder}, which draws the name
 * separator before it ever looks at which frame it was given. Both are reached by mixin, and
 * this class is what those mixins ask. Nothing here is called unless that mod is installed.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LegendaryTooltipsBridge {

    private LegendaryTooltipsBridge() {}

    private static final String COLOUR_RESULT =
            "com.anthonyhilyard.iceberg.events.client.RenderTooltipEvents$ColorExtResult";

    /**
     * Whether the tooltip about to be drawn belongs to somebody else.
     *
     * <p>Set while the tooltip's contents are gathered and read a moment later while it is
     * drawn, both on the render thread, for the same tooltip. It lives here rather than being
     * worked out in the mixin because one of {@code drawBorder}'s parameters is a type
     * Itemsmith does not compile against, and an injector must match the descriptor exactly --
     * so the mixin takes no parameters at all and asks this instead.</p>
     */
    private static boolean suppressFrame;

    public static boolean frameSuppressed() {
        return suppressFrame;
    }

    /**
     * Records who owns the window about to be drawn.
     *
     * <p>Called for every tooltip, including the ones Itemsmith has nothing to do with, so
     * that the answer is never left over from the last item that did.</p>
     */
    public static void owns(ItemLabel label) {
        suppressFrame = label != null
                && label.panel().decorated()
                && TooltipHosts.hostFor(label) != TooltipHost.LEGENDARY_TOOLTIPS;
    }

    /**
     * The colours this item wants, in Iceberg's own shape, or null to leave theirs alone.
     *
     * @param theirs what Legendary Tooltips decided, kept when the item has no opinion
     */
    public static Object colours(ItemStack stack, Object theirs) {
        if (stack == null || stack.isEmpty()) return null;

        ItemLabel label = LabelStorage.read(stack);
        if (label == null) return null;

        PanelLayout panel = label.panel();
        if (!panel.decorated()) return null;

        int accent = label.color();
        int background = panel.background(accent);

        return result(background, darken(background),
                panel.borderStart(accent), panel.borderEnd(accent));
    }

    /** Iceberg's record: background start and end, then border start and end. */
    private static Object result(int backgroundStart, int backgroundEnd,
                                 int borderStart, int borderEnd) {
        Class<?> type = Reflect.type(COLOUR_RESULT);
        if (type == null) return null;

        for (Constructor<?> candidate : type.getConstructors()) {
            if (candidate.getParameterCount() != 4) continue;

            try {
                return candidate.newInstance(backgroundStart, backgroundEnd,
                        borderStart, borderEnd);
            } catch (Throwable e) {
                return null;
            }
        }
        return null;
    }

    /** The background fades downward, the way theirs does, instead of sitting flat. */
    private static int darken(int argb) {
        int a = argb >>> 24;
        int r = (((argb >> 16) & 0xFF) * 3) / 4;
        int g = (((argb >> 8) & 0xFF) * 3) / 4;
        int b = ((argb & 0xFF) * 3) / 4;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Whether that mod is installed at all, which is all the host resolver needs to know. */
    public static boolean available() {
        return Reflect.type("com.anthonyhilyard.legendarytooltips.tooltip.TooltipDecor") != null;
    }
}
