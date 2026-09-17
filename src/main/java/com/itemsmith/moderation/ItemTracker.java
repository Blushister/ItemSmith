package com.itemsmith.moderation;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds and removes stamped items across the server.
 *
 * <p>Written around one performance rule: <em>bounded work, on demand only</em>. Nothing here
 * runs on a tick. A sweep visits the inventories of players who are online and nothing else --
 * no chunk iteration, no block entities, no offline player files. That caps the cost at
 * roughly a hundred slots per online player, which is a fraction of a millisecond even on a
 * busy server, and it caps it the same way whether the world is a week old or a year old.</p>
 *
 * <p>The other half of the rule is the pre-filter: {@link #isStamped} is a single data
 * component lookup, and the overwhelming majority of stacks fail it. The expensive part --
 * copying and reading the tag -- only happens for items Itemsmith actually made.</p>
 */
public final class ItemTracker {

    private ItemTracker() {}

    /** One stack found during a sweep. */
    public record Found(ServerPlayer holder, int slot, ItemStack stack) {}

    /** Every stamped stack carrying this edit id, across online players. */
    public static List<Found> locate(MinecraftServer server, String editId) {
        List<Found> found = new ArrayList<>();
        if (editId == null || editId.isEmpty()) return found;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            var inventory = player.getInventory();

            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (matches(stack, editId)) found.add(new Found(player, slot, stack));
            }

            // The ender chest is where an event reward tends to end up, so a sweep that
            // skipped it would report "gone" for items sitting one click away.
            var enderChest = player.getEnderChestInventory();
            for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
                ItemStack stack = enderChest.getItem(slot);
                if (matches(stack, editId)) found.add(new Found(player, -1 - slot, stack));
            }
        }
        return found;
    }

    /**
     * Deletes every online copy of an edit.
     *
     * @return how many stacks were removed
     */
    public static int revoke(MinecraftServer server, String editId) {
        int removed = 0;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            removed += purge(player, editId);
        }
        return removed;
    }

    /**
     * Clears one player's copies. Used by the sweep and again when they next log in.
     *
     * @return how many stacks were removed
     */
    public static int purge(ServerPlayer player, String editId) {
        int removed = 0;

        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (matches(stack, editId)) {
                DestructionLedger.record(editId, stack);
                inventory.setItem(slot, ItemStack.EMPTY);
                removed++;
            }
        }

        var enderChest = player.getEnderChestInventory();
        for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
            ItemStack stack = enderChest.getItem(slot);
            if (matches(stack, editId)) {
                DestructionLedger.record(editId, stack);
                enderChest.setItem(slot, ItemStack.EMPTY);
                removed++;
            }
        }
        return removed;
    }

    /** Clears every id in a set, in one pass over the inventory rather than one pass each. */
    public static int purgeAll(ServerPlayer player, java.util.Set<String> editIds) {
        if (editIds.isEmpty()) return 0;
        int removed = 0;

        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            String key = matchedKey(stack, editIds);
            if (key != null) {
                DestructionLedger.record(key, stack);
                inventory.setItem(slot, ItemStack.EMPTY);
                removed++;
            }
        }

        var enderChest = player.getEnderChestInventory();
        for (int slot = 0; slot < enderChest.getContainerSize(); slot++) {
            ItemStack stack = enderChest.getItem(slot);
            String key = matchedKey(stack, editIds);
            if (key != null) {
                DestructionLedger.record(key, stack);
                enderChest.setItem(slot, ItemStack.EMPTY);
                removed++;
            }
        }
        return removed;
    }

    /**
     * Whether a stack is covered by any of a set of keys.
     *
     * <p>Shared by the bulk purge and by the contact hooks, so a copy caught in a chest is
     * judged by exactly the rule that caught its siblings in an inventory.</p>
     */
    public static boolean matchesAny(ItemStack stack, java.util.Set<String> keys) {
        return matchedKey(stack, keys) != null;
    }

    /**
     * Which of the keys this stack answers to, or null.
     *
     * <p>The bare boolean was enough to delete the stack; the ledger needs to know which
     * revocation to credit it to, and a copy can be reached through any of its three
     * identities.</p>
     */
    public static String matchedKey(ItemStack stack, java.util.Set<String> keys) {
        // One component lookup, not three. This runs for every slot of every container a
        // player opens, and the answer for an ordinary stack has to come back after the
        // first read rather than after three identical ones.
        CompoundTag stamp = stampOf(stack);
        if (stamp == null) return null;

        String hit = inSet(stamp, ItemStamp.KEY_EDIT_ID, keys);
        if (hit != null) return hit;

        hit = inSet(stamp, ItemStamp.KEY_LINEAGE, keys);
        return hit != null ? hit : inSet(stamp, ItemStamp.KEY_LIBRARY, keys);
    }

    private static String inSet(CompoundTag stamp, String field, java.util.Set<String> keys) {
        String value = stamp.getString(field);
        return !value.isEmpty() && keys.contains(value) ? value : null;
    }

    /** Which numbered copy this is, or 0 when it was never part of an edition. */
    public static int editionOf(ItemStack stack) {
        CompoundTag stamp = stampOf(stack);
        return stamp == null ? 0 : stamp.getInt(ItemStamp.KEY_EDITION);
    }

    /** How many were minted in its edition, or 0 for an open-ended one. */
    public static int editionSizeOf(ItemStack stack) {
        CompoundTag stamp = stampOf(stack);
        return stamp == null ? 0 : stamp.getInt(ItemStamp.KEY_EDITION_OF);
    }

    // -- matching ------------------------------------------------------------

    /**
     * Whether a stack belongs to the thing being acted on.
     *
     * <p>Matched against the lineage as well as the edit id: revoking an event reward has to
     * catch every version of it that was ever handed out, not only the one that happens to be
     * named in the journal row.</p>
     */
    private static boolean matches(ItemStack stack, String key) {
        CompoundTag stamp = stampOf(stack);
        if (stamp == null) return false;

        // A library id names a whole edition. Pulling a bad reward means pulling all thirty
        // copies of it, not the one whose lineage happens to be in the journal row.
        return key.equals(field(stamp, ItemStamp.KEY_EDIT_ID))
                || key.equals(field(stamp, ItemStamp.KEY_LINEAGE))
                || key.equals(field(stamp, ItemStamp.KEY_LIBRARY));
    }

    private static String field(CompoundTag stamp, String name) {
        String value = stamp.getString(name);
        return value.isEmpty() ? null : value;
    }

    /**
     * The stamp tag itself, read without copying, or null when the stack was never edited.
     *
     * <p>This is the pre-filter the whole feature rests on: one map lookup on the component
     * holder, and the overwhelming majority of stacks in any container fail it here.</p>
     */
    private static CompoundTag stampOf(ItemStack stack) {
        if (stack.isEmpty()) return null;

        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(ItemStamp.ROOT)) return null;

        // Read straight from the live tag rather than through a copy. Nothing on this path
        // mutates it, and it is read thousands of times.
        return data.getUnsafe().getCompound(ItemStamp.ROOT);
    }

    /** The library entry a stack was minted from, or null. As cheap as the others. */
    public static String libraryOf(ItemStack stack) {
        return stampField(stack, ItemStamp.KEY_LIBRARY);
    }

    /** The lineage of a stack, or null. As cheap as {@link #editIdOf}. */
    public static String lineageOf(ItemStack stack) {
        return stampField(stack, ItemStamp.KEY_LINEAGE);
    }

    /** One field of the stamp, read without copying the tag. */
    private static String stampField(ItemStack stack, String key) {
        CompoundTag stamp = stampOf(stack);
        return stamp == null ? null : field(stamp, key);
    }

    /** The edit id stamped on a stack, or null. Cheap when the stack was never edited. */
    public static String editIdOf(ItemStack stack) {
        return stampField(stack, ItemStamp.KEY_EDIT_ID);
    }

}
