package com.itemsmith.visual;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Which way is right.
 *
 * <p>The renderer needs a player's right-hand direction from their yaw, and the obvious guess
 * is the wrong one -- it gives the left. That put every held effect on the empty hand, which
 * is invisible in code and immediately visible in game. The arithmetic is duplicated here
 * rather than exercised through the renderer because the renderer is client-only and needs a
 * live player; what is worth pinning is the convention itself.</p>
 */
class HandSideTest {

    /** Minecraft's yaw convention: 0 faces south (+Z), 90 faces west (-X). */
    private static double[] forward(double yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new double[]{-Math.sin(yaw), Math.cos(yaw)};
    }

    private static double[] right(double yawDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        return new double[]{-Math.cos(yaw), -Math.sin(yaw)};
    }

    @Test
    @DisplayName("facing south, the right hand points west")
    void facingSouth() {
        assertEquals(0.0D, forward(0)[0], 1e-9);
        assertEquals(1.0D, forward(0)[1], 1e-9);

        // Stand facing south and put your right arm out: it points west, which is negative X.
        assertEquals(-1.0D, right(0)[0], 1e-9);
        assertEquals(0.0D, right(0)[1], 1e-9);
    }

    @Test
    @DisplayName("facing west, the right hand points north")
    void facingWest() {
        assertEquals(-1.0D, forward(90)[0], 1e-9);
        assertEquals(0.0D, forward(90)[1], 1e-9);

        assertEquals(0.0D, right(90)[0], 1e-9);
        assertEquals(-1.0D, right(90)[1], 1e-9);
    }

    @Test
    @DisplayName("right is always square to forward, never parallel to it")
    void rightIsPerpendicular() {
        for (int yaw = 0; yaw < 360; yaw += 15) {
            double[] f = forward(yaw);
            double[] r = right(yaw);

            assertEquals(0.0D, f[0] * r[0] + f[1] * r[1], 1e-9,
                    "forward and right must stay perpendicular at yaw " + yaw);
        }
    }

    @Test
    @DisplayName("the sign is the whole point: right is not forward turned the wrong way")
    void rightIsNotTheMirror() {
        // The guess that broke it was (cos, sin), which is exactly this vector negated -- the
        // left hand. Nothing else in the arithmetic distinguishes the two.
        double[] r = right(0);

        assertEquals(-Math.cos(0.0D), r[0], 1e-9);
        assertEquals(-Math.sin(0.0D), r[1], 1e-9);
    }
}
