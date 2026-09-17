package com.itemsmith.ability;

import java.util.Locale;

/**
 * Where an ability lands.
 *
 * <p>The shape turns a trigger into a set of entities and positions; the actions that follow
 * neither know nor care how that set was found. That separation is the whole reason "heal in
 * an area" costs nothing to build once "heal" and "area" each exist on their own.</p>
 */
public enum Shape {

    /** The holder. */
    HOLDER(false),

    /** Whatever the trigger produced -- the entity hit, the block mined. */
    TARGET(false),

    /** A thrown orb that carries the actions to whatever it strikes. */
    ORB(true),

    /** An instant line from the holder's eyes, stopping at the first entity or block. */
    BEAM(true),

    /** A sphere centred on the holder. */
    AURA(true),

    /** A sphere centred on the target. */
    BLAST(true),

    /**
     * The connected mass of the same block as the one mined.
     *
     * <p>A flood fill rather than a sphere, so a vein of ore is followed exactly and the
     * stone around it is left alone.</p>
     */
    VEIN(true),

    /**
     * Hops from the target to nearby entities, each hop needing line of sight.
     *
     * <p>The radius is the reach of a single hop, not the total span.</p>
     */
    CHAIN(true);

    private final boolean usesRadius;

    Shape(boolean usesRadius) {
        this.usesRadius = usesRadius;
    }

    /** Whether the shape has a radius or a travel distance worth configuring. */
    public boolean usesRadius() {
        return usesRadius;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.shape." + id();
    }

    public static Shape byId(String id) {
        for (Shape shape : values()) {
            if (shape.id().equals(id)) return shape;
        }
        return null;
    }
}
