package com.itemsmith.ability;

import net.minecraft.nbt.CompoundTag;

/**
 * One action in an ability's chain, with the numbers it was configured with.
 *
 * @param action   what to do
 * @param power    magnitude; meaning depends on the action
 * @param duration length in seconds; meaning depends on the action
 * @param argument free-form id for the actions that need one, empty otherwise
 */
public record ActionStep(Action action, double power, int duration, String argument) {

    private static final String KEY_ID = "id";
    private static final String KEY_POWER = "power";
    private static final String KEY_DURATION = "duration";
    private static final String KEY_ARGUMENT = "arg";

    public static ActionStep defaultFor(Action action) {
        return new ActionStep(action, action.defaultPower(), action.defaultDuration(), "");
    }

    public ActionStep withPower(double value) {
        return new ActionStep(action, value, duration, argument);
    }

    public ActionStep withDuration(int value) {
        return new ActionStep(action, power, Math.max(0, value), argument);
    }

    public ActionStep withArgument(String value) {
        return new ActionStep(action, power, duration, value == null ? "" : value);
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY_ID, action.id());
        tag.putDouble(KEY_POWER, power);
        tag.putInt(KEY_DURATION, duration);
        if (!argument.isEmpty()) tag.putString(KEY_ARGUMENT, argument);
        return tag;
    }

    /** Returns null for an unknown id, so an action dropped in a later version is skipped. */
    public static ActionStep fromTag(CompoundTag tag) {
        Action action = Action.byId(tag.getString(KEY_ID));
        if (action == null) return null;

        double power = tag.contains(KEY_POWER) ? tag.getDouble(KEY_POWER) : action.defaultPower();
        int duration = tag.contains(KEY_DURATION)
                ? tag.getInt(KEY_DURATION) : action.defaultDuration();

        return new ActionStep(action, power, Math.max(0, duration), tag.getString(KEY_ARGUMENT));
    }
}
