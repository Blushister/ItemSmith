package com.itemsmith.visual;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Reads and writes the aura inside {@code minecraft:custom_data}.
 *
 * <p>Beside the abilities under the same {@code itemsmith} root, so the validator can tell a
 * cosmetic change from a gameplay one and gate them separately: an event host can be trusted
 * with sparkles without being trusted with explosions.</p>
 */
public final class AuraStorage {

    private AuraStorage() {}

    public static final String KEY_AURA = "aura";

    /** The aura a stack carries, or null. */
    public static Aura read(ItemStack stack) {
        CompoundTag root = itemsmithTag(stack);
        if (root == null || !root.contains(KEY_AURA)) return null;

        return Aura.fromTag(root.getCompound(KEY_AURA));
    }

    /** Replaces the aura, leaving the rest of {@code custom_data} untouched. */
    public static void write(ItemStack stack, Aura aura) {
        // Writing nothing to an item that carries nothing would still create an empty
        // custom_data component, which counts as a change everywhere that compares stacks.
        if ((aura == null || !aura.visible()) && stack.get(DataComponents.CUSTOM_DATA) == null) return;

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();

            // An aura shown nowhere is not an aura; storing one would leave the item carrying
            // data that can never render.
            if (aura == null || !aura.visible()) {
                root.remove(KEY_AURA);
            } else {
                root.put(KEY_AURA, aura.toTag());
            }

            if (root.isEmpty()) {
                tag.remove(ItemStamp.ROOT);
            } else {
                tag.put(ItemStamp.ROOT, root);
            }
        });
    }

    /**
     * Cheap pre-check before reading the aura itself.
     *
     * <p>The renderer asks this of every stack it can see, every few ticks. Almost all of them
     * are ordinary items, and this keeps that case to one component lookup with no tag copy.
     * Everything about whether auras are affordable rests here.</p>
     */
    public static boolean mayHaveAura(ItemStack stack) {
        if (stack.isEmpty()) return false;

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(ItemStamp.ROOT);
    }

    private static CompoundTag itemsmithTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        return tag.contains(ItemStamp.ROOT) ? tag.getCompound(ItemStamp.ROOT) : null;
    }
}
