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
    @Test
    @DisplayName("Legendary Tooltips takes the window but leaves the rows")
    void legendaryTakesOnlyTheFrame() {
        assertFalse(TooltipHost.LEGENDARY_TOOLTIPS.drawsOwnPanel());
        assertTrue(TooltipHost.LEGENDARY_TOOLTIPS.buildsRows());
        assertTrue(TooltipHost.LEGENDARY_TOOLTIPS.redrawsName());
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
     * which is worse than the duplicate this whole class exists to prevent.
     */
    @Test
    @DisplayName("nobody removes the name without redrawing it")
    void nameIsNeverLost() {
        for (TooltipHost host : TooltipHost.values()) {
            assertEquals(host.buildsRows(), host.redrawsName(),
                    host + " must redraw the name exactly when it builds the rows");
        }
    }
}
