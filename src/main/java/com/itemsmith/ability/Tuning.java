package com.itemsmith.ability;

import java.util.Locale;

/**
 * How much, how often, at what price.
 *
 * <p>Tunings apply to the whole ability rather than to one action. That is deliberate: an
 * ability is short enough that per-action tuning would double the size of the interface for
 * very little extra expressiveness.</p>
 *
 * <p>Every tuning carries its own bounds, and the bounds are enforced when the tag is read
 * rather than only when it is written. A hand-edited item cannot smuggle a hundredfold
 * multiplier past the editor.</p>
 */
public enum Tuning {

    /** Multiplies every {@code power} in the chain. */
    FORCE(1.0D, 0.1D, 5.0D),

    /** Multiplies every {@code duration} in the chain. */
    LINGER(1.0D, 0.1D, 10.0D),

    /** Radius in blocks, for the shapes that have one. */
    RADIUS(3.0D, 1.0D, 24.0D),

    /** Probability the ability fires at all, in 0..1. */
    CHANCE(1.0D, 0.0D, 1.0D),

    /** Seconds before the ability can fire again -- counted on the item, not the player. */
    COOLDOWN(0.0D, 0.0D, 3600.0D),

    /** Durability spent per use; the ability is skipped when the item cannot pay. */
    WEAR(0.0D, 0.0D, 100.0D),

    /** Experience levels spent per use. */
    TOLL(0.0D, 0.0D, 30.0D),

    /** Ticks of wind-up before the actions land. */
    WINDUP(0.0D, 0.0D, 200.0D),

    /**
     * Extra force earned per ten uses, recorded on the item.
     *
     * <p>Turns any ability into one that grows with its wielder -- the item keeps its own
     * history, so the progress survives being dropped, traded and picked back up.</p>
     */
    GROWTH(0.0D, 0.0D, 2.0D);

    private final double defaultValue;
    private final double min;
    private final double max;

    Tuning(double defaultValue, double min, double max) {
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
    }

    public double defaultValue() {
        return defaultValue;
    }

    public double min() {
        return min;
    }

    public double max() {
        return max;
    }

    public double clamp(double value) {
        return Math.max(min, Math.min(max, value));
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.tuning." + id();
    }

    public static Tuning byId(String id) {
        for (Tuning tuning : values()) {
            if (tuning.id().equals(id)) return tuning;
        }
        return null;
    }
}
