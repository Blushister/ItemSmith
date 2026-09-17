package com.itemsmith.client.gui;

/**
 * The one spacing scale every tab measures against.
 *
 * <p>Each tab used to carry its own constants, which drifted: label columns of 58, 66, 70
 * and 74 pixels, rows of 17 in one tab and 18 in the next. Nothing lined up when switching
 * tabs, and that mismatch is most of what makes an interface feel unfinished even when every
 * individual screen looks fine.</p>
 */
public final class Metrics {

    private Metrics() {}

    /** Height of an editable control. */
    public static final int FIELD = 14;

    /** Vertical pitch of a label-and-field row. */
    public static final int ROW = 18;

    /** Height reserved by a section heading. */
    public static final int CAPTION = 12;

    /** Height of a secondary line of explanatory text. */
    public static final int NOTE = 9;

    /** Space between blocks. */
    public static final int GAP = 6;

    /** Side of a small square button. */
    public static final int MINI = 14;

    /** Inset of content from the edge of its card. */
    public static final int INSET = 2;

    /**
     * Width of the label column in a pane.
     *
     * <p>Proportional with a ceiling: a narrow pane must not spend half its width on labels,
     * and a wide one gains nothing from a label column wider than the longest label.</p>
     */
    public static int labelColumn(int paneWidth) {
        return Math.min(72, Math.max(40, paneWidth * 38 / 100));
    }

    /** Left edge of the value column in a pane starting at {@code paneX}. */
    public static int valueX(int paneX, int paneWidth) {
        return paneX + labelColumn(paneWidth) + 4;
    }

    /** Width available to a value in a pane. */
    public static int valueWidth(int paneWidth) {
        return paneWidth - labelColumn(paneWidth) - 6;
    }
}
