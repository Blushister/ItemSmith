package com.itemsmith.client.color;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Interpolation is pure arithmetic, so it is tested without booting Minecraft.
 * These are the boundaries a staff member reaches by accident: one stop, an empty
 * name, a name shorter than the stop list.
 */
class GradientBuilderTest {

    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;

    @Test
    @DisplayName("a single stop paints every character the same colour")
    void singleStopIsUniform() {
        List<Integer> colors = GradientBuilder.interpolate(List.of(RED), 5);

        assertEquals(5, colors.size());
        assertTrue(colors.stream().allMatch(c -> c == RED));
    }

    @Test
    @DisplayName("the first and last characters land exactly on the outer stops")
    void endpointsAreExact() {
        List<Integer> colors = GradientBuilder.interpolate(List.of(RED, BLUE), 9);

        assertEquals(RED, colors.get(0));
        assertEquals(BLUE, colors.get(colors.size() - 1));
    }

    @Test
    @DisplayName("the midpoint of a two-stop gradient is the blend of both")
    void midpointIsBlended() {
        List<Integer> colors = GradientBuilder.interpolate(List.of(RED, BLUE), 3);

        // Red fades out while blue fades in; both channels sit halfway.
        assertEquals(0x800080, colors.get(1));
    }

    @Test
    @DisplayName("a gradient with more stops than characters still resolves")
    void moreStopsThanCharacters() {
        List<Integer> colors = GradientBuilder.interpolate(GradientBuilder.PRESET_RAINBOW, 2);

        assertEquals(2, colors.size());
        assertEquals(GradientBuilder.PRESET_RAINBOW.get(0), colors.get(0));
        assertEquals(GradientBuilder.PRESET_RAINBOW.get(5), colors.get(1));
    }

    @Test
    @DisplayName("a one-character name takes the first stop rather than dividing by zero")
    void singleCharacterDoesNotDivideByZero() {
        List<Integer> colors = GradientBuilder.interpolate(List.of(RED, BLUE), 1);

        assertEquals(List.of(RED), colors);
    }

    @Test
    @DisplayName("no stops and no length yield nothing at all")
    void emptyInputs() {
        assertTrue(GradientBuilder.interpolate(List.of(), 5).isEmpty());
        assertTrue(GradientBuilder.interpolate(List.of(RED), 0).isEmpty());
        assertTrue(GradientBuilder.interpolate(List.of(RED), -3).isEmpty());
    }

    @Test
    @DisplayName("the legacy palette holds the 16 chat colours")
    void legacyPaletteIsComplete() {
        assertEquals(16, GradientBuilder.legacyPalette().size());
    }
}
