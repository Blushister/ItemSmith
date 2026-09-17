package com.itemsmith.library;

import com.itemsmith.log.EditRecord;
import com.itemsmith.visual.ItemLabel;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The counting an edition depends on.
 *
 * <p>A numbered edition is a promise: ten copies means ten, and the eleventh person being
 * told no is the feature working. The arithmetic is small enough to get wrong quietly, and
 * the failure only shows up on a server where eleven people are holding a sword that says
 * "3 / 10".</p>
 */
class LibraryEntryTest {

    private static LibraryEntry entry(int copies, int limit) {
        return new LibraryEntry("K7M2QX", "Lame d'Aube", "minecraft:netherite_sword",
                "Alice", 1000L, "Halloween", copies, limit);
    }

    @Test
    @DisplayName("an open edition never runs out")
    void openEditionNeverExhausts() {
        LibraryEntry open = entry(9999, 0);

        assertFalse(open.exhausted());
        assertEquals(10000, open.nextEdition());
    }

    @Test
    @DisplayName("a finite edition runs out at exactly its limit")
    void finiteEditionStopsAtTheLimit() {
        assertFalse(entry(0, 10).exhausted());
        assertFalse(entry(9, 10).exhausted());

        // The tenth copy is handed out, and then it is over. Off by one here is the difference
        // between a limited edition and a lie.
        assertTrue(entry(10, 10).exhausted());
        assertTrue(entry(11, 10).exhausted());
    }

    @Test
    @DisplayName("copies are numbered from one")
    void editionsStartAtOne() {
        assertEquals(1, entry(0, 10).nextEdition());
        assertEquals(2, entry(1, 10).withCopies(1).nextEdition());
    }

    @Test
    @DisplayName("everything about an entry is searchable, id included")
    void haystackCoversWhatStaffType() {
        String hay = entry(0, 10).haystack();

        for (String term : new String[]{"k7m2qx", "aube", "alice", "halloween", "sword"}) {
            assertTrue(hay.contains(term), "search should match " + term);
        }
    }

    @Test
    @DisplayName("an entry read back from an older file is repaired, not fatal")
    void nullFieldsAreRepaired() {
        LibraryEntry legacy = new LibraryEntry(null, null, null, null, 0, null, 0, 0);

        assertEquals("", legacy.id());
        assertEquals("", legacy.occasion());
        legacy.haystack();
    }

    @Test
    @DisplayName("a journal entry defaults to being an edit")
    void recordDefaultsToEdit() {
        EditRecord legacy = new EditRecord("e1", "Alice", "uuid", 1000,
                "minecraft:stick", "Baguette", 0, "L1", null, null);

        assertEquals(EditRecord.Kind.EDIT, legacy.kind());
        assertEquals("", legacy.subject());
    }

    @Test
    @DisplayName("a handout carries who received it, and is searchable by them")
    void handoutRemembersTheRecipient() {
        EditRecord handout = new EditRecord("K7M2QX#3", "Alice", "uuid", 2000,
                "minecraft:netherite_sword", "Lame", 1, "K7M2QX",
                EditRecord.Kind.HANDOUT, "Bob");

        assertEquals(EditRecord.Kind.HANDOUT, handout.kind());
        assertTrue(handout.haystack().contains("bob"),
                "after an event the question is who got it, so the name has to be searchable");
    }

    @Test
    @DisplayName("a label survives a round trip and defaults to saying nothing")
    void labelRoundTrip() {
        assertFalse(new ItemLabel().speaks(), "an item should not announce itself by default");

        ItemLabel label = new ItemLabel();
        label.theme(ItemLabel.Theme.RELIC);
        label.showOrigin(true);
        label.showAbilities(false);
        label.color(0x3399FF);

        ItemLabel read = ItemLabel.fromTag(label.toTag());

        assertEquals(ItemLabel.Theme.RELIC, read.theme());
        assertTrue(read.speaks());
        assertTrue(read.showOrigin());
        assertFalse(read.showAbilities());
        assertEquals(0x3399FF, read.color());
    }

    @Test
    @DisplayName("the occasion text and the occasion toggle do not share a key")
    void occasionTextAndToggleAreSeparate() {
        // They did, briefly: writing the string over the boolean made the toggle read false
        // ever after, so an item with an occasion stopped showing it the moment it was saved.
        ItemLabel label = new ItemLabel();
        label.theme(ItemLabel.Theme.PLAIN);
        label.occasion("Halloween 2026");
        label.showOccasion(true);

        ItemLabel read = ItemLabel.fromTag(label.toTag());

        assertEquals("Halloween 2026", read.occasion());
        assertTrue(read.showOccasion(), "the toggle must survive the text being written");
    }

    @Test
    @DisplayName("free lines survive, and cannot grow without bound")
    void freeLinesAreKeptAndCapped() {
        ItemLabel label = new ItemLabel();
        label.theme(ItemLabel.Theme.ARCANE);
        for (int i = 0; i < ItemLabel.MAX_LINES + 4; i++) label.lines().add("line " + i);

        ItemLabel read = ItemLabel.fromTag(label.toTag());

        assertEquals(ItemLabel.MAX_LINES, read.lines().size());
        assertEquals("line 0", read.lines().get(0));
    }

    @Test
    @DisplayName("recolouring the window alone is enough to make a label worth storing")
    void frameAloneSpeaks() {
        ItemLabel label = new ItemLabel();
        assertFalse(label.speaks());

        label.frame(true);
        assertTrue(label.speaks(), "a repainted tooltip is a label even with no extra lines");
        assertTrue(ItemLabel.fromTag(label.toTag()).frame());
    }

    @Test
    @DisplayName("an unreadable theme falls back rather than vanishing")
    void unknownThemeFallsBack() {
        CompoundTag tag = new CompoundTag();
        tag.putString("theme", "baroque");

        assertEquals(ItemLabel.Theme.NONE, ItemLabel.fromTag(tag).theme());
    }
}
