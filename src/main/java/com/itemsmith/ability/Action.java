package com.itemsmith.ability;

import java.util.Locale;

/**
 * What an ability does once its shape has found something.
 *
 * <p>Every action reads at most {@code power}, {@code duration} and one optional
 * {@code argument}. Holding the whole catalogue to three parameters is what lets the editor
 * build a form for an action it knows nothing about -- and what lets a new action ship
 * without touching the interface at all.</p>
 */
public enum Action {

    // -- on whoever the shape found ------------------------------------------

    DAMAGE(Applies.ENTITY, true, false, false, 6.0D, 0),
    HEAL(Applies.ENTITY, true, false, false, 4.0D, 0),
    IGNITE(Applies.ENTITY, false, true, false, 0.0D, 5),
    FREEZE(Applies.ENTITY, false, true, false, 0.0D, 5),
    SMITE(Applies.ENTITY, false, false, false, 0.0D, 0),
    LAUNCH(Applies.ENTITY, true, false, false, 1.5D, 0),
    YANK(Applies.ENTITY, true, false, false, 1.0D, 0),
    ROOT(Applies.ENTITY, false, true, false, 0.0D, 4),
    MARK(Applies.ENTITY, false, true, false, 0.0D, 10),
    CLEANSE(Applies.ENTITY, false, false, false, 0.0D, 0),
    NOURISH(Applies.ENTITY, true, false, false, 4.0D, 0),
    DOUSE(Applies.ENTITY, false, false, false, 0.0D, 0),
    TRADE_PLACES(Applies.ENTITY, false, false, false, 0.0D, 0),

    /** Any status effect, named by the {@code argument}. */
    BREW(Applies.ENTITY, true, true, true, 1.0D, 10),

    // -- beyond what a command can say ---------------------------------------

    /** Damage that is given straight back to the holder as health. */
    SIPHON(Applies.ENTITY, true, false, false, 4.0D, 0),

    /** Damage as a share of what the target can take, ignoring armour entirely. */
    RUIN(Applies.ENTITY, true, false, false, 15.0D, 0),

    /** Finishes a target already below a share of its health, and does nothing above it. */
    EXECUTE(Applies.ENTITY, true, false, false, 20.0D, 0),

    /** Holds the target still: no movement, no falling, no thinking. */
    STASIS(Applies.ENTITY, false, true, false, 0.0D, 5),

    /** Changes how big the target is, then lets it back. */
    RESIZE(Applies.ENTITY, true, true, false, 0.5D, 10),

    /** Strips armour for a while, without touching the armour itself. */
    SUNDER(Applies.ENTITY, true, true, false, 8.0D, 8),

    /** Extra health that soaks the next hits and then is gone. */
    WARD(Applies.ENTITY, true, true, false, 6.0D, 20),

    /** The target cannot get far from where it stood when this landed. */
    TETHER(Applies.ENTITY, true, true, false, 4.0D, 8),

    /** Takes what the target is holding and hands it to the holder. */
    PLUNDER(Applies.ENTITY, false, false, false, 0.0D, 0),

    // -- on the world --------------------------------------------------------

    BURST(Applies.POSITION, true, false, false, 2.0D, 0),
    RECALL(Applies.POSITION, false, false, false, 0.0D, 0),
    SHATTER(Applies.POSITION, true, false, false, 1.0D, 0),
    BLOOM(Applies.POSITION, true, false, false, 2.0D, 0),

    /** Spawns mobs by id: {@code power} of whatever {@code argument} names. */
    SUMMON(Applies.POSITION, true, false, true, 1.0D, 0),

    /** Places a block by id, if the spot is free. */
    BUILD(Applies.POSITION, false, false, true, 0.0D, 0),

    /** Drops a torch's worth of light where the shape landed. */
    LIGHT(Applies.POSITION, false, false, false, 0.0D, 0),

    /** Teleports the holder somewhere random within the radius. */
    BLINK(Applies.POSITION, true, false, false, 8.0D, 0),

    /** A burst of particles, named by {@code argument}. */
    SPARK(Applies.POSITION, true, false, true, 20.0D, 0),

    /** Plays a sound, named by {@code argument}. */
    CHIME(Applies.POSITION, false, false, true, 0.0D, 0),

    /** A firework, for the moments an event needs punctuation. */
    FIREWORK(Applies.POSITION, false, false, false, 0.0D, 0),

    /** Drags everything inward, holds it, then throws it up. */
    VORTEX(Applies.POSITION, true, false, false, 1.5D, 0),

    // -- figures drawn over several ticks ------------------------------------

