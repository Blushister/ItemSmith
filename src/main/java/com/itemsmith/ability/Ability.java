package com.itemsmith.ability;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One complete ability: when it fires, where it lands, what it does, and how much.
 *
 * <p>Mutable on purpose. The editor edits an ability in place across dozens of keystrokes,
 * and threading an immutable record through every field would turn each one into a
 * list-replacement dance for no benefit -- nothing outside the editor holds a reference.</p>
 */
public final class Ability {

    private static final String KEY_TRIGGER = "trigger";
    private static final String KEY_SHAPE = "shape";
    private static final String KEY_ACTIONS = "actions";
    private static final String KEY_TUNINGS = "tunings";
    private static final String KEY_NAME = "name";

    private Trigger trigger;
    private Shape shape;
    private final List<ActionStep> actions = new ArrayList<>();
    private final Map<Tuning, Double> tunings = new EnumMap<>(Tuning.class);

    /** Optional label, so a staff member can tell two abilities apart at a glance. */
    private String name = "";

    public Ability(Trigger trigger, Shape shape) {
        this.trigger = trigger;
        this.shape = shape;
    }

    public static Ability blank() {
        return new Ability(Trigger.ON_HIT, Shape.TARGET);
    }

    // -- accessors -----------------------------------------------------------

    public Trigger trigger() {
        return trigger;
    }

    public void trigger(Trigger value) {
        this.trigger = value;
    }

    public Shape shape() {
        return shape;
    }

    public void shape(Shape value) {
        this.shape = value;
    }

    public List<ActionStep> actions() {
        return actions;
    }

    public String name() {
        return name;
    }

    public void name(String value) {
        this.name = value == null ? "" : value;
    }

    /** A tuning's value, falling back to its default when it was never set. */
    public double tuning(Tuning tuning) {
        return tuning.clamp(tunings.getOrDefault(tuning, tuning.defaultValue()));
    }

    public boolean hasTuning(Tuning tuning) {
        return tunings.containsKey(tuning);
    }

    public void tuning(Tuning tuning, double value) {
        tunings.put(tuning, tuning.clamp(value));
    }

    public void clearTuning(Tuning tuning) {
        tunings.remove(tuning);
    }

    public Map<Tuning, Double> tunings() {
        return tunings;
    }

    /** A short readable summary, used as the fallback label and in the tooltip. */
    public String summary() {
        if (!name.isEmpty()) return name;

        StringBuilder builder = new StringBuilder();
        for (ActionStep step : actions) {
            if (!builder.isEmpty()) builder.append(" + ");
            builder.append(net.minecraft.network.chat.Component
                    .translatable(step.action().translationKey()).getString());
        }
        return builder.isEmpty() ? "-" : builder.toString();
    }

    // -- serialisation -------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY_TRIGGER, trigger.id());
        tag.putString(KEY_SHAPE, shape.id());
        if (!name.isEmpty()) tag.putString(KEY_NAME, name);

        ListTag actionList = new ListTag();
        for (ActionStep step : actions) actionList.add(step.toTag());
        tag.put(KEY_ACTIONS, actionList);

        CompoundTag tuningTag = new CompoundTag();
        tunings.forEach((tuning, value) -> tuningTag.putDouble(tuning.id(), value));
        tag.put(KEY_TUNINGS, tuningTag);

        return tag;
    }

    /**
     * Rebuilds an ability from a tag.
     *
     * <p>Bounds are applied here, not only in the editor: a hand-written item must not be
     * able to smuggle a hundredfold multiplier past the interface.</p>
     */
    public static Ability fromTag(CompoundTag tag) {
        Trigger trigger = Trigger.byId(tag.getString(KEY_TRIGGER));
        Shape shape = Shape.byId(tag.getString(KEY_SHAPE));
        if (trigger == null || shape == null) return null;

        Ability ability = new Ability(trigger, shape);
        ability.name(tag.getString(KEY_NAME));

        ListTag actionList = tag.getList(KEY_ACTIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < actionList.size(); i++) {
            ActionStep step = ActionStep.fromTag(actionList.getCompound(i));
            if (step != null) ability.actions.add(step);
        }

        CompoundTag tuningTag = tag.getCompound(KEY_TUNINGS);
        for (String key : tuningTag.getAllKeys()) {
            Tuning tuning = Tuning.byId(key);
            if (tuning != null) ability.tuning(tuning, tuningTag.getDouble(key));
        }

        return ability;
    }
}
