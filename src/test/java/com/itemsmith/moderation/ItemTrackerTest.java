package com.itemsmith.moderation;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the identification step every sweep depends on.
 *
 * <p>A sweep reads thousands of stacks, and almost all of them were never touched by the
 * editor. What decides whether the feature is affordable is that those stacks are rejected
 * without reading a tag -- so the cases below are mostly about what {@code editIdOf} does
 * with ordinary items.</p>
 */
class ItemTrackerTest {

    @BeforeAll
    static void bootstrapMinecraft() throws Exception {
        Class<?> loadingModList = Class.forName("net.neoforged.fml.loading.LoadingModList");
        loadingModList
                .getMethod("of", List.class, List.class, List.class, List.class, Map.class)
                .invoke(null, List.of(), List.of(), List.of(), List.of(), Map.of());

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    @DisplayName("a plain item has no edit id and costs no tag read")
    void plainItemIsRejected() {
        assertNull(ItemTracker.editIdOf(new ItemStack(Items.STONE)));
        assertNull(ItemTracker.editIdOf(ItemStack.EMPTY));
    }

    @Test
    @DisplayName("an item with unrelated custom data is still rejected")
    void foreignCustomDataIsRejected() {
        ItemStack stack = new ItemStack(Items.STONE);
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
                tag -> tag.putString("someothermod", "value"));

        assertNull(ItemTracker.editIdOf(stack));
    }

    @Test
    @DisplayName("a stamped item reports the edit id written into it")
    void stampedItemReportsItsId() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            var stamp = new net.minecraft.nbt.CompoundTag();
            stamp.putString(ItemStamp.KEY_EDIT_ID, "abc-123");
            tag.put(ItemStamp.ROOT, stamp);
        });

        assertEquals("abc-123", ItemTracker.editIdOf(stack));
    }

    @Test
    @DisplayName("an itemsmith item with no edit id yet is not mistaken for one")
    void stampedWithoutIdIsRejected() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack,
                tag -> tag.put(ItemStamp.ROOT, new net.minecraft.nbt.CompoundTag()));

        assertNull(ItemTracker.editIdOf(stack));
    }

    @Test
    @DisplayName("reading an id never mutates the stack it read")
    void readingDoesNotMutate() {
        ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            var stamp = new net.minecraft.nbt.CompoundTag();
            stamp.putString(ItemStamp.KEY_EDIT_ID, "abc-123");
            tag.put(ItemStamp.ROOT, stamp);
        });

        ItemStack before = stack.copy();
        for (int i = 0; i < 100; i++) ItemTracker.editIdOf(stack);

        // editIdOf reads through getUnsafe() for speed, so this guards the assumption that
        // buys that speed: nothing on this path writes.
        assertTrue(ItemStack.matches(before, stack));
    }

    @Test
    @DisplayName("the revocation list starts empty and answers without a world")
    void revocationListStartsEmpty() {
        RevocationRegistry.clear();

        assertEquals(0, RevocationRegistry.size());
        assertFalse(RevocationRegistry.isRevoked("abc-123"));
        assertFalse(RevocationRegistry.isRevoked(null));
    }

    @Test
    @DisplayName("revoking then restoring leaves nothing behind")
    void revokeThenRestore() {
        RevocationRegistry.clear();

        RevocationRegistry.revoke("abc-123");
        assertTrue(RevocationRegistry.isRevoked("abc-123"));
        assertEquals(1, RevocationRegistry.size());

        assertTrue(RevocationRegistry.restore("abc-123"));
        assertFalse(RevocationRegistry.isRevoked("abc-123"));
        assertFalse(RevocationRegistry.restore("abc-123"));

        RevocationRegistry.clear();
    }
}