    /** A ring that races outward along the ground. */
    SHOCKWAVE(Applies.POSITION, true, true, true, 3.0D, 6),

    /** The same ring, closing inward instead. */
    IMPLODE(Applies.POSITION, true, true, true, 3.0D, 6),

    /** A column climbing out of the point. */
    PILLAR(Applies.POSITION, true, true, true, 1.0D, 8),

    /** A shell drawn from the ground up. */
    DOME(Applies.POSITION, true, true, true, 3.0D, 8),

    /** A glyph circle written into the ground, turning as it goes. */
    RUNE(Applies.POSITION, true, true, true, 2.5D, 10),

    /** A line drawn from the holder to wherever the shape landed. */
    TRACE(Applies.POSITION, false, true, true, 0.0D, 5),

    /** Tears the ground up and flings it skyward. */
    UPHEAVAL(Applies.POSITION, true, false, false, 1.0D, 0),

    /** Sets the weather: clear, rain or thunder. */
    WEATHER(Applies.POSITION, false, false, true, 0.0D, 0),

    /** Sets the time of day: day, noon, night or midnight. */
    DAYBREAK(Applies.POSITION, false, false, true, 0.0D, 0),

    /**
     * Survives a killing blow, leaving {@code power} health.
     *
     * <p>Only meaningful under the hurt trigger; harmless anywhere else.</p>
     */
    CHEAT_DEATH(Applies.ENTITY, true, false, false, 6.0D, 0),

    /** Knocks whatever the target is holding out of its hands. */
    DISARM(Applies.ENTITY, false, false, false, 0.0D, 0),

    /** Teleports the target to the holder. */
    HAUL(Applies.ENTITY, false, false, false, 0.0D, 0),

    // -- on whoever is holding the item --------------------------------------

    /** Hands the holder an item: {@code power} of whatever {@code argument} names. */
    BESTOW(Applies.HOLDER, true, false, true, 1.0D, 0),

    /** Grants experience points to the holder. */
    ENDOW(Applies.HOLDER, true, false, false, 30.0D, 0),

    /** Announces {@code argument} to everyone on the server. */
    PROCLAIM(Applies.HOLDER, false, false, true, 0.0D, 0),

    // -- on the item itself --------------------------------------------------

    MEND(Applies.ITEM, true, false, false, 20.0D, 0),

    /** The item spends itself: one stack shrinks by {@code power} on use. */
    CONSUME(Applies.ITEM, true, false, false, 1.0D, 0),

    // -- timing --------------------------------------------------------------

    /**
     * Holds everything below it for a while.
     *
     * <p>Handled by the interpreter rather than applied to anything, which is why it declares
     * {@code HOLDER}: that field says where an action lands, and this one lands nowhere.</p>
     */
    DELAY(Applies.HOLDER, false, true, false, 0.0D, 1),

    /** Plays the whole ability again, {@code power} more times. */
    ECHO(Applies.HOLDER, true, true, false, 1.0D, 1);

    /**
     * What the action needs, which decides how the shape's result is consumed.
     *
     * <p>{@code HOLDER} exists for the actions that always concern whoever is holding the
     * item, whatever the shape found: handing out a reward is about the person swinging, not
     * about the mob they hit.</p>
     */
    public enum Applies { ENTITY, POSITION, ITEM, HOLDER }

    private final Applies applies;
    private final boolean usesPower;
    private final boolean usesDuration;
    private final boolean usesArgument;
    private final double defaultPower;
    private final int defaultDuration;

    Action(Applies applies, boolean usesPower, boolean usesDuration, boolean usesArgument,
           double defaultPower, int defaultDuration) {
        this.applies = applies;
        this.usesPower = usesPower;
        this.usesDuration = usesDuration;
        this.usesArgument = usesArgument;
        this.defaultPower = defaultPower;
        this.defaultDuration = defaultDuration;
    }

    public Applies applies() {
        return applies;
    }

    public boolean usesPower() {
        return usesPower;
    }

    public boolean usesDuration() {
        return usesDuration;
    }

    public boolean usesArgument() {
        return usesArgument;
    }

    public double defaultPower() {
        return defaultPower;
    }

    public int defaultDuration() {
        return defaultDuration;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.action." + id();
    }

    public String descriptionKey() {
        return "itemsmith.action." + id() + ".desc";
    }

    public String powerKey() {
        return "itemsmith.action." + id() + ".power";
    }

    public String durationKey() {
        return "itemsmith.action." + id() + ".duration";
    }

    public static Action byId(String id) {
        for (Action action : values()) {
            if (action.id().equals(id)) return action;
        }
        return null;
    }
}
