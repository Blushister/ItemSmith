package com.itemsmith.client.color;

import java.util.Locale;

/**
 * The RGB side of the colour section: three sliders and a hex field that always agree.
 *
 * <p>Kept apart from the tab because it owns state the tab must not lose. The screen is
 * rebuilt on every keystroke and every slider step, so the picker's current channels have
 * to survive that rebuild -- otherwise dragging a slider would snap back on each frame.</p>
 */
public final class ColorPicker {

    private int red = 255;
    private int green = 255;
    private int blue = 255;

    /** Current colour as a packed RGB value. */
    public int rgb() {
        return (red << 16) | (green << 8) | blue;
    }

    public int red() {
        return red;
    }

    public int green() {
        return green;
    }

    public int blue() {
        return blue;
    }

    /** {@code #RRGGBB}, upper case, for the hex field and for display. */
    public String hex() {
        return String.format(Locale.ROOT, "#%06X", rgb());
    }

    public void red(int value) {
        this.red = clamp(value);
    }

    public void green(int value) {
        this.green = clamp(value);
    }

    public void blue(int value) {
        this.blue = clamp(value);
    }

    /** Loads a packed RGB value into the three channels. */
    public void set(int rgb) {
        this.red = (rgb >> 16) & 0xFF;
        this.green = (rgb >> 8) & 0xFF;
        this.blue = rgb & 0xFF;
    }

    /**
     * Parses {@code #RRGGBB} or {@code RRGGBB}.
     *
     * @return true when the text was a usable colour; false leaves the picker untouched,
     *         which is what a half-typed hex value should do
     */
    public boolean parseHex(String text) {
        Integer parsed = parseHexOrNull(text);
        if (parsed == null) return false;
        set(parsed);
        return true;
    }

    /** Sliders hand back strings like {@code "127"} or {@code "127.5"}. */
    public static int parseChannel(String value, int fallback) {
        try {
            return clamp((int) Math.round(Double.parseDouble(value.trim())));
        } catch (NumberFormatException | NullPointerException e) {
            return fallback;
        }
    }

    public static Integer parseHexOrNull(String value) {
        if (value == null) return null;
        String hex = value.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        if (hex.length() != 6) return null;
        try {
            return Integer.parseInt(hex, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
