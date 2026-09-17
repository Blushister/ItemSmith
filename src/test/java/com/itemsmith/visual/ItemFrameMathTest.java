package com.itemsmith.visual;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The frame a figure is drawn in when it wraps a held item.
 *
 * <p>Patterns are written against the world axes, so drawing one around an item means turning
 * it: the pattern's vertical becomes the item's own direction. The arithmetic is duplicated
 * here because the renderer is client-only and needs a live player; what is worth pinning is
 * that the frame stays a frame -- three axes at right angles, none of them collapsing -- for
 * every direction an item can point, including the ones that break a naive cross product.</p>
 */
class ItemFrameMathTest {

    private record Vec(double x, double y, double z) {

        Vec cross(Vec o) {
            return new Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x);
        }

        double dot(Vec o) {
            return x * o.x + y * o.y + z * o.z;
        }

        double length() {
            return Math.sqrt(dot(this));
        }

        Vec normalize() {
            double l = length();
            return new Vec(x / l, y / l, z / l);
        }
    }

    /** The renderer's frame construction, verbatim. */
    private static Vec[] frame(Vec axis) {
        Vec seed = Math.abs(axis.y()) > 0.95D ? new Vec(1, 0, 0) : new Vec(0, 1, 0);

        Vec up = axis;
        Vec right = seed.cross(axis).normalize();
        Vec out = axis.cross(right).normalize();
        return new Vec[]{right, up, out};
    }

    private static Vec itemAxis(double bodyYawDegrees, boolean brandished) {
        double yaw = Math.toRadians(bodyYawDegrees);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);

        double lean = brandished ? 0.22D : 0.10D;
        return new Vec(fx * lean, -0.97D, fz * lean).normalize();
    }

    @Test
    @DisplayName("an idle weapon lies along the arm, barely off vertical")
    void weaponHangsAlongTheArm() {
        Vec axis = itemAxis(0, true);

        // handheld rotates the blade about ten degrees off the arm, not forty-five. Reading
        // that angle off a screenshot is what put the figure on the chest twice.
        double fromVertical = Math.toDegrees(Math.acos(-axis.y()));

        assertTrue(fromVertical < 20.0D, "a hanging sword is near vertical, was " + fromVertical);
        assertTrue(axis.z() > 0.0D, "facing south, it should lean south");
        assertEquals(1.0D, axis.length(), 1e-9);
    }

    @Test
    @DisplayName("a flat item leans even less: it has no blade to point")
    void flatItemBarelyLeans() {
        double weapon = Math.toDegrees(Math.acos(-itemAxis(0, true).y()));
        double flat = Math.toDegrees(Math.acos(-itemAxis(0, false).y()));

        assertTrue(flat < weapon, "generated has no rotation at all; handheld has some");
    }

    @Test
    @DisplayName("the three axes stay perpendicular whichever way the item points")
    void frameStaysOrthogonal() {
        for (int yaw = 0; yaw < 360; yaw += 15) {
            Vec[] f = frame(itemAxis(yaw, yaw % 30 == 0));

            assertEquals(0.0D, f[0].dot(f[1]), 1e-9, "right vs up at yaw " + yaw);
            assertEquals(0.0D, f[1].dot(f[2]), 1e-9, "up vs out at yaw " + yaw);
            assertEquals(0.0D, f[0].dot(f[2]), 1e-9, "right vs out at yaw " + yaw);

            assertEquals(1.0D, f[0].length(), 1e-9);
            assertEquals(1.0D, f[2].length(), 1e-9);
        }
    }

    @Test
    @DisplayName("a straight-down item does not collapse the frame")
    void verticalAxisIsHandled() {
        // The seed vector is swapped for near-vertical axes precisely because crossing two
        // parallel vectors gives zero, and normalising that gives NaN -- which would not throw,
        // it would silently scatter every particle to nowhere.
        Vec[] f = frame(new Vec(0, -1, 0));

        assertEquals(1.0D, f[0].length(), 1e-9);
        assertEquals(1.0D, f[2].length(), 1e-9);
        assertEquals(0.0D, f[0].dot(f[2]), 1e-9);
    }

    @Test
    @DisplayName("a figure drawn in the frame lies along the item, not across it")
    void verticalOffsetsFollowTheItem() {
        Vec axis = itemAxis(0, true);
        Vec[] f = frame(axis);

        // A point one unit up the pattern's own axis must land one unit along the item.
        double stretch = 1.7D;
        Vec placed = new Vec(
                f[1].x() * stretch, f[1].y() * stretch, f[1].z() * stretch);

        assertTrue(placed.y() < 0, "up the pattern is down the hanging blade");
        assertEquals(stretch, placed.length(), 1e-9);
    }
}
