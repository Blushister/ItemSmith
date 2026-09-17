package com.itemsmith.ability;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes the ability list inside {@code minecraft:custom_data}.
 *
 * <p>Abilities live beside the edit stamp under the same {@code itemsmith} root, which is
 * what lets the validator tell "this staff member changed abilities" from "this staff member
 * rewrote arbitrary NBT" and gate the two separately.</p>
 */
public final class AbilityStorage {

    private AbilityStorage() {}

    public static final String KEY_ABILITIES = "abilities";

    /** Abilities carried by a stack, in stored order. Empty when there are none. */
    public static List<Ability> read(ItemStack stack) {
        List<Ability> abilities = new ArrayList<>();

        CompoundTag root = itemsmithTag(stack);
        if (root == null || !root.contains(KEY_ABILITIES)) return abilities;

        ListTag list = root.getList(KEY_ABILITIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Ability ability = Ability.fromTag(list.getCompound(i));
            if (ability != null) abilities.add(ability);
        }
        return abilities;
    }

    /** Replaces the ability list, leaving the rest of {@code custom_data} untouched. */
    public static void write(ItemStack stack, List<Ability> abilities) {
        // Writing nothing to an item that carries nothing would still create an empty
        // custom_data component, which counts as a change everywhere that compares stacks.
        if ((abilities.isEmpty()) && stack.get(DataComponents.CUSTOM_DATA) == null) return;

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();

            if (abilities.isEmpty()) {
                root.remove(KEY_ABILITIES);
            } else {
                ListTag list = new ListTag();
                for (Ability ability : abilities) list.add(ability.toTag());
                root.put(KEY_ABILITIES, list);
            }

            if (root.isEmpty()) {
                tag.remove(ItemStamp.ROOT);
            } else {
                tag.put(ItemStamp.ROOT, root);
            }
        });
    }

    /**
     * An ability together with where it sits in the item's own list.
     *
     * <p>The position matters as much as the ability: it keys the cooldown, and the tooltip
     * counts from the full list. Handing out a filtered list without it is how two unrelated
     * abilities came to share one cooldown.</p>
     */
    public record Slotted(Ability ability, int slot) {}

    /** Abilities that fire on a given trigger, each with its true index. */
    public static List<Slotted> forTrigger(ItemStack stack, Trigger trigger) {
        List<Slotted> matching = new ArrayList<>();

        List<Ability> all = read(stack);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).trigger() == trigger) matching.add(new Slotted(all.get(i), i));
        }
        return matching;
    }

    /**
     * Cheap pre-check before reading the full list.
     *
     * <p>The hit and mine handlers run on every swing and every block in the world; the
     * overwhelming majority of stacks carry nothing at all, and this keeps that case down to
     * a single component lookup.</p>
     */
    public static boolean mayHaveAbilities(ItemStack stack) {
        if (stack.isEmpty()) return false;

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        // contains() answers without copying. copyTag() would deep-copy the whole tag just
        // to test one key -- on every swing and every broken block.
        return data != null && data.contains(ItemStamp.ROOT);
    }

    private static CompoundTag itemsmithTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        return tag.contains(ItemStamp.ROOT) ? tag.getCompound(ItemStamp.ROOT) : null;
    }
}
