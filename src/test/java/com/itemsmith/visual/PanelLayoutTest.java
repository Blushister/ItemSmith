package com.itemsmith.visual;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A hand-arranged layout is written by one client and drawn by every other.
 *
 * <p>That is the whole reason this needs testing rather than only looking right on screen.
 * The tag travels on the item, so the reader has to survive a layout that was truncated,
 * written by an older version, or built by somebody who edited the NBT by hand to see what
 * would happen. A width taken on trust is a tooltip that covers the screen of whoever looks
 * at the item, and they never chose to see it.</p>
 */
class PanelLayoutTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static PanelLayout sample() {
        return new PanelLayout(184, 0.14F, PanelLayout.Corner.NOTCH,
                List.of(PanelLayout.Block.iconName(PanelLayout.Frame.DIAMOND, PanelLayout.Align.LEFT),
                        PanelLayout.Block.badges(PanelLayout.Align.CENTRE),
                        PanelLayout.Block.rule(PanelLayout.Rule.GEM)),
                List.of(PanelLayout.Block.gap(3), PanelLayout.Block.foot()));
    }

    @Test
    @DisplayName("a layout survives the trip to NBT and back unchanged")
    void roundTrip() {
        PanelLayout before = sample();
        PanelLayout after = PanelLayout.fromTag(before.toTag());

        assertEquals(before, after);
        assertEquals(3, after.bodyIndex());
        assertEquals(5, after.rows().size());
    }

    @Test
    @DisplayName("an absurd width is clamped rather than believed")
    void widthIsClamped() {
        CompoundTag tag = sample().toTag();
        tag.putInt("w", 4000);
        assertEquals(PanelLayout.MAX_WIDTH, PanelLayout.fromTag(tag).width());

        tag.putInt("w", -50);
        assertEquals(PanelLayout.MIN_WIDTH, PanelLayout.fromTag(tag).width());
    }

    @Test
    @DisplayName("a tint bright enough to drown the text is clamped")
    void tintIsClamped() {
        CompoundTag tag = sample().toTag();
        tag.putFloat("t", 5.0F);

        // The ground is read against, not read.
        assertEquals(PanelLayout.MAX_TINT, PanelLayout.fromTag(tag).tint(), 0.0001F);
    }

    @Test
    @DisplayName("a layout with more rows than anyone could want is cut down")
    void rowsAreCapped() {
        List<PanelLayout.Block> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) many.add(PanelLayout.Block.rule(PanelLayout.Rule.THIN));

        PanelLayout huge = new PanelLayout(180, 0.1F, PanelLayout.Corner.NONE, many, many);
        PanelLayout read = PanelLayout.fromTag(huge.toTag());

        assertTrue(read.rows().size() <= PanelLayout.MAX_ROWS,
                "read back " + read.rows().size() + " rows");
    }

    @Test
    @DisplayName("a row of a kind this version does not know is dropped, not fatal")
    void unknownRowsAreSkipped() {
        CompoundTag tag = sample().toTag();
        CompoundTag stranger = new CompoundTag();
        stranger.putString("k", "SOMETHING_FROM_THE_FUTURE");
        tag.getList("p", 10).add(stranger);

        PanelLayout read = PanelLayout.fromTag(tag);
        assertNotNull(read);
        assertEquals(3, read.prologue().size(), "the unknown row should simply not be there");
    }

    @Test
    @DisplayName("moving a row across the body is what puts it under the text")
    void rowsMoveAcrossTheBody() {
        PanelLayout before = sample();
        List<PanelLayout.Block> rows = new ArrayList<>(before.rows());

        // Take the tags from the head and drop them at the very end.
        PanelLayout.Block tags = rows.remove(1);
        rows.add(tags);
        PanelLayout after = before.withRows(rows, before.bodyIndex() - 1);

        assertEquals(2, after.prologue().size());
        assertEquals(3, after.epilogue().size());
        assertTrue(after.hasBadges());
        assertEquals(PanelLayout.Kind.BADGES,
                after.epilogue().get(after.epilogue().size() - 1).kind());
    }

    @Test
    @DisplayName("cycling a row changes only what that kind of row draws with")
    void cyclingStaysInItsLane() {
        PanelLayout.Block rule = PanelLayout.Block.rule(PanelLayout.Rule.THIN);
        assertEquals(PanelLayout.Rule.TICKED, rule.cycleVariant().rule());
        assertSame(rule.align(), rule.cycleAlign().align(), "a rule has nothing to range");

        PanelLayout.Block name = PanelLayout.Block.name(PanelLayout.Align.LEFT);
        assertEquals(PanelLayout.Align.CENTRE, name.cycleAlign().align());
        assertEquals(name, name.cycleVariant(), "a name has no variant to cycle");
    }

    @Test
    @DisplayName("a label uses its own layout when it has one, and its preset otherwise")
    void labelPrefersItsOwnLayout() {
        ItemLabel label = new ItemLabel();
        label.theme(ItemLabel.Theme.ARCANE);
        assertNull(label.layout());
        assertEquals(PanelPresets.of(ItemLabel.Theme.ARCANE), label.panel());

        PanelLayout mine = sample().withWidth(200);
        label.layout(mine);
        assertEquals(mine, label.panel());

        // And it travels with the item rather than being rebuilt from the theme.
        ItemLabel read = ItemLabel.fromTag(label.toTag());
        assertEquals(mine, read.panel());

        read.layout(null);
        assertEquals(PanelPresets.of(ItemLabel.Theme.ARCANE), read.panel());
    }

    @Test
    @DisplayName("an empty or missing tag means no custom layout, not a broken one")
    void emptyTagIsNoLayout() {
        assertNull(PanelLayout.fromTag(null));
        assertNull(PanelLayout.fromTag(new CompoundTag()));
    }

    // -- the window's colours --------------------------------------------------

    /**
     * Three files painted a tooltip window and each carried its own copy of this arithmetic.
     * They had begun to disagree, which is why it lives here now and why it is worth a test.
     */
    @Test
    @DisplayName("the background fades downward and stays as opaque as vanilla's")
    void backgroundFades() {
        PanelLayout panel = PanelPresets.of(ItemLabel.Theme.RELIC);
        int accent = 0x3FA9F5;

        int top = panel.background(accent);
        int bottom = panel.backgroundEnd(accent);

        assertEquals(top >>> 24, bottom >>> 24, "both ends keep vanilla's alpha");
        assertTrue((bottom & 0xFF) <= (top & 0xFF), "the bottom is never lighter");
        assertTrue((bottom & 0xFFFFFF) < (top & 0xFFFFFF) || (top & 0xFFFFFF) == 0,
                "a coloured ground actually fades");
    }

    @Test
    @DisplayName("the border runs from the accent to a darker version of itself")
    void borderHasDepth() {
        PanelLayout panel = PanelPresets.of(ItemLabel.Theme.FRAMED);
        int accent = 0x3FA9F5;

        assertEquals(0xFF000000 | accent, panel.borderStart(accent));
        assertEquals(0xFF, panel.borderEnd(accent) >>> 24, "the border is never see-through");
        assertTrue((panel.borderEnd(accent) & 0xFFFFFF) < (accent & 0xFFFFFF));
    }

    // -- the row kind that was folded away -------------------------------------

    /**
     * A model row briefly existed on its own, before it became clear that a head row and a
     * model row are the same row wearing different pictures. Items were saved with one, and
     * they have to open with a head rather than one row short of a panel.
     */
    @Test
    @DisplayName("a layout saved with the old model row opens with a head row")
    void theOldModelRowBecomesAHead() {
        CompoundTag saved = new PanelLayout(180, 0.1F, PanelLayout.Corner.BRACKET,
                List.of(PanelLayout.Block.rule(PanelLayout.Rule.THIN)),
                List.of(PanelLayout.Block.foot())).toTag();

        CompoundTag model = new CompoundTag();
        model.putString("k", "MODEL");
        model.putString("a", "CENTRE");
        saved.getList("p", 10).add(0, model);

        PanelLayout read = PanelLayout.fromTag(saved);

        assertEquals(PanelLayout.Kind.ICON_NAME, read.prologue().get(0).kind());
        assertTrue(read.namesItem(), "the panel names the item again");
        assertEquals(3, read.rows().size(), "no row was lost on the way in");
    }

    @Test
    @DisplayName("a row kind from a future version is dropped, not guessed at")
    void unknownKindsAreDropped() {
        CompoundTag saved = new PanelLayout(180, 0.1F, PanelLayout.Corner.NONE,
                List.of(PanelLayout.Block.rule(PanelLayout.Rule.THIN)), List.of()).toTag();

        CompoundTag strange = new CompoundTag();
        strange.putString("k", "SOMETHING_LATER");
        saved.getList("p", 10).add(strange);

        assertEquals(1, PanelLayout.fromTag(saved).rows().size());
    }

    // -- a title that can be read ----------------------------------------------

    /**
     * The accent paints the title and, dimmed, the ground beneath it. A dark one used to give
     * a name in near-black on near-black, and nothing refused it or said so.
     */
    @Test
    @DisplayName("a dark accent still leaves a title that can be read")
    void darkAccentsAreLifted() {
        PanelLayout panel = PanelPresets.of(ItemLabel.Theme.RELIC);

        for (int accent : new int[]{0x000000, 0x101010, 0x1A0B2E, 0x2B1D0E}) {
            int title = panel.titleColour(accent);
            assertTrue(contrast(title, panel.background(accent)) >= 2.9F,
                    "accent " + Integer.toHexString(accent) + " must be readable on its ground");
        }
    }

    @Test
    @DisplayName("an accent that already reads is left exactly as it was chosen")
    void paleAccentsAreUntouched() {
        PanelLayout panel = PanelPresets.of(ItemLabel.Theme.RELIC);

        for (int accent : new int[]{0xD89255, 0xFFFFFF, 0x55FF55, 0x3FA9F5}) {
            assertEquals(0xFF000000 | accent, panel.titleColour(accent),
                    "a colour that already contrasts is the colour that was picked");
        }
    }

    @Test
    @DisplayName("every preset leaves every palette colour readable")
    void everyPresetAndPalette() {
        int[] palette = {0xD89255, 0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFFF55,
                         0x55FF55, 0x55FFFF, 0x5555FF, 0xAA00AA, 0xFF55FF, 0x202020};

        for (ItemLabel.Theme theme : ItemLabel.Theme.values()) {
            PanelLayout panel = PanelPresets.of(theme);
            if (!panel.decorated()) continue;

            for (int accent : palette) {
                assertTrue(contrast(panel.titleColour(accent), panel.background(accent)) >= 2.9F,
                        theme + " with accent " + Integer.toHexString(accent));
            }
        }
    }

    /** The web's ratio, repeated here so the test does not trust the code it is testing. */
    private static float contrast(int first, int second) {
        float a = luminance(first);
        float b = luminance(second);
        return (Math.max(a, b) + 0.05F) / (Math.min(a, b) + 0.05F);
    }

    private static float luminance(int rgb) {
        return 0.2126F * channel((rgb >> 16) & 0xFF)
                + 0.7152F * channel((rgb >> 8) & 0xFF)
                + 0.0722F * channel(rgb & 0xFF);
    }

    private static float channel(int value) {
        float v = value / 255.0F;
        return v <= 0.03928F ? v / 12.92F : (float) Math.pow((v + 0.055F) / 1.055F, 2.4F);
    }
}
