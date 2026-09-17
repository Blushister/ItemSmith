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
 * Converts items made by the previous, flat effect system into abilities.
 *
 * <p>The old format was a list of {@code effects}, each a fixed behaviour with a chance, a
 * power and a duration. Every one of them turns out to be expressible in the grammar, which
 * is a decent sign the grammar is the right shape -- and it means an item stamped last week
 * keeps working without anyone touching it.</p>
 *
 * <p>Migration is read-only until the item is saved again: nothing rewrites a player's
 * inventory behind their back.</p>
 */
public final class LegacyEffects {

    private LegacyEffects() {}

    private static final String KEY_EFFECTS = "effects";

    /** True when the stack still carries the old format and no new one. */
    public static boolean needsMigration(ItemStack stack) {
        CompoundTag root = root(stack);
        return root != null
                && root.contains(KEY_EFFECTS)
                && !root.contains(AbilityStorage.KEY_ABILITIES);
    }

    /** The old effect list, expressed as abilities. Empty when there is nothing to convert. */
    public static List<Ability> migrate(ItemStack stack) {
        List<Ability> abilities = new ArrayList<>();

        CompoundTag root = root(stack);
        if (root == null || !root.contains(KEY_EFFECTS)) return abilities;

        ListTag list = root.getList(KEY_EFFECTS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Ability converted = convert(list.getCompound(i));
            if (converted != null) abilities.add(converted);
        }
        return abilities;
    }

    private static Ability convert(CompoundTag tag) {
        String id = tag.getString("id");
        double chance = tag.contains("chance") ? tag.getDouble("chance") : 1.0D;
        double power = tag.getDouble("power");
        int duration = tag.getInt("duration");

        Ability ability = switch (id) {
            case "explosion" -> onHit(Shape.TARGET, Action.BURST, power, 0);
            case "freeze" -> onHit(Shape.TARGET, Action.FREEZE, 0, duration);
            case "lightning" -> onHit(Shape.TARGET, Action.SMITE, 0, 0);
            case "lifesteal" -> onHit(Shape.HOLDER, Action.HEAL, Math.max(1, power * 4), 0);
            case "poison" -> brewed(Action.BREW, "minecraft:poison", power, duration);
            case "wither" -> brewed(Action.BREW, "minecraft:wither", power, duration);
            case "blindness" -> brewed(Action.BREW, "minecraft:blindness", 1, duration);
            case "knockback" -> onHit(Shape.TARGET, Action.LAUNCH, power, 0);
            case "chain_lightning" -> onHit(Shape.CHAIN, Action.DAMAGE, Math.max(1, power), 0);

            case "telekinesis", "xp_magnet", "magnet" ->
                    held(Shape.AURA, Action.YANK, Math.max(1, power), 0);
            case "auto_smelt" -> null;
            case "veinminer" -> mined(Shape.VEIN, Action.SHATTER, Math.max(1, power / 32.0D));

            case "last_stand" -> {
                Ability value = new Ability(Trigger.ON_HURT, Shape.HOLDER);
                value.actions().add(new ActionStep(Action.CHEAT_DEATH, power, 0, ""));
                value.tuning(Tuning.COOLDOWN, duration);
                yield value;
            }

            case "progressive" -> {
                Ability value = new Ability(Trigger.ON_HIT, Shape.TARGET);
                value.actions().add(ActionStep.defaultFor(Action.DAMAGE));
                value.tuning(Tuning.GROWTH, power);
                yield value;
            }

            // Soulbound, expiry and owner lock are item rules rather than abilities: they
            // have no trigger and no shape. They stay where they are, read by their own
            // handlers, rather than being forced into a grammar they do not fit.
            default -> null;
        };

        if (ability != null && chance < 1.0D) ability.tuning(Tuning.CHANCE, chance);
        return ability;
    }

    private static Ability onHit(Shape shape, Action action, double power, int duration) {
        Ability ability = new Ability(Trigger.ON_HIT, shape);
        ability.actions().add(new ActionStep(action, power, duration, ""));
        return ability;
    }

    private static Ability held(Shape shape, Action action, double power, int duration) {
        Ability ability = new Ability(Trigger.WHILE_HELD, shape);
        ability.actions().add(new ActionStep(action, power, duration, ""));
        ability.tuning(Tuning.RADIUS, Math.max(1, power));
        return ability;
    }

    private static Ability mined(Shape shape, Action action, double power) {
        Ability ability = new Ability(Trigger.ON_MINE, shape);
        ability.actions().add(new ActionStep(action, power, 0, ""));
        return ability;
    }

    private static Ability brewed(Action action, String effectId, double power, int duration) {
        Ability ability = new Ability(Trigger.ON_HIT, Shape.TARGET);
        ability.actions().add(new ActionStep(action, Math.max(1, power), duration, effectId));
        return ability;
    }

    private static CompoundTag root(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return null;

        CompoundTag tag = data.copyTag();
        return tag.contains(ItemStamp.ROOT) ? tag.getCompound(ItemStamp.ROOT) : null;
    }
}
