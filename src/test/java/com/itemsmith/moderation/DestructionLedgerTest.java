package com.itemsmith.moderation;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.itemsmith.editor.ItemStamp;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The running total behind "is this revocation dealt with?".
 *
 * <p>The number it produces is only honest if it is conservative, so what is guarded here is
 * mostly the direction of each error: a copy counted twice, or an edition size that shrank
 * because one copy happened not to carry it, would both make a revocation look more finished
 * than it is. That is the one way this must never be wrong, because the whole point of the
 * figure is to decide whether to stop worrying about an item.</p>
 */
class DestructionLedgerTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @BeforeEach
    @AfterEach
    void emptyEverything() {
        DestructionLedger.clear();
        RevocationRegistry.clear();
    }

    /** A copy as the library mints it: a library id, a number, and the size of the run. */
    private static ItemStack copy(String library, int edition, int of) {
        return copy(library, edition, of, 1);
    }

    private static ItemStack copy(String library, int edition, int of, int count) {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD, count);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag stamp = new CompoundTag();
            stamp.putString(ItemStamp.KEY_LIBRARY, library);
            if (edition > 0) stamp.putInt(ItemStamp.KEY_EDITION, edition);
            if (of > 0) stamp.putInt(ItemStamp.KEY_EDITION_OF, of);
            tag.put(ItemStamp.ROOT, stamp);
        });
        return stack;
    }

    @Test
    @DisplayName("nothing destroyed yet reads as no tally at all")
    void nothingYet() {
        assertNull(DestructionLedger.tally("LIB123"));
        assertNull(DestructionLedger.tally(null));
        assertEquals(0, DestructionLedger.size());
    }

    @Test
    @DisplayName("one destroyed copy is counted, numbered and sized")
    void oneCopy() {
        DestructionLedger.record("LIB123", copy("LIB123", 7, 30));

        DestructionLedger.Tally tally = DestructionLedger.tally("LIB123");
        assertEquals(1, tally.destroyed());
        assertEquals(30, tally.editionSize());
        assertEquals(Set.of(7), tally.editions());
        assertEquals(29, tally.unaccounted());
        assertTrue(tally.lastAt() > 0L);
    }

    @Test
    @DisplayName("several copies accumulate, and their numbers are kept")
    void severalCopies() {
        DestructionLedger.record("LIB123", copy("LIB123", 7, 30));
        DestructionLedger.record("LIB123", copy("LIB123", 4, 30));
        DestructionLedger.record("LIB123", copy("LIB123", 19, 30));

        DestructionLedger.Tally tally = DestructionLedger.tally("LIB123");
        assertEquals(3, tally.destroyed());
        assertEquals(Set.of(4, 7, 19), tally.editions());
        assertEquals(27, tally.unaccounted());
    }

    @Test
    @DisplayName("a stack of five counts as five, not as one")
    void stackSizeCounts() {
        DestructionLedger.record("LIB123", copy("LIB123", 0, 0, 5));

        assertEquals(5, DestructionLedger.tally("LIB123").destroyed());
    }

    @Test
    @DisplayName("an edition size already known is never shrunk by a copy that lost it")
    void editionSizeIsNeverLost() {
        DestructionLedger.record("LIB123", copy("LIB123", 7, 30));
        // A copy that went through an export, or an older stamp, carrying no edition_of.
        DestructionLedger.record("LIB123", copy("LIB123", 8, 0));

        DestructionLedger.Tally tally = DestructionLedger.tally("LIB123");
        assertEquals(30, tally.editionSize(), "losing the size would make the run look open-ended");
        assertEquals(2, tally.destroyed());
        assertEquals(28, tally.unaccounted());
    }

    @Test
    @DisplayName("an open edition reports a count and refuses to guess what is left")
    void openEdition() {
        DestructionLedger.record("LIB999", copy("LIB999", 3, 0));

        DestructionLedger.Tally tally = DestructionLedger.tally("LIB999");
        assertEquals(1, tally.destroyed());
        assertEquals(0, tally.editionSize());
        assertEquals(-1, tally.unaccounted(), "an open run has no number left to report");
    }

    @Test
    @DisplayName("destroying more copies than were minted never reports a negative remainder")
    void duplicatesDoNotGoNegative() {
        // Copies can be duplicated by creative mode or by a dupe bug, so the count can exceed
        // the edition. Reporting "-3 unaccounted for" would be worse than reporting none.
        for (int i = 0; i < 5; i++) DestructionLedger.record("LIB123", copy("LIB123", 1, 3));

        DestructionLedger.Tally tally = DestructionLedger.tally("LIB123");
        assertEquals(5, tally.destroyed());
        assertEquals(Set.of(1), tally.editions(), "the same number destroyed twice is one number");
        assertEquals(0, tally.unaccounted());
    }

    @Test
    @DisplayName("lifting a revocation forgets its total")
    void restoreForgetsTheTally() {
        RevocationRegistry.revoke("LIB123");
        DestructionLedger.record("LIB123", copy("LIB123", 7, 30));
        assertEquals(1, DestructionLedger.size());

        RevocationRegistry.restore("LIB123");

        // Otherwise a later revocation of the same item would open on a stale count.
        assertNull(DestructionLedger.tally("LIB123"));
        assertFalse(DestructionLedger.forget("LIB123"));
    }

    @Test
    @DisplayName("a destruction is credited to whichever identity was revoked")
    void creditedToTheRevokedIdentity() {
        ItemStack stack = copy("LIB123", 7, 30);

        assertEquals("LIB123", ItemTracker.matchedKey(stack, Set.of("LIB123")));
        assertNull(ItemTracker.matchedKey(stack, Set.of("something-else")));
        assertNull(ItemTracker.matchedKey(new ItemStack(Items.STONE), Set.of("LIB123")));
    }

    @Test
    @DisplayName("the edition is read off the stack, and absent on an ordinary item")
    void readingEditions() {
        assertEquals(7, ItemTracker.editionOf(copy("LIB123", 7, 30)));
        assertEquals(30, ItemTracker.editionSizeOf(copy("LIB123", 7, 30)));

        assertEquals(0, ItemTracker.editionOf(new ItemStack(Items.STONE)));
        assertEquals(0, ItemTracker.editionSizeOf(ItemStack.EMPTY));
    }

    @Test
    @DisplayName("the persisted shape survives a restart")
    void tallySurvivesAJsonRoundTrip() {
        // The ledger is only useful across sessions, and a record that Gson cannot read back
        // would lose every total on restart without saying anything.
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        var before = new java.util.LinkedHashMap<String, DestructionLedger.Tally>();
        before.put("LIB123", new DestructionLedger.Tally(7, 30, Set.of(4, 7, 19), 1700000000000L));

        String json = gson.toJson(before);
        Map<String, DestructionLedger.Tally> after = gson.fromJson(
                json, new TypeToken<java.util.LinkedHashMap<String, DestructionLedger.Tally>>() {}.getType());

        DestructionLedger.Tally tally = after.get("LIB123");
        assertEquals(7, tally.destroyed());
        assertEquals(30, tally.editionSize());
        assertEquals(Set.of(4, 7, 19), tally.editions());
        assertEquals(1700000000000L, tally.lastAt());
        assertEquals(23, tally.unaccounted());
    }

    @Test
    @DisplayName("an empty stack is never recorded")
    void emptyStackIsIgnored() {
        DestructionLedger.record("LIB123", ItemStack.EMPTY);
        DestructionLedger.record("", copy("LIB123", 7, 30));
        DestructionLedger.record(null, copy("LIB123", 7, 30));

        assertEquals(0, DestructionLedger.size());
    }
}
