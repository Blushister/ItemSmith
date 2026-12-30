package com.itemsmith.client.gui;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * The two columns of a tab, with room for the item between them.
 *
 * <p>A window too narrow to hold three things keeps two: the centre is then empty and its
 * width zero.</p>
 */
@OnlyIn(Dist.CLIENT)
public record Columns(int leftX, int leftWidth, int centerX, int centerWidth,
                      int rightX, int rightWidth) {

    /** Below this the sides would be too narrow to read with the item between them. */
    private static final int WIDE = 390;

    public static boolean wide(int width) {
        return width >= WIDE;
    }

    /** @param leftShare the left column's part, in percent, when there is no centre */
    public static Columns of(int x, int width, int leftShare) {
        int gap = Metrics.GAP;
        if (!wide(width)) {
            int left = (width - gap) * leftShare / 100;
            return new Columns(x, left, x + left, 0, x + left + gap, width - gap - left);
        }

        int center = Math.max(130, Math.min(170, width * 34 / 100));
        int side = (width - center - gap * 2) / 2;
        int rightX = x + side + center + gap * 2;
        return new Columns(x, side, x + side + gap, center, rightX, x + width - rightX);
    }
}
