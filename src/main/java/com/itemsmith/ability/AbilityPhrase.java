package com.itemsmith.ability;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns an ability into a line a human can read.
 *
 * <p>"Damage + Freeze" says almost nothing: it omits when it happens, what it lands on and
 * how often. This builds the whole sentence -- trigger, shape, actions with their numbers,
 * then the tunings worth mentioning -- so a staff member can check an ability without
 * clicking into it.</p>
 *
 * <p>Deliberately not prose. Agreeing gender and number across two languages would take far
 * more machinery than it is worth; a structured line separated by arrows reads just as well
 * and cannot be grammatically wrong.</p>
 */
public final class AbilityPhrase {

    private AbilityPhrase() {}

    private static final String ARROW = " → ";

    /** Full description: when, where, what. */
    public static String describe(Ability ability) {
        return translate(ability.trigger().translationKey())
                + ARROW + translate(ability.shape().translationKey())
                + ARROW + actions(ability);
    }

    /** Just the action chain with its numbers, for tight spaces. */
    public static String actions(Ability ability) {
        if (ability.actions().isEmpty()) return translate("itemsmith.phrase.nothing");

        StringBuilder builder = new StringBuilder();
        for (ActionStep step : ability.actions()) {
            if (!builder.isEmpty()) builder.append(", ");
            builder.append(describeStep(step));
        }
        return builder.toString();
    }

    /** One action and the numbers it actually uses. */
    public static String describeStep(ActionStep step) {
        Action action = step.action();
        StringBuilder builder = new StringBuilder(translate(action.translationKey()));

        if (action.usesPower()) builder.append(' ').append(trim(step.power()));
        if (action.usesDuration()) builder.append(' ').append(step.duration()).append('s');
        if (action.usesArgument() && !step.argument().isEmpty()) {
            builder.append(" (").append(shortId(step.argument())).append(')');
        }
        return builder.toString();
    }

    /**
     * The tunings worth showing, as short badges.
     *
     * <p>Only the ones that were actually set: printing "force x1" on every ability would
     * bury the one that says "25%".</p>
     */
    public static List<String> badges(Ability ability) {
        List<String> badges = new ArrayList<>();

        if (ability.hasTuning(Tuning.CHANCE) && ability.tuning(Tuning.CHANCE) < 1.0D) {
            badges.add(Math.round(ability.tuning(Tuning.CHANCE) * 100) + "%");
        }
        if (ability.hasTuning(Tuning.COOLDOWN) && ability.tuning(Tuning.COOLDOWN) > 0) {
            badges.add(trim(ability.tuning(Tuning.COOLDOWN)) + "s");
        }
        if (ability.hasTuning(Tuning.RADIUS) && ability.shape().usesRadius()) {
            badges.add("r" + trim(ability.tuning(Tuning.RADIUS)));
        }
        if (ability.hasTuning(Tuning.FORCE) && ability.tuning(Tuning.FORCE) != 1.0D) {
            badges.add("x" + trim(ability.tuning(Tuning.FORCE)));
        }
        if (ability.hasTuning(Tuning.WEAR) && ability.tuning(Tuning.WEAR) > 0) {
            badges.add("-" + trim(ability.tuning(Tuning.WEAR)) + translate("itemsmith.phrase.wear"));
        }
        if (ability.hasTuning(Tuning.TOLL) && ability.tuning(Tuning.TOLL) > 0) {
            badges.add(trim(ability.tuning(Tuning.TOLL)) + translate("itemsmith.phrase.toll"));
        }
        if (ability.hasTuning(Tuning.GROWTH) && ability.tuning(Tuning.GROWTH) > 0) {
            badges.add(translate("itemsmith.phrase.growth"));
        }
        return badges;
    }

    /** Drops the namespace from an id, so "minecraft:speed" reads as "speed". */
    private static String shortId(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    private static String trim(double value) {
        return value == Math.floor(value) && !Double.isInfinite(value)
                ? String.valueOf((long) value)
                : String.valueOf(value);
    }

    private static String translate(String key) {
        return Component.translatable(key).getString();
    }
}
