package com.itemsmith.log;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers what makes the journal readable: one row per thing, not per event.
 *
 * <p>The screen is only as good as this collapse. If an item edited five times still produces
 * five rows, or if two unrelated items share a row, the moderation view is worse than useless
 * -- it is confidently wrong about what a staff member handed out.</p>
 */
class EditJournalGroupingTest {

    @BeforeEach
    void emptyJournal() {
        EditJournal.clear();
    }

    private static EditRecord entry(String editId, String author, long time,
                                    String itemId, String name, String lineage) {
        return EditRecord.edit(editId, author, "uuid-" + author, time, itemId, name, 0, lineage);
    }

    @Test
    @DisplayName("repeated edits of one item collapse into a single row")
    void repeatedEditsCollapse() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", "L1"));
        EditJournal.add(entry("e2", "Alice", 2000, "minecraft:diamond_sword", "Lame", "L1"));
        EditJournal.add(entry("e3", "Bob", 3000, "minecraft:diamond_sword", "Lame d'Aube", "L1"));

        List<JournalGroup> groups = EditJournal.groups("", EditJournal.Grouping.ITEM, 40);

        assertEquals(1, groups.size());
        assertEquals(3, groups.get(0).edits());

        // The group describes the item as it stands now, not as it was first created.
        assertEquals("Lame d'Aube", groups.get(0).label());
        assertEquals("Bob", groups.get(0).lastAuthor());
        assertEquals("e3", groups.get(0).latestEdit());
    }

    @Test
    @DisplayName("two items of the same kind stay apart")
    void distinctLineagesStayApart() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Une", "L1"));
        EditJournal.add(entry("e2", "Alice", 2000, "minecraft:diamond_sword", "Deux", "L2"));

        assertEquals(2, EditJournal.groups("", EditJournal.Grouping.ITEM, 40).size());
    }

    @Test
    @DisplayName("by type, everything of one kind lands on one row")
    void byTypeCollapsesTheKind() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Une", "L1"));
        EditJournal.add(entry("e2", "Alice", 2000, "minecraft:diamond_sword", "Deux", "L2"));
        EditJournal.add(entry("e3", "Alice", 3000, "minecraft:stick", "Baguette", "L3"));

        List<JournalGroup> groups = EditJournal.groups("", EditJournal.Grouping.TYPE, 40);

        assertEquals(2, groups.size());
        assertEquals("minecraft:stick", groups.get(0).itemId());
        assertEquals(1, groups.get(0).edits());
        assertEquals(2, groups.get(1).edits());
    }

    @Test
    @DisplayName("entries with no lineage collapse on base item and name")
    void legacyEntriesFallBackToNameAndType() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", ""));
        EditJournal.add(entry("e2", "Bob", 2000, "minecraft:diamond_sword", "Lame", ""));
        EditJournal.add(entry("e3", "Alice", 3000, "minecraft:diamond_sword", "Autre", ""));

        List<JournalGroup> groups = EditJournal.groups("", EditJournal.Grouping.ITEM, 40);

        // A guess, but the only identity such an entry has: one row per pass is the list the
        // grouping exists to replace.
        assertEquals(2, groups.size());
        assertEquals("Autre", groups.get(0).label());
        assertEquals(2, groups.get(1).edits());
    }

    @Test
    @DisplayName("a row with no lineage can still be acted on through its latest edit")
    void legacyRowsStayActionable() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", ""));
        EditJournal.add(entry("e2", "Alice", 2000, "minecraft:diamond_sword", "Lame", ""));

        JournalGroup group = EditJournal.groups("", EditJournal.Grouping.ITEM, 40).get(0);

        // The edit id is stamped into the item, so it still finds the copy in circulation.
        assertEquals("e2", group.target());
    }

    @Test
    @DisplayName("an item type is not something you can revoke")
    void typeRowsCarryNoTarget() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", "L1"));

        assertEquals("", EditJournal.groups("", EditJournal.Grouping.TYPE, 40).get(0).target());
        assertEquals("L1", EditJournal.groups("", EditJournal.Grouping.ITEM, 40).get(0).target());
    }

    @Test
    @DisplayName("the history of a group is its own edits, newest first")
    void historyIsScopedAndOrdered() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", "L1"));
        EditJournal.add(entry("other", "Bob", 1500, "minecraft:stick", "Baguette", "L2"));
        EditJournal.add(entry("e2", "Alice", 2000, "minecraft:diamond_sword", "Lame", "L1"));

        List<EditRecord> history = EditJournal.history("L1", EditJournal.Grouping.ITEM, 24);

        assertEquals(2, history.size());
        assertEquals("e2", history.get(0).editId());
        assertEquals("e1", history.get(1).editId());
    }

    @Test
    @DisplayName("the filter applies before the collapse, not after")
    void filterAppliesToEntries() {
        EditJournal.add(entry("e1", "Alice", 1000, "minecraft:diamond_sword", "Lame", "L1"));
        EditJournal.add(entry("e2", "Bob", 2000, "minecraft:stick", "Baguette", "L2"));

        List<JournalGroup> groups = EditJournal.groups("bob", EditJournal.Grouping.ITEM, 40);

        assertEquals(1, groups.size());
        assertEquals("L2", groups.get(0).key());
    }

    @Test
    @DisplayName("an entry from a journal written before lineages existed is repaired, not fatal")
    void nullLineageIsRepaired() {
        // Exactly what Gson hands back from a journal file saved by an older build. Left as
        // null it took down grouping in one mode and packet encoding in the other.
        EditRecord legacy = EditRecord.edit("e1", "Alice", "uuid", 1000,
                "minecraft:diamond_sword", "Lame", 0, null);

        assertEquals("", legacy.lineage());
        legacy.haystack();

        EditJournal.add(legacy);

        assertEquals(1, EditJournal.groups("", EditJournal.Grouping.ITEM, 40).size());
        assertEquals(1, EditJournal.groups("", EditJournal.Grouping.TYPE, 40).size());

        // The click that crashed: by type, then open the row.
        assertEquals(1,
                EditJournal.history("minecraft:diamond_sword", EditJournal.Grouping.TYPE, 24).size());
    }

    @Test
    @DisplayName("the limit caps rows without truncating a row's count")
    void limitCapsGroupsNotEdits() {
        EditJournal.add(entry("a1", "Alice", 1000, "minecraft:stick", "Une", "L1"));
        EditJournal.add(entry("a2", "Alice", 1100, "minecraft:stick", "Une", "L1"));
        EditJournal.add(entry("b1", "Alice", 1200, "minecraft:stick", "Deux", "L2"));

        List<JournalGroup> groups = EditJournal.groups("", EditJournal.Grouping.ITEM, 1);

        assertEquals(1, groups.size());

        // L2 is the newest, so it takes the only slot -- and L1's entries must not be counted
        // into it just because they were walked afterwards.
        assertEquals("L2", groups.get(0).key());
        assertEquals(1, groups.get(0).edits());
        assertTrue(EditJournal.size() == 3);
    }
}
