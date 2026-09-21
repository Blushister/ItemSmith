package com.itemsmith.compat.legendarytooltips;

import com.itemsmith.compat.Reflect;
import com.itemsmith.compat.TooltipHost;
import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.PanelLayout;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.lang.reflect.Method;

/**
 * Tints Legendary Tooltips' frame with the item's own colour.
 *
 * <p>Legendary Tooltips has no interface for handing it a tooltip: it decides a frame per
 * item from its config and draws it with its own mixins. What it does expose is four static
 * setters that its renderer reads for the frame it is about to draw. Setting them just before
 * a tooltip is gathered is the whole integration -- the frame stays theirs, ornate and
 * animated, and the colour becomes the item's.</p>
 *
 * <p>That is a smaller integration than the Simply Tooltips one, and deliberately so. Itemsmith
 * keeps its rows and its text; only the window around them changes hands. An item that reads
 * the same on a server with Legendary Tooltips and on one without is worth more than one that
 * looks spectacular on exactly one pack.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class LegendaryTooltipsBridge {

    private LegendaryTooltipsBridge() {}

    private static final String DECOR =
            "com.anthonyhilyard.legendarytooltips.tooltip.TooltipDecor";

    private static Method borderStart;
    private static Method borderEnd;
    private static Method backgroundStart;
    private static Method backgroundEnd;

    private static boolean ready;
    private static boolean usable;

    /**
     * Finds the four setters, once.
     *
     * @return true when the item's colours can be pushed to Legendary Tooltips
     */
    public static boolean available() {
        if (ready) return usable;
        ready = true;

        if (!Reflect.modPresent(TooltipHost.LEGENDARY_ID)) return false;

        borderStart = Reflect.method(DECOR, "setCurrentTooltipBorderStart", int.class);
        borderEnd = Reflect.method(DECOR, "setCurrentTooltipBorderEnd", int.class);
        backgroundStart = Reflect.method(DECOR, "setCurrentTooltipBackgroundStart", int.class);
        backgroundEnd = Reflect.method(DECOR, "setCurrentTooltipBackgroundEnd", int.class);

        usable = borderStart != null && borderEnd != null
                && backgroundStart != null && backgroundEnd != null;
        return usable;
    }

    /**
     * Hands Legendary Tooltips the colours for the tooltip it is about to draw.
     *
     * <p>Called per tooltip, which is why the lookups above are cached and why nothing here
     * allocates. The values are global for exactly one draw: Legendary Tooltips reads them
     * while drawing and the next item overwrites them, so there is nothing to put back.</p>
     */
    public static void tint(ItemLabel label) {
        if (label == null || !available()) return;

        PanelLayout panel = label.panel();
        int accent = label.color();

        Reflect.callStatic(borderStart, panel.borderStart(accent));
        Reflect.callStatic(borderEnd, panel.borderEnd(accent));

        int background = panel.background(accent);
        Reflect.callStatic(backgroundStart, background);
        Reflect.callStatic(backgroundEnd, darken(background));
    }

    /** The background fades downward, the way theirs does, instead of sitting flat. */
    private static int darken(int argb) {
        int a = argb >>> 24;
        int r = (((argb >> 16) & 0xFF) * 3) / 4;
        int g = (((argb >> 8) & 0xFF) * 3) / 4;
        int b = ((argb & 0xFF) * 3) / 4;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
