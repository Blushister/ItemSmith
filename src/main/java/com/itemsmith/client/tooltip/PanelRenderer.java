package com.itemsmith.client.tooltip;

import com.itemsmith.visual.PanelLayout;
import com.itemsmith.visual.PanelLayout.Align;
import com.itemsmith.visual.PanelLayout.Block;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Draws one row of a tooltip panel.
 *
 * <p>Everything is rectangles and text. That is a constraint rather than a shortcut: a panel
 * built from a texture has to ship an atlas, cannot follow the accent colour a staff member
 * picked for the item, and stretches badly at other GUI scales. Built from fills, a preset is
 * a handful of values and the colour is whatever the item says.</p>
 *
 * <p>Vanilla pads a tooltip by three pixels on every side and paints its background before the
 * components draw, so the window edge sits at {@code x - PAD} and {@code x + width + PAD} from
 * any row's own position. That is how the corner marks find the corners without a second
 * render pass.</p>
 */
@OnlyIn(Dist.CLIENT)
public final class PanelRenderer implements ClientTooltipComponent {

    /** Vanilla's tooltip padding, which puts the window edge outside our own box. */
    private static final int PAD = 3;

    private static final int ICON = 16;

    /** The cell the picture sits in, with the item centred in it by arithmetic. */
    private static final int SLOT = 24;

    private static final int INSET = (SLOT - ICON) / 2;

    /**
     * The height of a row that sits beside another mod's item model.
     *
     * <p>Its own component claims four pixels and draws twenty-two. The eighteen it does not
     * declare have to come from somewhere, and the name beside it is the natural place: the
     * pair then occupies exactly the room the picture needs.</p>
     */
    private static final int BESIDE = 18;

    private final PanelPiece piece;

    public PanelRenderer(PanelPiece piece) {
        this.piece = piece;
    }

    // -- layout --------------------------------------------------------------

    @Override
    public int getWidth(Font font) {
        return piece.width();
    }

    @Override
    public int getHeight() {
        Block block = piece.block();
        return switch (block.kind()) {
            case ICON_NAME, ICON -> SLOT;
            // A name set beside something stands as tall as what it sits next to, which is
            // how the pair reads as one row rather than as two things that happen to touch.
            case NAME -> block.size() > 0 ? BESIDE : 12;
            case BADGES -> 13;
            case RULE -> block.rule() == PanelLayout.Rule.DOUBLE ? 7 : 5;
            case GAP -> block.size();
            case FOOT -> 3;
        };
    }

    // -- drawing -------------------------------------------------------------

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        int accent = 0xFF000000 | piece.accent();

        // The title is lifted off its own ground when the accent is too dark to read against
        // the background that accent also paints. Every other mark keeps the colour as chosen.
        int title = piece.layout().titleColour(piece.accent());
        int dim = shade(piece.accent(), 0.45F);
        int width = piece.width();

        if (piece.topEdge()) corners(graphics, x, y, width, getHeight(), accent, true);

