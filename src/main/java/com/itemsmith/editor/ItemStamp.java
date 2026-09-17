package com.itemsmith.editor;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;

/**
 * Marks every item the editor produces.
 *
 * <p>The stamp answers a question that is otherwise unanswerable weeks later: where does
 * this item come from? It carries the author, when the edit happened, and a unique edit id
 * that ties the item back to a line in the audit log.</p>
 *
 * <p>The layout below is a data format, not an implementation detail: items stamped today
 * must stay readable by later versions. Change it only deliberately.</p>
 */
public final class ItemStamp {

    private ItemStamp() {}

    /** Root key inside {@code minecraft:custom_data}. */
    public static final String ROOT = "itemsmith";

    public static final String KEY_AUTHOR = "author";
    public static final String KEY_AUTHOR_ID = "author_id";
    public static final String KEY_TIMESTAMP = "timestamp";
    public static final String KEY_EDIT_ID = "edit_id";

    /** Set by the owner-lock effect the first time someone uses the item. */
    public static final String KEY_OWNER = "owner";

    /**
     * Identifies the item across its whole history.
     *
     * <p>{@link #KEY_EDIT_ID} changes every time the item is applied, so it names an
     * <em>event</em>, not a thing. Without a second id that survives re-editing, "this sword"
     * cannot be spoken about at all: five edits look like five unrelated items, and revoking
     * an event reward would only catch whichever version happened to be in circulation.</p>
     */
    public static final String KEY_LINEAGE = "lineage";

    /** Id of the library entry a copy was minted from, when it came off the shelf. */
    public static final String KEY_LIBRARY = "library";

    /** Which copy this is. Numbered from one, at the moment it is handed out. */
    public static final String KEY_EDITION = "edition";

    /** How many copies the edition runs to, when it is finite. */
    public static final String KEY_EDITION_OF = "edition_of";

    /** What the item was made for: an event, a season, a reason. Free text. */
    public static final String KEY_OCCASION = "occasion";

    /** Writes the stamp in place, replacing any previous one. */
    public static UUID apply(ItemStack stack, ServerPlayer author) {
        UUID editId = UUID.randomUUID();

        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            // Merge into the existing root rather than replacing it. The effect list and the
            // owner binding live under the same key: building a fresh compound here would
            // wipe every effect the staff member had just configured, a millisecond after
            // the validator accepted them.
            CompoundTag stamp = root.contains(ROOT) ? root.getCompound(ROOT) : new CompoundTag();

            stamp.putString(KEY_AUTHOR, author.getGameProfile().getName());
            stamp.putString(KEY_AUTHOR_ID, author.getUUID().toString());
            stamp.putLong(KEY_TIMESTAMP, System.currentTimeMillis());
            stamp.putString(KEY_EDIT_ID, editId.toString());

            // Assigned once and never rewritten: this is what makes an item the same item
            // after a second, third and fourth pass through the editor.
            if (!stamp.contains(KEY_LINEAGE)) {
                stamp.putString(KEY_LINEAGE, UUID.randomUUID().toString());
            }

            root.put(ROOT, stamp);
        });

        return editId;
    }

    /**
     * Records who an owner-locked item belongs to, without disturbing the rest of the stamp.
     *
     * <p>Binding on first use rather than at creation time means staff can prepare a batch of
     * locked rewards without knowing in advance who will receive each one.</p>
     */
    public static void bindOwner(ItemStack stack, UUID owner) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, root -> {
            CompoundTag stamp = root.contains(ROOT) ? root.getCompound(ROOT) : new CompoundTag();
            stamp.putString(KEY_OWNER, owner.toString());
            root.put(ROOT, stamp);
        });
    }

    /** The lineage of a stack, or an empty string when it carries no stamp. */
    public static String lineageOf(ItemStack stack) {
        CompoundTag stamp = read(stack);
        return stamp == null ? "" : stamp.getString(KEY_LINEAGE);
    }

    /** The stamp carried by a stack, or null when it was never edited by Itemsmith. */
    public static CompoundTag read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        return tag.contains(ROOT) ? tag.getCompound(ROOT) : null;
    }
}
