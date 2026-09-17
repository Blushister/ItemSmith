package com.itemsmith.moderation;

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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The question the contact hooks ask, on every container opening and every pickup.
 *
 * <p>Two things are being protected here. The first is reach: a revoked reward has to be
 * recognised whichever of its three identities it carries, because a copy handed out from the
 * library and a copy re-edited afterwards are the same prize and staff revoked the prize. The
 * second is cost, and it is the reason the feature is affordable at all: with nothing revoked
 * the answer must come back without the stack being read, since the question is asked every
 * time anybody anywhere opens a chest.</p>
 */
class RevocationCoverageTest {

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
    void emptyTheList() {
        RevocationRegistry.clear();
    }

    /** An item carrying one field of the Itemsmith stamp. */
    private static ItemStack stamped(String key, String value) {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag stamp = new CompoundTag();
            stamp.putString(key, value);
            tag.put(ItemStamp.ROOT, stamp);
        });
        return stack;
    }

    @Test
    @DisplayName("with nothing revoked, nothing is covered and no stack is read")
    void emptyListCoversNothing() {
        assertTrue(RevocationRegistry.isEmpty());

        assertFalse(RevocationRegistry.covers(stamped(ItemStamp.KEY_EDIT_ID, "abc-123")));
        assertFalse(RevocationRegistry.covers(new ItemStack(Items.STONE)));
        assertFalse(RevocationRegistry.covers(ItemStack.EMPTY));
    }

    @Test
    @DisplayName("a revoked edit id is covered")
    void editIdIsCovered() {
        RevocationRegistry.revoke("abc-123");

        assertTrue(RevocationRegistry.covers(stamped(ItemStamp.KEY_EDIT_ID, "abc-123")));
        assertFalse(RevocationRegistry.covers(stamped(ItemStamp.KEY_EDIT_ID, "def-456")));
    }

    @Test
    @DisplayName("a revoked lineage catches every version that was ever handed out")
    void lineageIsCovered() {
        RevocationRegistry.revoke("line-1");

        // The edit id changes each time the item is applied; the lineage is what makes the
        // third version of a reward the same reward as the first.
        assertTrue(RevocationRegistry.covers(stamped(ItemStamp.KEY_LINEAGE, "line-1")));
    }

    @Test
    @DisplayName("a revoked library id catches the whole edition")
    void libraryIdIsCovered() {
        RevocationRegistry.revoke("LIB123");

        // Pulling a bad reward means pulling all thirty copies minted from that entry.
        assertTrue(RevocationRegistry.covers(stamped(ItemStamp.KEY_LIBRARY, "LIB123")));
    }

    @Test
    @DisplayName("ordinary items are never covered, however long the list gets")
    void ordinaryItemsAreLeftAlone() {
        for (int i = 0; i < 50; i++) RevocationRegistry.revoke("edit-" + i);

        assertFalse(RevocationRegistry.covers(new ItemStack(Items.STONE)));
        assertFalse(RevocationRegistry.covers(new ItemStack(Items.DIAMOND_SWORD)));
        assertFalse(RevocationRegistry.covers(stamped(ItemStamp.KEY_EDIT_ID, "not-revoked")));
    }

    @Test
    @DisplayName("lifting a revocation stops the contact hooks destroying the item")
    void restoreStopsCoverage() {
        ItemStack stack = stamped(ItemStamp.KEY_EDIT_ID, "abc-123");

        RevocationRegistry.revoke("abc-123");
        assertTrue(RevocationRegistry.covers(stack));

        RevocationRegistry.restore("abc-123");
        assertFalse(RevocationRegistry.covers(stack));
        assertTrue(RevocationRegistry.isEmpty());
    }

    @Test
    @DisplayName("asking never changes the stack that was asked about")
    void askingDoesNotMutate() {
        RevocationRegistry.revoke("other");
        ItemStack stack = stamped(ItemStamp.KEY_EDIT_ID, "abc-123");
        ItemStack before = stack.copy();

        for (int i = 0; i < 100; i++) RevocationRegistry.covers(stack);

        // The match reads through getUnsafe() for speed. This guards the assumption that
        // buys it, on the path that now runs for every slot of every container opened.
        assertTrue(ItemStack.matches(before, stack));
    }
}
