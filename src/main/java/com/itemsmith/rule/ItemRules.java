package com.itemsmith.rule;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.UUID;
import java.util.function.Consumer;

/**
 * Standing rules about an item, as opposed to things it does.
 *
 * <p>Soulbinding, expiry and owner locking have no trigger and no shape: they are true of
 * the item at all times. Forcing them into the ability grammar would have meant inventing a
 * trigger that means "always" and a shape that means "nothing", which is how a clean model
 * starts rotting.</p>
 */
public final class ItemRules {

    private ItemRules() {}

    private static final String ROOT = "rules";
    private static final String KEY_SOULBOUND = "soulbound";
    private static final String KEY_EXPIRE_HOURS = "expire_hours";
    private static final String KEY_OWNER_LOCK = "owner_lock";
    private static final String KEY_OWNER = "owner";

    /** Kept in the holder's inventory on death. */
    public static boolean soulbound(ItemStack stack) {
        CompoundTag rules = rules(stack);
        return rules != null && rules.getBoolean(KEY_SOULBOUND);
    }

    public static void soulbound(ItemStack stack, boolean value) {
        update(stack, rules -> {
            if (value) rules.putBoolean(KEY_SOULBOUND, true);
            else rules.remove(KEY_SOULBOUND);
        });
    }

    /** Hours before the item destroys itself; zero means it never expires. */
    public static int expireHours(ItemStack stack) {
        CompoundTag rules = rules(stack);
        return rules == null ? 0 : rules.getInt(KEY_EXPIRE_HOURS);
    }

    public static void expireHours(ItemStack stack, int hours) {
        update(stack, rules -> {
            if (hours > 0) rules.putInt(KEY_EXPIRE_HOURS, hours);
            else rules.remove(KEY_EXPIRE_HOURS);
        });
    }

    /** Usable only by the player it binds to on first use. */
    public static boolean ownerLock(ItemStack stack) {
        CompoundTag rules = rules(stack);
        return rules != null && rules.getBoolean(KEY_OWNER_LOCK);
    }

    public static void ownerLock(ItemStack stack, boolean value) {
        update(stack, rules -> {
            if (value) {
                rules.putBoolean(KEY_OWNER_LOCK, true);
            } else {
                rules.remove(KEY_OWNER_LOCK);
                rules.remove(KEY_OWNER);
            }
        });
    }

    /** The bound owner, or an empty string while the item is still unclaimed. */
    public static String owner(ItemStack stack) {
        CompoundTag rules = rules(stack);
        return rules == null ? "" : rules.getString(KEY_OWNER);
    }

    /** Free again for its next first user. */
    public static void releaseOwner(ItemStack stack) {
        if (!owner(stack).isEmpty()) update(stack, rules -> rules.remove(KEY_OWNER));
    }

    /** True when the item is bound to somebody else. Never binds it. */
    public static boolean isStranger(ItemStack stack, UUID who) {
        if (!mayHaveRules(stack) || !ownerLock(stack)) return false;

        String owner = owner(stack);
        return !owner.isEmpty() && !owner.equals(who.toString());
    }

    /**
     * Binds the item to a player.
     *
     * <p>Binding happens on first use rather than at creation, so staff can prepare a batch
     * of locked rewards without knowing in advance who each one goes to.</p>
     */
    public static void bindOwner(ItemStack stack, UUID owner) {
        update(stack, rules -> rules.putString(KEY_OWNER, owner.toString()));
    }

    /** Cheap pre-check: true when the stack carries any Itemsmith data at all. */
    public static boolean mayHaveRules(ItemStack stack) {
        if (stack.isEmpty()) return false;

        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        // contains() answers without copying, which matters: this runs on every interaction.
        return data != null && data.contains(ItemStamp.ROOT);
    }

    // -- plumbing ------------------------------------------------------------

    private static CompoundTag rules(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        if (!tag.contains(ItemStamp.ROOT)) return null;

        CompoundTag root = tag.getCompound(ItemStamp.ROOT);
        return root.contains(ROOT) ? root.getCompound(ROOT) : null;
    }

    private static void update(ItemStack stack, Consumer<CompoundTag> mutator) {
        // The same trap as the other writers: CustomData.update creates the component even
        // when the tag ends up empty, and an empty custom_data counts as a change to every
        // stack comparison in the mod. Removing nothing from nothing is not an edit.
        if (stack.get(DataComponents.CUSTOM_DATA) == null) {
            CompoundTag probe = new CompoundTag();
            mutator.accept(probe);
            if (probe.isEmpty()) return;
        }

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();
            CompoundTag rules = root.contains(ROOT) ? root.getCompound(ROOT) : new CompoundTag();

            mutator.accept(rules);

            if (rules.isEmpty()) root.remove(ROOT);
            else root.put(ROOT, rules);

            tag.put(ItemStamp.ROOT, root);
        });
    }
}
