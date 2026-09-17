package com.itemsmith.visual;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Reads and writes the label beside the aura, under the same root. */
public final class LabelStorage {

    private LabelStorage() {}

    public static final String KEY_LABEL = "label";

    /** The label a stack carries, or null. */
    public static ItemLabel read(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(ItemStamp.ROOT)) return null;

        CompoundTag root = data.copyTag().getCompound(ItemStamp.ROOT);
        return root.contains(KEY_LABEL) ? ItemLabel.fromTag(root.getCompound(KEY_LABEL)) : null;
    }

    /** Replaces the label, leaving the rest of {@code custom_data} untouched. */
    public static void write(ItemStack stack, ItemLabel label) {
        // Writing nothing to an item that carries nothing would still create an empty
        // custom_data component, which counts as a change everywhere that compares stacks.
        if ((label == null || !label.speaks()) && stack.get(DataComponents.CUSTOM_DATA) == null) return;

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();

            // A label that says nothing is not a label; storing it would leave data on the
            // item that can never render.
            if (label == null || !label.speaks()) {
                root.remove(KEY_LABEL);
            } else {
                root.put(KEY_LABEL, label.toTag());
            }

            if (root.isEmpty()) {
                tag.remove(ItemStamp.ROOT);
            } else {
                tag.put(ItemStamp.ROOT, root);
            }
        });
    }
}
