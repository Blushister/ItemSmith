package com.itemsmith.visual;

import net.minecraft.nbt.CompoundTag;

/**
 * The permanent look of an item.
 *
 * <p>Abilities answer "what happens when you swing this". An aura answers the question people
 * ask first, before they ever swing it: does this look like a legendary item? It costs the
 * server nothing -- the data rides along with the stack, and every particle is spawned by the
 * client that can see it.</p>
 *
 * <p>Mutable, because the editor edits it. {@link #toTag()} and {@link #fromTag} are the only
 * way it crosses into an item, and every number is clamped on the way back in: an aura read
 * from a hand-written tag can be ugly, but it cannot be expensive.</p>
 */
public final class Aura {

    /** Particles emitted per emission, before the client's own budget applies. */
    public static final int MIN_DENSITY = 1;
    public static final int MAX_DENSITY = 12;

    public static final double MIN_RADIUS = 0.2D;
    public static final double MAX_RADIUS = 3.0D;

    public static final double MIN_SPEED = 0.0D;
    public static final double MAX_SPEED = 2.0D;

    /** The colour value meaning "leave the particle its own colour". */
    public static final int NO_COLOR = -1;

    /**
     * One of ours, and deliberately.
     *
     * <p>An end rod cannot be tinted, so starting there left the colour controls dead on
     * arrival and the feature looking broken before it had been tried.</p>
     */
    public static final String DEFAULT_PARTICLE = "itemsmith:mote";

    private String particle = DEFAULT_PARTICLE;
    private AuraPattern pattern = AuraPattern.HALO;
    // Generous rather than timid. At three points on a radius of half a block every pattern
    // collapses into the same small sparkle, which makes the choice between them look like it
    // does nothing.
    private int density = 6;
    private int color = NO_COLOR;
    private double radius = 0.9D;
    private double speed = 1.0D;

    private boolean held = true;
    private boolean worn;
    private boolean dropped = true;

    /** Which sound layers are on. Empty by default: an item is silent until told otherwise. */
    private final java.util.EnumSet<AuraSound> sounds = java.util.EnumSet.noneOf(AuraSound.class);

    /** The three places an aura can show, each of which may have a look of its own. */
    public enum Place {
        HELD, WORN, DROPPED;

        private String key() {
            return "own_" + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Looks that replace this one in a given place. They never carry any of their own. */
    private final java.util.EnumMap<Place, Aura> own = new java.util.EnumMap<>(Place.class);

    public Aura() {}

    /** What to draw there: the place's own look, or else this one. */
    public Aura at(Place place) {
        return own.getOrDefault(place, this);
    }

    public boolean hasOwn(Place place) {
        return own.containsKey(place);
    }

    /** The place's own look, started as a copy of this one the first time it is asked for. */
    public Aura separate(Place place) {
        return own.computeIfAbsent(place, p -> read(toTag()));
    }

    /** Puts a place back on the shared look. */
    public void share(Place place) {
        own.remove(place);
    }

    public void shareAll() {
        own.clear();
    }

    // -- accessors -----------------------------------------------------------

    public String particle() {
        return particle;
    }

    public void particle(String value) {
        this.particle = value == null || value.isBlank() ? DEFAULT_PARTICLE : value.trim();
    }

    public AuraPattern pattern() {
        return pattern;
    }

    public void pattern(AuraPattern value) {
        this.pattern = value == null ? AuraPattern.HALO : value;
    }

    public int density() {
        return density;
    }

    public void density(int value) {
        this.density = Math.max(MIN_DENSITY, Math.min(MAX_DENSITY, value));
    }

    /** An RGB tint, or {@link #NO_COLOR} to leave the particle alone. */
    public int color() {
        return color;
    }

    public void color(int value) {
        this.color = value == NO_COLOR ? NO_COLOR : (value & 0xFFFFFF);
    }

    public double radius() {
        return radius;
    }

    public void radius(double value) {
        this.radius = clamp(value, MIN_RADIUS, MAX_RADIUS);
    }

    public double speed() {
        return speed;
    }

    public void speed(double value) {
        this.speed = clamp(value, MIN_SPEED, MAX_SPEED);
    }

    public boolean held() {
        return held;
    }

    public void held(boolean value) {
        this.held = value;
    }

    public boolean worn() {
        return worn;
    }

    public void worn(boolean value) {
        this.worn = value;
    }

    public boolean dropped() {
        return dropped;
    }

    public void dropped(boolean value) {
        this.dropped = value;
    }

    /** The layers currently on. Mutable; the tab toggles them in place. */
    public java.util.Set<AuraSound> sounds() {
        return sounds;
    }

    public boolean sounds(AuraSound sound) {
        return sounds.contains(sound);
    }

    public void sound(AuraSound sound, boolean on) {
        if (on) sounds.add(sound);
        else sounds.remove(sound);
    }

    /**
     * Whether this aura would ever draw anything.
     *
     * <p>An aura shown in no context at all is not an aura; treating it as absent keeps it out
     * of the item rather than leaving dead data behind.</p>
     */
    public boolean visible() {
        return held || worn || dropped;
    }

    // -- storage -------------------------------------------------------------

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("particle", particle);
        tag.putString("pattern", pattern.id());
        tag.putInt("density", density);
        tag.putInt("color", color);
        tag.putDouble("radius", radius);
        tag.putDouble("speed", speed);
        tag.putBoolean("held", held);
        tag.putBoolean("worn", worn);
        tag.putBoolean("dropped", dropped);

        if (!sounds.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (AuraSound sound : sounds) list.add(net.minecraft.nbt.StringTag.valueOf(sound.id()));
            tag.put("sounds", list);
        }
        own.forEach((place, look) -> tag.put(place.key(), look.toTag()));
        return tag;
    }

    /**
     * Reads an aura back, repairing whatever it finds.
     *
     * <p>Everything goes through the setters, so a tag written by hand -- or by an older
     * version -- lands inside the same bounds the editor enforces.</p>
     */
    public static Aura fromTag(CompoundTag tag) {
        Aura aura = read(tag);
        // One level only: a hand-written tag cannot nest looks without end.
        for (Place place : Place.values()) {
            if (tag.contains(place.key())) {
                aura.own.put(place, read(tag.getCompound(place.key())));
            }
        }
        return aura;
    }

    /** One look, without the per-place ones. */
    private static Aura read(CompoundTag tag) {
        Aura aura = new Aura();
        aura.particle(tag.getString("particle"));

        AuraPattern pattern = AuraPattern.byId(tag.getString("pattern"));
        if (pattern != null) aura.pattern(pattern);

        if (tag.contains("density")) aura.density(tag.getInt("density"));
        if (tag.contains("color")) aura.color(tag.getInt("color"));
        if (tag.contains("radius")) aura.radius(tag.getDouble("radius"));
        if (tag.contains("speed")) aura.speed(tag.getDouble("speed"));

        aura.held(!tag.contains("held") || tag.getBoolean("held"));
        aura.worn(tag.getBoolean("worn"));
        aura.dropped(!tag.contains("dropped") || tag.getBoolean("dropped"));

        // Unknown names are dropped rather than fatal: a sound removed in a later version
        // should cost an item that layer, not its whole aura.
        net.minecraft.nbt.ListTag list = tag.getList("sounds", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            AuraSound sound = AuraSound.byId(list.getString(i));
            if (sound != null) aura.sound(sound, true);
        }
        return aura;
    }

    public Aura copy() {
        return fromTag(toTag());
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
