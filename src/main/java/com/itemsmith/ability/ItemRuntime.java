package com.itemsmith.ability;

import com.itemsmith.editor.ItemStamp;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.function.Consumer;

/**
 * State the item carries with it: per-ability cooldowns and a use counter.
 *
 * <p>This is what a datapack cannot do. A scoreboard tracks a <em>player</em>; a function
 * cannot follow one particular sword as it is dropped, traded, stored in an ender chest and
 * picked up three days later by someone else. State written here rides along with the stack,
 * which is what lets an ability have a real cooldown and a real history.</p>
 */
public final class ItemRuntime {

    private ItemRuntime() {}

    private static final String KEY_COOLDOWNS = "cooldowns";
    private static final String KEY_COUNTER = "counter";

    /**
     * Wall clock, in millis, until which the entry is spent. Zero when it is ready.
     *
     * <p>Keyed by a free string rather than a fixed enum, so every ability on an item holds
     * its own independent cooldown.</p>
     */
    public static long cooldownUntil(ItemStack stack, String key) {
        CompoundTag root = itemsmithTag(stack);
        if (root == null || !root.contains(KEY_COOLDOWNS)) return 0L;
        return root.getCompound(KEY_COOLDOWNS).getLong(key);
    }

    public static boolean isReady(ItemStack stack, String key, long now) {
        return now >= cooldownUntil(stack, key);
    }

    /** Seconds left before the entry is usable again; zero when ready. */
    public static int remainingSeconds(ItemStack stack, String key, long now) {
        long until = cooldownUntil(stack, key);
        return until <= now ? 0 : (int) Math.ceil((until - now) / 1000.0D);
    }

    public static void startCooldown(ItemStack stack, String key, int seconds) {
        long until = System.currentTimeMillis() + seconds * 1000L;
        update(stack, root -> {
            CompoundTag cooldowns = root.contains(KEY_COOLDOWNS)
                    ? root.getCompound(KEY_COOLDOWNS) : new CompoundTag();
            cooldowns.putLong(key, until);
            root.put(KEY_COOLDOWNS, cooldowns);
        });
    }

    /** How many times the item has fired an ability. Feeds the growth tuning. */
    public static int counter(ItemStack stack) {
        CompoundTag root = itemsmithTag(stack);
        return root == null ? 0 : root.getInt(KEY_COUNTER);
    }

    public static void incrementCounter(ItemStack stack) {
        update(stack, root -> root.putInt(KEY_COUNTER, root.getInt(KEY_COUNTER) + 1));
    }

    /** Back to an item that never fired anything. */
    public static void reset(ItemStack stack) {
        CompoundTag root = itemsmithTag(stack);
        if (root == null || !(root.contains(KEY_COOLDOWNS) || root.contains(KEY_COUNTER))) return;

        update(stack, tag -> {
            tag.remove(KEY_COOLDOWNS);
            tag.remove(KEY_COUNTER);
        });
    }

    // -- plumbing ------------------------------------------------------------

    private static CompoundTag itemsmithTag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        return tag.contains(ItemStamp.ROOT) ? tag.getCompound(ItemStamp.ROOT) : null;
    }

    /** Mutates the itemsmith sub-tag, leaving the rest of {@code custom_data} untouched. */
    private static void update(ItemStack stack, Consumer<CompoundTag> mutator) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            CompoundTag root = tag.contains(ItemStamp.ROOT)
                    ? tag.getCompound(ItemStamp.ROOT) : new CompoundTag();
            mutator.accept(root);
            tag.put(ItemStamp.ROOT, root);
        });
    }
}
