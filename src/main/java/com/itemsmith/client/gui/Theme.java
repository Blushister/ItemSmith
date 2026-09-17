package com.itemsmith.client.gui;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Copper Patina palette and the handful of primitives every screen draws with.
 *
 * <p>ARGB constants, ready for {@link GuiGraphics#fill}. Everything is drawn with filled
 * rectangles rather than a texture atlas, so the mod ships no GUI assets and the whole look
 * is defined in this one file.</p>
 */
public final class Theme {

    private Theme() {}

    public static final int BG_0 = 0xFF17120D;
    public static final int BG_1 = 0xFF1F1812;
    public static final int BG_2 = 0xFF2A2019;
    public static final int BG_3 = 0xFF362A20;

    public static final int LINE = 0x60D6A167;
    public static final int LINE_STRONG = 0x90D6A167;

    public static final int TEXT = 0xFFF3E7D3;
    public static final int TEXT_DIM = 0xFFC2AD8E;
    public static final int TEXT_MUTE = 0xFF8C7B60;

    public static final int ACCENT = 0xFFD89255;
    public static final int ACCENT_HI = 0xFFF0B27A;
    public static final int ACCENT_LO = 0xFFA0642C;

    public static final int WARN = 0xFFE0A84A;
    public static final int DANGER = 0xFFC9533D;
    public static final int GOOD = 0xFF8FB96B;

    public static final int SLOT_BG = 0xFF0F0B07;

    /**
     * One colour per glyph family.
     *
     * <p>A composer where the trigger, the shape and the actions all look alike forces the
     * reader to parse the labels to know what they are looking at. Colour does that work
     * before a single word is read.</p>
     */
    public static final int FAMILY_TRIGGER = 0xFF7FA9D8;
    public static final int FAMILY_SHAPE = 0xFF86C08A;
    public static final int FAMILY_ACTION = 0xFFF0B27A;
    public static final int FAMILY_TUNING = 0xFFC2AD8E;

    /** Bevel tones. Two of them are what turn a flat rectangle into a surface. */
    public static final int SHADOW = 0xFF0A0705;
    public static final int SHEEN = 0x28E8C39A;

    /** Accent colour at a chosen alpha, for hover fills and selection bands. */
    public static int accentTint(int alpha) {
        return (alpha << 24) | (ACCENT & 0xFFFFFF);
    }

    // -- primitives ----------------------------------------------------------

    /** Panel background with a one-pixel border. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int background, int border) {
        g.fill(x, y, x + w, y + h, background);
        outline(g, x, y, w, h, border);
    }

    /** One-pixel border only, leaving whatever is underneath untouched. */
    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    public static void dividerH(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, LINE);
    }

    public static void dividerV(GuiGraphics g, int x, int y, int h) {
        g.fill(x, y, x + 1, y + h, LINE);
    }

    /**
     * Sunken bevel: shadow on the top and left, sheen on the bottom and right.
     *
     * <p>The single cheapest way to make a control read as a hole you type into rather than
     * as a painted rectangle. Drawn inside the given bounds, so it never costs layout space.</p>
     */
    public static void sunken(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w - 1, y + 1, SHADOW);
        g.fill(x, y, x + 1, y + h - 1, SHADOW);
        g.fill(x + 1, y + h - 1, x + w, y + h, SHEEN);
        g.fill(x + w - 1, y + 1, x + w, y + h, SHEEN);
    }

    /** Raised bevel: the inverse of {@link #sunken}, for things you press. */
    public static void raised(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w - 1, y + 1, SHEEN);
        g.fill(x, y, x + 1, y + h - 1, SHEEN);
        g.fill(x + 1, y + h - 1, x + w, y + h, SHADOW);
        g.fill(x + w - 1, y + 1, x + w, y + h, SHADOW);
    }

    /**
     * A grouping surface.
     *
     * <p>Sections drawn straight onto the window background read as one undifferentiated
     * form. Lifting each pane onto its own card is what makes the eye see two columns of
     * related controls instead of forty loose ones.</p>
     */
    public static void card(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BG_2);
        outline(g, x, y, w, h, LINE);
    }

    /**
     * A section caption: a copper marker, the label, then a rule to the right.
     *
     * <p>The marker gives the eye a fixed left edge to scan down; the rule closes the row so
     * the caption reads as a heading rather than as another line of text.</p>
     */
    public static void section(GuiGraphics g, net.minecraft.client.gui.Font font,
                               String label, int x, int y, int width) {
        g.fill(x, y + 1, x + 2, y + 7, ACCENT);

        int textX = x + 6;
        g.drawString(font, label, textX, y, ACCENT_HI, true);

        int textEnd = textX + font.width(label) + 4;
        if (textEnd < x + width) {
            g.fill(textEnd, y + 3, x + width, y + 4, LINE);
        }
    }

    /** Alternating band behind a list row, so long lists stay scannable. */
    public static void stripe(GuiGraphics g, int x, int y, int w, int h, int index) {
        if (index % 2 == 1) g.fill(x, y, x + w, y + h, 0x18000000);
    }
}
