package com.itemsmith.visual;

import java.util.Locale;

/**
 * How an aura arranges itself in space.
 *
 * <p>Each pattern is a rule for turning one number -- the age of the world in ticks -- into
 * points around an anchor. Keeping it to that means a pattern costs no per-item state, which
 * is what lets every visible item on screen carry one.</p>
 *
 * <p>Most patterns hang off the item. {@link #WINGS} and {@link #FOOTFALL} are about the
 * person instead: they only mean anything when someone is holding or wearing the item, and
 * they sit on the holder rather than on the item's own position.</p>
 */
public enum AuraPattern {

    /** A ring turning flat around the anchor. The plain "this is enchanted" look. */
    HALO(false),

    /** A handful of motes on a tilted orbit, like something in the item's gravity. */
    ORBIT(false),

    /** Sparks drifting upward and fading. Cheap, reads well on a dropped item. */
    MOTES(false),

    /** A helix climbing through the anchor. */
    SPIRAL(false),

    /** A ring that expands and vanishes on a beat, rather than a constant emission. */
    PULSE(false),

    /** Points left behind as the anchor moves, and nothing at all when it is still. */
    TRAIL(false),

    /** A slow shell around the anchor. */
    VEIL(false),

    /** Two arcs sweeping back from the holder's shoulders. */
    WINGS(true),

    /** A ring at the holder's feet, stepped on as they walk. */
    FOOTFALL(true),

    // -- figures rather than clouds ------------------------------------------

    /**
     * A ring that turns in steps rather than sliding.
     *
     * <p>The stutter is the whole effect. Continuous rotation reads as a machine; snapping
     * between fixed positions reads as something being written.</p>
     */
    RUNES(false),

    /** A handful of points holding still in the air, drifting only slightly. */
    CONSTELLATION(false),

    /** A band circling the anchor, rising and falling as it goes. */
    RIBBON(false),

    /** A cone that widens as it climbs, turning fast. */
    TORNADO(false),

    /** One bright point orbiting fast, with what it left behind still fading. */
    COMET(false),

    /** Points along the edges of a slowly turning cube. */
    LATTICE(false),

    /** Two quick rings and a rest, over and over. */
    HEARTBEAT(false),

    /** A star drawn flat on the ground, turning slowly under the anchor. */
    SIGIL(false);

    private final boolean holderAnchored;

    AuraPattern(boolean holderAnchored) {
        this.holderAnchored = holderAnchored;
    }

    /** Whether the pattern draws around the person rather than around the item. */
    public boolean holderAnchored() {
        return holderAnchored;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.aura.pattern." + id();
    }

    public String descriptionKey() {
        return "itemsmith.aura.pattern." + id() + ".desc";
    }

    public static AuraPattern byId(String id) {
        for (AuraPattern pattern : values()) {
            if (pattern.id().equals(id)) return pattern;
        }
        return null;
    }
}
