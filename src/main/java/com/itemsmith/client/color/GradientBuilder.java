package com.itemsmith.client.color;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns text plus colour stops into a Minecraft {@link Component}.
 *
 * <p>Minecraft has no notion of a gradient: a gradient name is simply a sequence of
 * single-character components, each with its own colour. This class does that expansion,
 * and it is deliberately free of any client-only type so it can be unit tested without a
 * running game.</p>
 *
 * <p>Italics are switched off explicitly. Minecraft renders custom names in italic by
 * default, which staff almost never want and which surprises everyone the first time.</p>
 */
public final class GradientBuilder {

    private GradientBuilder() {}

    /** Ready-made stop lists offered as one-click presets in the editor. */
    public static final List<Integer> PRESET_FIRE = List.of(0xFFF200, 0xFF7A00, 0xD41C1C);
    public static final List<Integer> PRESET_ICE = List.of(0xFFFFFF, 0x9BE7FF, 0x1E7BC4);
    public static final List<Integer> PRESET_RAINBOW =
            List.of(0xFF0000, 0xFF7F00, 0xFFFF00, 0x00FF00, 0x0000FF, 0x8B00FF);

    /**
     * Colour of each character, interpolated linearly between stops.
     *
     * @param stops  RGB values, in order; an empty list yields an empty result
     * @param length number of characters to colour
     */
    public static List<Integer> interpolate(List<Integer> stops, int length) {
        List<Integer> colors = new ArrayList<>(Math.max(length, 0));
        if (length <= 0 || stops.isEmpty()) return colors;

        if (stops.size() == 1 || length == 1) {
            int single = stops.get(0);
            for (int i = 0; i < length; i++) colors.add(single);
            return colors;
        }

        // Position of each character along the whole gradient, in [0, 1].
        double segmentCount = stops.size() - 1;
        for (int i = 0; i < length; i++) {
            double position = (double) i / (length - 1) * segmentCount;
            int segment = Math.min((int) position, stops.size() - 2);
            double ratio = position - segment;
            colors.add(blend(stops.get(segment), stops.get(segment + 1), ratio));
        }
        return colors;
    }

    /** Builds the coloured component. Empty text yields an empty component. */
    public static Component build(String text, List<Integer> stops) {
        if (text.isEmpty()) return Component.empty();

        if (stops.isEmpty()) {
            return Component.literal(text).withStyle(style -> style.withItalic(false));
        }

        // By code point: half an emoji on its own draws as an empty box.
        int[] letters = text.codePoints().toArray();
        List<Integer> colors = interpolate(stops, letters.length);
        MutableComponent result = Component.empty();
        for (int i = 0; i < letters.length; i++) {
            Style style = Style.EMPTY
                    .withColor(TextColor.fromRgb(colors.get(i)))
                    .withItalic(false);
            result.append(Component.literal(Character.toString(letters[i])).withStyle(style));
        }
        return result;
    }

    /** Single-colour name -- the common case, kept separate so it stays one component. */
    public static Component solid(String text, int rgb) {
        return Component.literal(text)
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)).withItalic(false));
    }

    /** Uncoloured name, italics still disabled. */
    public static Component plain(String text) {
        return Component.literal(text).withStyle(Style.EMPTY.withItalic(false));
    }

    /** The same text and colours in another text's bold, italics, font and the like. */
    public static Component styled(Component built, Style from) {
        MutableComponent result = built.plainCopy().withStyle(from
                .withColor(built.getStyle().getColor()).withItalic(from.isItalic()));
        for (Component part : built.getSiblings()) result.append(styled(part, from));
        return result;
    }

    /** The 16 legacy colours, for the quick palette row. */
    public static List<Integer> legacyPalette() {
        List<Integer> palette = new ArrayList<>(16);
        for (ChatFormatting formatting : ChatFormatting.values()) {
            Integer color = formatting.getColor();
            if (formatting.isColor() && color != null) palette.add(color);
        }
        return palette;
    }

    private static int blend(int from, int to, double ratio) {
        int r = channel(from, 16, to, ratio);
        int g = channel(from, 8, to, ratio);
        int b = channel(from, 0, to, ratio);
        return (r << 16) | (g << 8) | b;
    }

    private static int channel(int from, int shift, int to, double ratio) {
        int a = (from >> shift) & 0xFF;
        int b = (to >> shift) & 0xFF;
        return (int) Math.round(a + (b - a) * ratio);
    }
}
