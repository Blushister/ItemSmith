package com.itemsmith.compat;

import com.itemsmith.compat.TooltipHost.Preference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the rule that stops two mods drawing the same tooltip.
 *
 * <p>The bug this prevents was found on a live server: an item's name drawn twice, in two
 * nested frames, because Legendary Tooltips and Itemsmith had both been told to restyle the
 * window. The fix is that the window has one owner, and the part worth testing is the choosing
 * -- which is why {@code choose} takes booleans rather than asking the mod list itself.</p>
 */
class TooltipHostTest {

    @Test
    @DisplayName("with no tooltip mod installed, Itemsmith draws its own")
    void aloneItDrawsItself() {
        assertEquals(TooltipHost.ITEMSMITH,
                TooltipHost.choose(false, false, Preference.AUTO));
    }

    @Test
    @DisplayName("Simply Tooltips wins over Legendary Tooltips")
    void simplyWins() {
        assertEquals(TooltipHost.SIMPLY_TOOLTIPS,
                TooltipHost.choose(true, true, Preference.AUTO));
        assertEquals(TooltipHost.SIMPLY_TOOLTIPS,
                TooltipHost.choose(true, false, Preference.AUTO));
        assertEquals(TooltipHost.LEGENDARY_TOOLTIPS,
                TooltipHost.choose(false, true, Preference.AUTO));
    }

    @Test
    @DisplayName("an explicit preference is honoured when that mod is there")
    void preferenceHonoured() {
        assertEquals(TooltipHost.LEGENDARY_TOOLTIPS,
                TooltipHost.choose(true, true, Preference.LEGENDARY_TOOLTIPS));
        assertEquals(TooltipHost.ITEMSMITH,
                TooltipHost.choose(true, true, Preference.ITEMSMITH));
    }

    /**
     * The case that matters when a pack changes: asking for a mod that has been removed must
     * land on whatever is left, never on nothing.
     */
    @Test
    @DisplayName("a preference for an absent mod falls back rather than going silent")
    void absentPreferenceFallsBack() {
        assertEquals(TooltipHost.LEGENDARY_TOOLTIPS,
                TooltipHost.choose(false, true, Preference.SIMPLY_TOOLTIPS));
        assertEquals(TooltipHost.ITEMSMITH,
                TooltipHost.choose(false, false, Preference.SIMPLY_TOOLTIPS));
        assertEquals(TooltipHost.ITEMSMITH,
                TooltipHost.choose(false, false, Preference.LEGENDARY_TOOLTIPS));
    }

    @Test
    @DisplayName("a null preference is read as AUTO rather than throwing")
    void nullIsAuto() {
        assertEquals(TooltipHost.SIMPLY_TOOLTIPS, TooltipHost.choose(true, false, null));
    }

    /**
     * The two halves of the decision are not the same question, and conflating them is what
     * produced a frame inside a frame.
     */
    /**
     * Legendary Tooltips draws a picture and leaves the game's name line under it, so a panel
     * that adds its own head comes out with two of each. It keeps the rules, the tags and the
     * foot; it gives up the one row that mod was always going to draw.
     */
    @Test
    @DisplayName("Legendary Tooltips takes the window and the head, but not the rows")
    void legendaryTakesTheFrameAndTheHead() {
        assertFalse(TooltipHost.LEGENDARY_TOOLTIPS.drawsOwnPanel());
        assertTrue(TooltipHost.LEGENDARY_TOOLTIPS.buildsRows());
        assertFalse(TooltipHost.LEGENDARY_TOOLTIPS.redrawsName());
    }

    @Test
    @DisplayName("only Itemsmith's own renderer draws the head")
    void oneHeadPerTooltip() {
        assertTrue(TooltipHost.ITEMSMITH.redrawsName());
        assertFalse(TooltipHost.SIMPLY_TOOLTIPS.redrawsName());
        assertFalse(TooltipHost.LEGENDARY_TOOLTIPS.redrawsName());
    }

    @Test
    @DisplayName("Simply Tooltips takes everything, so Itemsmith adds nothing")
    void simplyTakesTheLot() {
        assertFalse(TooltipHost.SIMPLY_TOOLTIPS.drawsOwnPanel());
        assertFalse(TooltipHost.SIMPLY_TOOLTIPS.buildsRows());
        assertFalse(TooltipHost.SIMPLY_TOOLTIPS.redrawsName());
    }

    /**
     * Removing the name while somebody else owns the head leaves an item with no name at all,
     * which is worse than the duplicate this whole class exists to prevent. The panel only
     * ever takes the line out when this says it will draw one, so the two answers being the
     * same question is the guarantee.
     */
    @Test
    @DisplayName("nobody draws a head without owning the window it sits in")
    void theHeadBelongsToTheOwner() {
        for (TooltipHost host : TooltipHost.values()) {
            if (!host.redrawsName()) continue;

            assertTrue(host.drawsOwnPanel(),
                    host + " draws the head, so it must own the window around it");
            assertTrue(host.buildsRows(),
                    host + " draws the head, so it must build the rows under it");
        }
    }

    // -- the item's choice against the server's default ------------------------

    /**
     * The bug this pair of rules fixes: every Itemsmith item was handed to whichever tooltip
     * mod the pack installed, which made the preset editor above it decide nothing at all.
     */
    @Test
    @DisplayName("an item with no opinion follows the server's default")
    void defaultAppliesToTheSilent() {
        assertEquals(Preference.ITEMSMITH,
                TooltipHost.effective(Preference.AUTO, Preference.ITEMSMITH));
        assertEquals(Preference.SIMPLY_TOOLTIPS,
                TooltipHost.effective(Preference.AUTO, Preference.SIMPLY_TOOLTIPS));
        assertEquals(Preference.ITEMSMITH, TooltipHost.effective(null, null));
    }

    @Test
    @DisplayName("an item that names a mod overrides the server's default")
    void theItemWins() {
        assertEquals(Preference.SIMPLY_TOOLTIPS,
                TooltipHost.effective(Preference.SIMPLY_TOOLTIPS, Preference.ITEMSMITH));
        assertEquals(Preference.ITEMSMITH,
                TooltipHost.effective(Preference.ITEMSMITH, Preference.SIMPLY_TOOLTIPS));
    }

    /**
     * Two items on the same client must be able to disagree: one drawn as a ledger by
     * Itemsmith, the next in Simply Tooltips' ornate frame.
     */
    @Test
    @DisplayName("two items on one client can have different owners")
    void itemsMayDisagree() {
        TooltipHost ours = TooltipHost.choose(true, true,
                TooltipHost.effective(Preference.ITEMSMITH, Preference.AUTO));
        TooltipHost theirs = TooltipHost.choose(true, true,
                TooltipHost.effective(Preference.SIMPLY_TOOLTIPS, Preference.AUTO));

        assertEquals(TooltipHost.ITEMSMITH, ours);
        assertEquals(TooltipHost.SIMPLY_TOOLTIPS, theirs);
    }

    /** A house style of AUTO still means "whatever is installed", as it always did. */
    @Test
    @DisplayName("a default of AUTO still reaches for an installed tooltip mod")
    void autoDefaultStillDefers() {
        Preference asked = TooltipHost.effective(Preference.AUTO, Preference.AUTO);
        assertEquals(TooltipHost.SIMPLY_TOOLTIPS, TooltipHost.choose(true, true, asked));
        assertEquals(TooltipHost.ITEMSMITH, TooltipHost.choose(false, false, asked));
    }
}
