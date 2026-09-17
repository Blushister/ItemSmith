package com.itemsmith.client.visual;

import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Where each visible player's held item really is.
 *
 * <p>Everything before this was arithmetic: shoulder height, arm length, the angle a sword
 * makes in the fist. All of it can be derived, none of it survives contact with an animation
 * -- the arm swings when walking, drops when sneaking, snaps forward on a swing -- and a
 * constant tuned against a screenshot is only ever right in the pose that screenshot caught.
 * So the numbers are taken from the game instead, out of the same matrix that draws the item
 * itself.</p>
 *
 * <p>Filled by {@link ItemAuraLayer} while the player is being rendered, read by
 * {@link AuraRenderer} on its own cadence. A player who is not on screen leaves no entry, and
 * gets no aura -- which is the correct answer as well as the cheap one.</p>
 *
 * @param origin world position of the item's centre
 * @param axis   unit vector along the item, hilt to tip
 * @param length how long the item is, in blocks
 * @param frame  the game tick this was captured on, so stale entries can be spotted
 */
@OnlyIn(Dist.CLIENT)
public record HeldItemTracker(Vec3 origin, Vec3 axis, double length, long frame) {

    /** Captures older than this are ignored: the player has stopped being drawn. */
    private static final int STALE_AFTER_TICKS = 3;

    private static final Map<UUID, HeldItemTracker> MAIN = new HashMap<>();
    private static final Map<UUID, HeldItemTracker> OFF = new HashMap<>();

    static void record(UUID player, boolean mainHand, HeldItemTracker capture) {
        (mainHand ? MAIN : OFF).put(player, capture);
    }

    /** The latest capture for a hand, or null when there is none worth trusting. */
    static HeldItemTracker of(UUID player, boolean mainHand, long now) {
        HeldItemTracker capture = (mainHand ? MAIN : OFF).get(player);
        if (capture == null) return null;

        return now - capture.frame() > STALE_AFTER_TICKS ? null : capture;
    }

    /**
     * Drops entries for players who have stopped being drawn.
     *
     * <p>Called on the same beat as the renderer rather than per frame: the map holds one
     * small record per visible player, so letting it run a few ticks long costs nothing, and
     * sweeping it every frame would cost more than it saves.</p>
     */
    static void forget(long now) {
        MAIN.values().removeIf(capture -> now - capture.frame() > STALE_AFTER_TICKS * 4);
        OFF.values().removeIf(capture -> now - capture.frame() > STALE_AFTER_TICKS * 4);
    }

    public static void clear() {
        MAIN.clear();
        OFF.clear();
    }
}