        switch (piece.block().kind()) {
            case ICON_NAME -> iconName(font, graphics, x, y, width, accent, dim, title);
            case ICON -> icon(graphics, x, y, width, accent, dim);
            case NAME -> name(font, graphics, x, y, width, title);
            case BADGES -> badges(font, graphics, x, y, width, accent, dim);
            case RULE -> rule(graphics, x, y, width, accent, dim);
            case GAP -> {
            }
            case FOOT -> corners(graphics, x, y, width, getHeight(), accent, false);
        }
    }

    private void iconName(Font font, GuiGraphics graphics, int x, int y, int width,
                          int accent, int dim, int title) {
        boolean rightHand = piece.block().align() == Align.RIGHT;
        int iconX = rightHand ? x + width - SLOT : x;

        iconFrame(graphics, iconX, y, accent, dim);
        graphics.renderItem(piece.icon(), iconX + INSET, y + INSET);

        int textX = rightHand ? x : x + SLOT + 8;
        int room = rightHand ? width - SLOT - 8 : x + width - textX;

        graphics.drawString(font, cut(font, piece.title(), room), textX,
                y + (getHeight() - font.lineHeight) / 2, title, true);
    }

    private void icon(GuiGraphics graphics, int x, int y, int width, int accent, int dim) {
        int iconX = align(piece.block().align(), x, width, SLOT);
        iconFrame(graphics, iconX, y, accent, dim);
        graphics.renderItem(piece.icon(), iconX + INSET, y + INSET);
    }

    /**
     * A name cut to the room it has, keeping whatever styling it arrived with.
     *
     * <p>A long name, or a wide picture set beside it, used to run out past the panel's own
     * edge -- the row measured its width and drew it whole either way.</p>
     */
    private static net.minecraft.util.FormattedCharSequence cut(Font font, Component text,
                                                                int room) {
        if (room <= 0) return net.minecraft.util.FormattedCharSequence.EMPTY;
        if (font.width(text) <= room) return text.getVisualOrderText();

        return font.split(text, room).get(0);
    }

    private void name(Font font, GuiGraphics graphics, int x, int y, int width, int title) {
        int indent = piece.block().size();

        // Ranged left past whatever sits beside it, or laid out across the panel as usual.
        int textX = indent > 0
                ? x + indent
                : align(piece.block().align(), x, width, font.width(piece.title()));

        int textY = indent > 0 ? y + (BESIDE - font.lineHeight) / 2 : y + 2;
        graphics.drawString(font, cut(font, piece.title(), x + width - textX), textX, textY,
                title, true);
    }

    private void badges(Font font, GuiGraphics graphics, int x, int y, int width,
                        int accent, int dim) {
        int total = 0;
        for (Component badge : piece.badges()) total += font.width(badge) + 11;
        if (total > 0) total -= 4;

        // Measured and then drawn regardless, which put a long occasion out past the panel's
        // own edge. Ranged left once they no longer fit, so that what is cut is the end of the
        // last tag rather than the start of the first.
        int cursor = total > width
                ? x
                : align(piece.block().align(), x, width, total);
        for (Component badge : piece.badges()) {
            int boxWidth = font.width(badge) + 7;
            if (cursor + boxWidth > x + width) return;          // never overflow the panel

            outline(graphics, cursor, y, boxWidth, 11, dim);
            graphics.drawString(font, badge, cursor + 4, y + 2, accent, false);
            cursor += boxWidth + 4;
        }
    }

    /** Where content of a given width starts, for the block's alignment. */
    private static int align(Align align, int x, int width, int content) {
        return switch (align) {
            case LEFT -> x;
            case CENTRE -> x + Math.max(0, (width - content) / 2);
            case RIGHT -> x + Math.max(0, width - content);
        };
    }

    // -- the vocabulary ------------------------------------------------------

    private void iconFrame(GuiGraphics graphics, int x, int y, int accent, int dim) {
        int size = SLOT;
        PanelLayout.Frame frame = piece.block().frame();
        if (frame == null) return;

        switch (frame) {
            case NONE -> {
            }
            case BRACKET -> {
                // Two corner brackets: a frame implied rather than closed.
                fill(graphics, x, y, 6, 1, accent);
                fill(graphics, x, y, 1, 6, accent);
                fill(graphics, x + size - 6, y + size - 1, 6, 1, accent);
                fill(graphics, x + size - 1, y + size - 6, 1, 6, accent);
            }
            case DIAMOND -> {
                // A lozenge on the cell's own centre, points at the middle of each edge.
                int cx = x + size / 2;
                int cy = y + size / 2;
                int radius = size / 2;
                for (int i = 0; i < radius; i++) {
                    int c = i < 3 ? accent : dim;
                    int run = radius - i;
                    fill(graphics, cx - run, cy - i, 1, 1, c);
                    fill(graphics, cx + run - 1, cy - i, 1, 1, c);
                    fill(graphics, cx - run, cy + i, 1, 1, c);
                    fill(graphics, cx + run - 1, cy + i, 1, 1, c);
                }
            }
            case PLATE -> {
                fill(graphics, x, y, size, size, shade(piece.accent(), 0.18F));
                outline(graphics, x, y, size, size, dim);
                outline(graphics, x - 2, y - 2, size + 4, size + 4, accent);
            }
            case RUNIC -> {
                // A tick along each edge at all four corners.
                fill(graphics, x, y, 5, 1, accent);
                fill(graphics, x, y, 1, 5, accent);
                fill(graphics, x + size - 5, y, 5, 1, accent);
                fill(graphics, x + size - 1, y, 1, 5, accent);
                fill(graphics, x, y + size - 1, 5, 1, accent);
                fill(graphics, x, y + size - 5, 1, 5, accent);
                fill(graphics, x + size - 5, y + size - 1, 5, 1, accent);
                fill(graphics, x + size - 1, y + size - 5, 1, 5, accent);
            }
        }
    }

    private void rule(GuiGraphics graphics, int x, int y, int width, int accent, int dim) {
        int mid = y + getHeight() / 2;
        PanelLayout.Rule rule = piece.block().rule();
        if (rule == null) return;

        switch (rule) {
            case THIN -> fill(graphics, x, mid, width, 1, dim);
            case TICKED -> {
                fill(graphics, x, mid, width, 1, dim);
                fill(graphics, x, mid - 1, 1, 3, accent);
                fill(graphics, x + width - 1, mid - 1, 1, 3, accent);
            }
            case GEM -> {
                int gap = 4;
                fill(graphics, x, mid, width / 2 - gap, 1, dim);
                fill(graphics, x + width / 2 + gap, mid, width / 2 - gap, 1, dim);
                diamond(graphics, x + width / 2, mid, 3, accent);
            }
            case DOUBLE -> {
                fill(graphics, x, mid - 2, width, 1, dim);
                fill(graphics, x + 6, mid + 1, width - 12, 1, dim);
                diamond(graphics, x + width / 2, mid - 2, 3, accent);
            }
            case DASHED -> {
                for (int i = 0; i < width; i += 6) {
                    fill(graphics, x + i, mid, Math.min(3, width - i), 1, dim);
                }
            }
            case CHEVRON -> {
                fill(graphics, x, mid, width / 2 - 5, 1, dim);
                fill(graphics, x + width / 2 + 5, mid, width / 2 - 5, 1, dim);
                for (int i = 0; i < 4; i++) {
                    fill(graphics, x + width / 2 - 4 + i, mid - 2 + i, 1, 1, accent);
                    fill(graphics, x + width / 2 + 3 - i, mid - 2 + i, 1, 1, accent);
                }
            }
        }
    }

    /** A small lozenge, drawn as shrinking rows. */
    private static void diamond(GuiGraphics graphics, int cx, int cy, int radius, int colour) {
        for (int i = 0; i <= radius; i++) {
            int run = (radius - i) * 2 + 1;
            fill(graphics, cx - (radius - i), cy - i, run, 1, colour);
            if (i > 0) fill(graphics, cx - (radius - i), cy + i, run, 1, colour);
        }
    }

    /**
     * The marks at the window's corners.
     *
     * @param top true for the two at the head, false for the two at the foot
     */
    private void corners(GuiGraphics graphics, int x, int y, int width, int height,
                         int accent, boolean top) {
        PanelLayout.Corner corner = piece.layout().corner();
        if (corner == PanelLayout.Corner.NONE) return;

        int left = x - PAD;
        int right = x + width + PAD - 1;
        int edge = top ? y - PAD : y + height + PAD - 1;
        int step = top ? 1 : -1;

        switch (corner) {
            case NONE -> {
            }
            case BRACKET -> {
                fill(graphics, left, edge, 5, 1, accent);
                fill(graphics, right - 4, edge, 5, 1, accent);
                fill(graphics, left, top ? edge : edge - 4, 1, 5, accent);
                fill(graphics, right, top ? edge : edge - 4, 1, 5, accent);
            }
            case NOTCH -> {
                for (int i = 0; i < 4; i++) {
                    fill(graphics, left + i, edge + i * step, 1, 1, accent);
                    fill(graphics, right - i, edge + i * step, 1, 1, accent);
                }
            }
            case FLOURISH -> {
                fill(graphics, left, edge, 7, 1, accent);
                fill(graphics, right - 6, edge, 7, 1, accent);
                fill(graphics, left, top ? edge : edge - 6, 1, 7, accent);
                fill(graphics, right, top ? edge : edge - 6, 1, 7, accent);
                // A detached tick further along, which is what reads as ornament.
                fill(graphics, left + 9, edge, 2, 1, accent);
                fill(graphics, right - 10, edge, 2, 1, accent);
            }
            case PIN -> {
                fill(graphics, left, top ? edge : edge - 1, 2, 2, accent);
                fill(graphics, right - 1, top ? edge : edge - 1, 2, 2, accent);
            }
        }
    }

    // -- primitives ----------------------------------------------------------

    private static void fill(GuiGraphics graphics, int x, int y, int w, int h, int colour) {
        if (w <= 0 || h <= 0) return;
        graphics.fill(x, y, x + w, y + h, colour);
    }

    private static void outline(GuiGraphics graphics, int x, int y, int w, int h, int colour) {
        fill(graphics, x, y, w, 1, colour);
        fill(graphics, x, y + h - 1, w, 1, colour);
        fill(graphics, x, y, 1, h, colour);
        fill(graphics, x + w - 1, y, 1, h, colour);
    }

    /** The accent at a fraction of its brightness, kept opaque. */
    private static int shade(int rgb, float factor) {
        int r = (int) (((rgb >> 16) & 0xFF) * factor);
        int g = (int) (((rgb >> 8) & 0xFF) * factor);
        int b = (int) ((rgb & 0xFF) * factor);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
