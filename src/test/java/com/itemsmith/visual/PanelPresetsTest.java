package com.itemsmith.visual;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the presets against the failure they were written to fix.
 *
 * <p>The first set of panels was five variations on one idea: a picture on the left, a name
 * beside it, a line underneath, and a different border each time. That reads as one design
 * with five skins, which is what "make them more varied" meant. So the test that matters here
 * is not that each preset is valid but that no two are the same shape -- a check the renderer
 * cannot make and a screenshot only reveals one preset at a time.</p>
 *
 * <p>The rest is consistency between a block and the fields its kind actually uses, because a
 * rule with no style or a picture with no frame draws nothing at all and leaves a gap in the
 * panel that looks like a rendering bug.</p>
 */
class PanelPresetsTest {

    @Test
    @DisplayName("every theme has a layout, and only the vanilla one is undecorated")
    void everyThemeResolves() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout layout = PanelPresets.of(theme);
            assertNotNull(layout, theme + " has no layout");

            if (theme == ItemLabel.Theme.NONE) {
                assertFalse(layout.decorated(), "the vanilla theme must draw nothing");
                assertTrue(layout.prologue().isEmpty());
                assertTrue(layout.epilogue().isEmpty());
            } else {
                assertTrue(layout.decorated(), theme + " draws nothing");
                assertFalse(layout.prologue().isEmpty(), theme + " has no rows above the body");
            }
        }
    }

    @Test
    @DisplayName("no two presets are the same shape")
    void presetsAreActuallyDifferent() {
        Set<List<PanelLayout.Kind>> shapes = new HashSet<>();
        int decorated = 0;

        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout layout = PanelPresets.of(theme);
            if (!layout.decorated()) continue;
            decorated++;

            List<PanelLayout.Kind> shape = new ArrayList<>();
            for (PanelLayout.Block block : layout.prologue()) shape.add(block.kind());
            shape.add(null);                                    // the body sits here
            for (PanelLayout.Block block : layout.epilogue()) shape.add(block.kind());

            assertTrue(shapes.add(shape),
                    theme + " stacks its rows exactly like another preset: " + shape);
        }
        assertTrue(decorated >= 9, "only " + decorated + " decorated presets to choose from");
    }

    @Test
    @DisplayName("the widths differ, and all of them fit on a modest screen")
    void widthsAreVariedAndSane() {
        Set<Integer> widths = new HashSet<>();
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout layout = PanelPresets.of(theme);
            if (!layout.decorated()) continue;

            assertTrue(layout.width() >= 140 && layout.width() <= 240,
                    theme + " is " + layout.width() + " wide, which is not a tooltip");
            widths.add(layout.width());
        }
        assertTrue(widths.size() >= 6, "the presets nearly all share a width: " + widths);
    }

    @Test
    @DisplayName("a block always carries the fields its own kind draws with")
    void blocksAreInternallyConsistent() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout layout = PanelPresets.of(theme);
            List<PanelLayout.Block> blocks = new ArrayList<>(layout.prologue());
            blocks.addAll(layout.epilogue());

            for (PanelLayout.Block block : blocks) {
                assertNotNull(block.kind(), theme + " has a block with no kind");
                assertNotNull(block.align(), theme + " has a " + block.kind() + " with no alignment");

                switch (block.kind()) {
                    // A rule with no style, or a picture with no frame, draws nothing and
                    // leaves a hole the height of the row.
                    case RULE -> assertNotNull(block.rule(), theme + " has a rule with no style");
                    case ICON, ICON_NAME -> assertNotNull(block.frame(),
                            theme + " has a picture with no frame");
                    case GAP -> assertTrue(block.size() > 0, theme + " has a gap of no height");
                    default -> {
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("the window colours stay opaque whatever accent is chosen")
    void windowColoursAreOpaque() {
        for (int accent : new int[]{0x000000, 0xFFFFFF, 0x8A3FD1, 0xFFE27A}) {
            for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
                PanelLayout layout = PanelPresets.of(theme);
                if (!layout.decorated()) continue;

                // A transparent ground would put the world behind the text; a transparent
                // border would simply vanish.
                assertEquals(0xF0, layout.background(accent) >>> 24, theme + " ground is see-through");
                assertEquals(0xFF, layout.borderStart(accent) >>> 24, theme + " border is see-through");
                assertEquals(0xFF, layout.borderEnd(accent) >>> 24, theme + " border is see-through");
            }
        }
    }

    @Test
    @DisplayName("the ground is darker than the accent it was tinted from")
    void groundStaysDark() {
        // The panel is read against, not read. A tint that came out near the accent itself
        // would drown white body text.
        PanelLayout relic = PanelPresets.of(ItemLabel.Theme.RELIC);
        int accent = 0xFFE27A;
        int ground = relic.background(accent) & 0xFFFFFF;

        assertTrue(((ground >> 16) & 0xFF) < ((accent >> 16) & 0xFF) / 3);
        assertTrue((ground & 0xFF) < (accent & 0xFF) / 3 + 1);
    }

    /**
     * No preset says the item's name twice.
     *
     * <p>Two presets give the picture a row of its own and the name another. When another
     * mod's model took over the picture's row it brought a copy of the name with it, and
     * those two came out naming the item twice -- a fault in the substitution rather than in
     * the presets, but this is where it shows.</p>
     */
    @Test
    @DisplayName("no preset names the item more than once")
    void oneNamePerPreset() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout panel = PanelPresets.of(theme);

            int naming = 0;
            for (PanelLayout.Block block : panel.rows()) {
                if (block.kind() == PanelLayout.Kind.ICON_NAME
                        || block.kind() == PanelLayout.Kind.NAME) {
                    naming++;
                }
            }
            assertTrue(naming <= 1, theme + " names the item " + naming + " times");
        }
    }

    /**
     * A preset that shows the item shows its name in the same row.
     *
     * <p>The picture is not always Itemsmith's to draw: handed to another tooltip mod, the
     * head row shows that mod's turning model instead. A preset that puts the picture in one
     * row and the name in another leaves the borrowed model stranded above a name it has
     * nothing to do with, which is what two of these used to do.</p>
     */
    @Test
    @DisplayName("a preset that shows the item names it in the same row")
    void theHeadHoldsTogether() {
        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout panel = PanelPresets.of(theme);

            boolean picture = panel.rows().stream()
                    .anyMatch(block -> block.kind() == PanelLayout.Kind.ICON);
            assertFalse(picture, theme + " puts the picture in a row of its own");

            boolean combined = panel.rows().stream()
                    .anyMatch(block -> block.kind() == PanelLayout.Kind.ICON_NAME);
            boolean separate = panel.rows().stream()
                    .anyMatch(block -> block.kind() == PanelLayout.Kind.NAME);

            assertFalse(combined && separate,
                    theme + " has both a combined head and a name row");
        }
    }
}
