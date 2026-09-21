package com.itemsmith.compat.simplytooltips;

import com.itemsmith.visual.ItemLabel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The colours handed to Simply Tooltips, checked without Simply Tooltips installed.
 *
 * <p>Its theme is a record of nineteen bare integers, which is a shape where a mistake does
 * not look like a mistake: one field out of place paints the body text in the border's colour
 * and reads as a bug in their mod. So the count is asserted, every channel is asserted to be
 * opaque, and the accent is asserted to actually reach the parts that carry the item's
 * identity.</p>
 */
class SimplyTooltipsThemeTest {

    private static final int ACCENT = 0x3FA9F5;

    private static ItemLabel labelled(ItemLabel.Theme theme) {
        ItemLabel label = new ItemLabel();
        label.theme(theme);
        label.color(ACCENT);
        return label;
    }

    @Test
    @DisplayName("the theme has exactly as many colours as their record has fields")
    void countMatchesTheRecord() {
        assertEquals(19, SimplyTooltipsTheme.CHANNELS.size());
        assertEquals(SimplyTooltipsTheme.CHANNELS.size(),
                SimplyTooltipsTheme.colours(labelled(ItemLabel.Theme.RELIC)).length);
    }

    /**
     * A channel with a zero alpha is an invisible border, and every one of these is drawn
     * rather than blended -- so a missing alpha is a part of the panel that silently vanishes.
     */
    @Test
    @DisplayName("every channel is fully opaque")
    void everyChannelIsOpaque() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            int[] colours = SimplyTooltipsTheme.colours(labelled(theme));
            for (int i = 0; i < colours.length; i++) {
                assertEquals(0xFF, colours[i] >>> 24,
                        theme + " channel " + SimplyTooltipsTheme.CHANNELS.get(i)
                                + " must be opaque");
            }
        }
    }

    @Test
    @DisplayName("the item's accent reaches the parts that carry its identity")
    void accentReachesTheBorderAndTheName() {
        int[] colours = SimplyTooltipsTheme.colours(labelled(ItemLabel.Theme.ARCANE));

        assertEquals(0xFF000000 | ACCENT, colours[SimplyTooltipsTheme.CHANNELS.indexOf("border")]);
        assertEquals(0xFF000000 | ACCENT, colours[SimplyTooltipsTheme.CHANNELS.indexOf("name")]);
    }

    /**
     * Body text keeps a neutral colour on purpose: it is read, not decorated, and an accent
     * chosen for a border is very often unreadable as a paragraph.
     */
    @Test
    @DisplayName("body text does not take the accent")
    void bodyStaysReadable() {
        int[] colours = SimplyTooltipsTheme.colours(labelled(ItemLabel.Theme.ARCANE));
        assertFalse((colours[SimplyTooltipsTheme.CHANNELS.indexOf("body")] & 0xFFFFFF) == ACCENT);
    }

    @Test
    @DisplayName("a missing label still produces a whole theme")
    void nullIsSurvivable() {
        int[] colours = SimplyTooltipsTheme.colours(null);
        assertEquals(19, colours.length);
        assertEquals("DEFAULT", SimplyTooltipsTheme.borderStyle(null));
    }

    // -- borders --------------------------------------------------------------

    @Test
    @DisplayName("every preset names a border")
    void everyPresetNamesABorder() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            String border = SimplyTooltipsTheme.borderStyle(labelled(theme));
            assertNotNull(border);
            assertFalse(border.isBlank(), theme + " must name a border");
            assertEquals(border.toUpperCase(java.util.Locale.ROOT), border,
                    "their constants are upper case");
        }
    }

    /**
     * The presets exist to look different from each other. Mapping most of them onto the same
     * border would undo that the moment Simply Tooltips takes over the window.
     */
    @Test
    @DisplayName("the presets do not all collapse onto one border")
    void bordersStaySpread() {
        Set<String> borders = new HashSet<>();
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            borders.add(SimplyTooltipsTheme.borderStyle(labelled(theme)));
        }
        assertTrue(borders.size() >= 6,
                "expected the presets to reach several borders, got " + borders);
    }

    @Test
    @DisplayName("an item's own choice wins over its preset's")
    void itemChoiceWins() {
        ItemLabel label = labelled(ItemLabel.Theme.ARCANE);
        label.hostStyle("bee");

        assertEquals("BEE", SimplyTooltipsTheme.borderStyle(label));
    }
}
