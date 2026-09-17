package com.itemsmith.visual;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Reads and writes the skin beside the aura, under the same root.
 *
 * <p>The read path is on the render hot path -- every item drawn in a GUI or the world asks
 * -- so it never copies a tag: one {@code contains} on the component, then a look into the
 * unsafe view. That is what makes it affordable to ask of every stack the game renders.</p>
 */
public final class SkinStorage {

    private SkinStorage() {}

    public static final String KEY_SKIN = "skin";

    /** The skin a stack wears, or null. Cheap enough to call per render. */
    public static ItemSkin read(ItemStack stack) {
        if (stack.isEmpty()) return null;

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(ItemStamp.ROOT)) return null;

        CompoundTag root = data.getUnsafe().getCompound(ItemStamp.ROOT);
        return root.contains(KEY_SKIN) ? ItemSkin.byId(root.getString(KEY_SKIN)) : null;
    }

    /** Replaces the skin, leaving the rest of {@code custom_data} untouched. */
    public static void write(ItemStack stack, ItemSkin skin) {
        // Writing nothing to an item that carries nothing would still create an empty
        // custom_data component, which counts as a change everywhere that compares stacks.
        if (skin == null && stack.get(DataComponents.CUSTOM_DATA) == null) return;

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();

            if (skin == null) {
                root.remove(KEY_SKIN);
            } else {
                root.putString(KEY_SKIN, skin.id());
            }

            if (root.isEmpty()) {
                tag.remove(ItemStamp.ROOT);
            } else {
                tag.put(ItemStamp.ROOT, root);
            }
        });
    }
}
