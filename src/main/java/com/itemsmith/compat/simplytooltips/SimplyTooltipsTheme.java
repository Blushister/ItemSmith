package com.itemsmith.compat.simplytooltips;

import com.itemsmith.visual.ItemLabel;
import com.itemsmith.visual.PanelLayout;

import java.util.List;
import java.util.Locale;

/**
 * Itemsmith's look, expressed in the nineteen colours Simply Tooltips asks for.
 *
 * <p>Its theme is a record of nineteen colour channels and a shadow flag, in a fixed order.
 * Everything here exists to fill that array from the one colour a staff member actually
 * chose, so an item keeps its identity whichever mod ends up drawing its window.</p>
 *
 * <p>Kept free of reflection and of Simply Tooltips' own types on purpose: this is the part
 * with decisions in it, and it can be read and tested with none of those mods installed. The
 * bridge beside it does nothing but hand these numbers across.</p>
 */
public final class SimplyTooltipsTheme {

    private SimplyTooltipsTheme() {}

    /**
     * The order Simply Tooltips declares its theme record in.
     *
     * <p>Written down because the constructor takes nineteen bare ints: one field out of
     * place would paint the body text in the border's colour and look like a bug in their mod
     * rather than a mistake in ours.</p>
     */
    public static final List<String> CHANNELS = List.of(
            "border", "borderInner", "bgTop", "bgBottom", "name", "badgeBg", "badgeCutout",
            "sectionHeader", "body", "separator", "diamondFrame", "diamondFrameInner",
            "footerDot", "stringColor", "frameColor", "runeColor", "slotFilled", "slotEmpty",
            "hint");

    /** The nineteen colours, in that order, derived from the item's accent. */
    public static int[] colours(ItemLabel label) {
        int accent = label == null ? 0xD89255 : label.color();
        PanelLayout panel = label == null ? null : label.panel();
        float tint = panel == null ? 0.12F : Math.max(0.06F, panel.tint());

        int ground = shade(accent, tint);
        int groundLow = shade(accent, tint * 0.55F);
        int dim = shade(accent, 0.45F);
        int faint = shade(accent, 0.28F);
        int bright = lift(accent, 0.35F);

        return new int[]{
                opaque(accent),      // border
                dim,                 // borderInner
                ground,              // bgTop
                groundLow,           // bgBottom
                opaque(accent),      // name
                faint,               // badgeBg
                bright,              // badgeCutout
                bright,              // sectionHeader
                0xFFD8D2C6,          // body: the text is read, not decorated
                dim,                 // separator
                opaque(accent),      // diamondFrame
                faint,               // diamondFrameInner
                bright,              // footerDot
                0xFFB9AE9A,          // stringColor
                opaque(accent),      // frameColor
                bright,              // runeColor
                opaque(accent),      // slotFilled
                faint,               // slotEmpty
                0xFF8C7B60,          // hint
        };
    }

    /** Whether text is drawn with a shadow, which their theme carries as a twentieth field. */
    public static boolean textShadow() {
        return true;
    }

    /**
     * Which of their border styles a preset asks for.
     *
     * <p>Returned as the name of their constant rather than its number, because the numbers
     * are theirs to change and the names are what the editor shows. An unknown name lands on
     * their default, which is the one behaviour that can never look broken.</p>
     */
    public static String borderStyle(ItemLabel label) {
        if (label == null) return "DEFAULT";

        String chosen = label.hostStyle();
        if (chosen != null && !chosen.isBlank()) return chosen.toUpperCase(Locale.ROOT);

        // No explicit choice: the preset picks the nearest thing they have.
        return switch (label.theme()) {
            case NONE, PLAIN -> "DEFAULT";
            case FRAMED -> "RUSTIC";
            case ARCANE -> "ENCHANTED";
            case RELIC -> "EMBER";
            case PLAQUE -> "EARTH";
            case DOSSIER -> "DEFAULT";
            case BANNER -> "AUTUMN";
            case RUNE -> "ECHO";
            case LEDGER -> "OCEAN";
        };
    }

    // -- colour arithmetic ----------------------------------------------------

    private static int opaque(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** The accent at a fraction of its brightness, kept opaque. */
    private static int shade(int rgb, float factor) {
        int r = (int) (((rgb >> 16) & 0xFF) * factor);
        int g = (int) (((rgb >> 8) & 0xFF) * factor);
        int b = (int) ((rgb & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** The accent moved toward white, for the parts meant to catch the eye. */
    private static int lift(int rgb, float factor) {
        int r = (int) (((rgb >> 16) & 0xFF) + (255 - ((rgb >> 16) & 0xFF)) * factor);
        int g = (int) (((rgb >> 8) & 0xFF) + (255 - ((rgb >> 8) & 0xFF)) * factor);
        int b = (int) ((rgb & 0xFF) + (255 - (rgb & 0xFF)) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
