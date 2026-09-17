package com.itemsmith.ability;

import java.util.Locale;

/**
 * When an ability fires.
 *
 * <p>The first choice of every ability. Splitting <em>when</em> from <em>what</em> is what
 * turns a fixed list of effects into a vocabulary: the same explosion becomes a weapon
 * strike, a right-click charge or a death rattle without a line of new code.</p>
 */
public enum Trigger {

    /** The holder lands a hit on something. */
    ON_HIT,

    /** The holder right-clicks, standing. */
    USE,

    /** The holder right-clicks while sneaking -- a second binding on the same item. */
    SNEAK_USE,

    /** The holder breaks a block. */
    ON_MINE,

    /** Something damages the holder. */
    ON_HURT,

    /** The holder kills something. */
    ON_KILL,

    /** Fires on its own while the item is held, paced by the ability's cooldown. */
    WHILE_HELD;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String translationKey() {
        return "itemsmith.trigger." + id();
    }

    public static Trigger byId(String id) {
        for (Trigger trigger : values()) {
            if (trigger.id().equals(id)) return trigger;
        }
        return null;
    }
}
