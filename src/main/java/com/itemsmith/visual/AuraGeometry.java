package com.itemsmith.visual;

import net.minecraft.util.RandomSource;

/**
 * Where a pattern puts its points, and nothing else.
 *
 * <p>Pulled out of the renderer so the editor's preview can draw the same figure. A preview
 * computed from its own copy of these formulas would drift from the real thing the first time
 * either was touched -- and a preview that lies is worse than none, because it is trusted.</p>
 *
 * <p>Points come out as offsets from the origin, in blocks, with a motion. What the origin is
 * -- a fist, a dropped item, the centre of a preview box -- is the caller's problem.</p>
 */
public final class AuraGeometry {

    private AuraGeometry() {}

    /**
     * Where the figure is being drawn, which decides how big it is.
     *
     * <p>A radius is written against the size of the thing it surrounds, and a sword is about
     * a third of a player. The same number therefore has to mean different distances in each
     * context, or a weapon effect becomes a halo around its owner.</p>
     *
     * <p>Held figures are also stretched along the item and, for the patterns that draw in a
     * flat plane, dealt out along its length -- a ring turned onto a blade is a collar at one
     * spot, and a sleeve is what was wanted.</p>
     */
    public enum Context {

        HELD(0.20D, 2.4D, 0.55D),
        WORN(1.0D, 1.0D, 0.0D),
        DROPPED(0.5D, 1.0D, 0.0D);

        private final double radius;
        private final double stretch;
        private final double spread;

        Context(double radius, double stretch, double spread) {
            this.radius = radius;
            this.stretch = stretch;
            this.spread = spread;
        }

        public double radiusScale() {
            return radius;
        }
    }

    /** How many stations a flat pattern is dealt out over, when it is spread at all. */
    private static final int SPREAD_STATIONS = 6;

    /** Patterns with no extent of their own along the axis they are turned onto. */
    private static boolean flat(AuraPattern pattern) {
        return switch (pattern) {
            case HALO, RUNES, SIGIL, PULSE, HEARTBEAT, FOOTFALL -> true;
            default -> false;
        };
    }

    /** Receives one point of a figure. */
    @FunctionalInterface
    public interface Sink {
        void point(double x, double y, double z, double mx, double my, double mz);
    }

    /**
     * Emits a figure already sized and shaped for where it is going.
     *
     * <p>Points come out in a local frame whose {@code +y} is the axis of whatever is being
     * wrapped. Turning that frame to face the world is the caller's job; drawing it flat in a
     * box, with {@code +y} up, is equally valid, which is the point of doing it here.</p>
     *
     * @param length how long the wrapped thing is, for the patterns dealt out along it
     */
    public static void emit(Aura aura, Context context, long tick, boolean moving,
                            double length, RandomSource random, Sink sink) {

        Aura sized = aura;
        if (context.radiusScale() != 1.0D) {
            sized = aura.copy();
            sized.radius(Math.max(0.05D, aura.radius() * context.radiusScale()));
        }

        boolean deal = context.spread > 0 && flat(aura.pattern());
        double along = length > 0 ? length : context.spread;
        int[] station = {0};

        emit(sized, tick, moving, random, (x, y, z, mx, my, mz) -> {
            double lifted = y * context.stretch;

            if (deal) {
                int slot = station[0]++ % SPREAD_STATIONS;
                lifted += (slot / (double) (SPREAD_STATIONS - 1) - 0.5D) * along;
            }
            sink.point(x, lifted, z, mx, my, mz);
        });
    }

    /**
     * The raw figure, in world units, before any context is applied.
     *
     * @param moving whether the anchor is in motion; the patterns that only draw while moving
     *               need to be told, since an offset carries no velocity of its own
     */
    public static void emit(Aura aura, long tick, boolean moving, RandomSource random, Sink sink) {
        switch (aura.pattern()) {
            case HALO -> halo(aura, tick, sink);
            case ORBIT -> orbit(aura, tick, sink);
            case MOTES -> motes(aura, random, sink);
            case SPIRAL -> spiral(aura, tick, sink);
            case PULSE -> pulse(aura, tick, sink);
            case TRAIL -> { if (moving) trail(aura, random, sink); }
            case VEIL -> veil(aura, random, sink);
            case WINGS -> wings(aura, sink);
            case FOOTFALL -> { if (moving) footfall(aura, sink); }
            case RUNES -> runes(aura, tick, sink);
            case CONSTELLATION -> constellation(aura, tick, sink);
            case RIBBON -> ribbon(aura, tick, sink);
            case TORNADO -> tornado(aura, tick, sink);
            case COMET -> comet(aura, tick, sink);
            case LATTICE -> lattice(aura, tick, sink);
            case HEARTBEAT -> heartbeat(aura, tick, sink);
            case SIGIL -> sigil(aura, tick, sink);
        }
    }

    // -- the figures ---------------------------------------------------------

    private static void halo(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.1D * aura.speed();
        for (int i = 0; i < aura.density(); i++) {
            double angle = turn + i * (Math.PI * 2 / aura.density());
            sink.point(Math.cos(angle) * aura.radius(), 0, Math.sin(angle) * aura.radius(),
                    0, 0, 0);
        }
    }

    private static void orbit(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.12D * aura.speed();
        for (int i = 0; i < aura.density(); i++) {
            double angle = turn + i * (Math.PI * 2 / aura.density());
            sink.point(Math.cos(angle) * aura.radius(),
                    Math.sin(angle) * aura.radius() * 0.5D,
                    Math.sin(angle) * aura.radius() * 0.7D, 0, 0, 0);
        }
    }

    private static void motes(Aura aura, RandomSource random, Sink sink) {
        for (int i = 0; i < aura.density(); i++) {
            sink.point((random.nextDouble() - 0.5D) * aura.radius() * 2,
                    (random.nextDouble() - 0.5D) * aura.radius(),
                    (random.nextDouble() - 0.5D) * aura.radius() * 2,
                    0, 0.02D * aura.speed(), 0);
        }
    }

    private static void spiral(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.15D * aura.speed();
        for (int i = 0; i < aura.density(); i++) {
            double angle = turn + i * 0.6D;
            double climb = ((turn * 0.2D + i * 0.25D) % 1.0D) * 1.4D - 0.3D;
            sink.point(Math.cos(angle) * aura.radius(), climb,
                    Math.sin(angle) * aura.radius(), 0, 0, 0);
        }
    }

    /** A beat rather than a stream: nothing at all for most ticks, then a ring. */
    private static void pulse(Aura aura, long tick, Sink sink) {
        int period = Math.max(6, (int) (24 / Math.max(0.25D, aura.speed())));
        int phase = (int) (tick % period);
        if (phase >= period / 2) return;

        double grown = aura.radius() * (0.3D + phase / (period / 2.0D));
        int points = aura.density() * 3;

        for (int i = 0; i < points; i++) {
            double angle = i * (Math.PI * 2 / points);
            sink.point(Math.cos(angle) * grown, 0, Math.sin(angle) * grown, 0, 0, 0);
        }
    }

    private static void trail(Aura aura, RandomSource random, Sink sink) {
        for (int i = 0; i < aura.density(); i++) {
            sink.point((random.nextDouble() - 0.5D) * aura.radius(),
                    (random.nextDouble() - 0.5D) * aura.radius() * 0.5D,
                    (random.nextDouble() - 0.5D) * aura.radius(), 0, 0, 0);
        }
    }

    private static void veil(Aura aura, RandomSource random, Sink sink) {
        for (int i = 0; i < aura.density(); i++) {
            double theta = random.nextDouble() * Math.PI * 2;
            double z = random.nextDouble() * 2 - 1;
            double ring = Math.sqrt(1 - z * z);

            sink.point(Math.cos(theta) * ring * aura.radius(), z * aura.radius(),
                    Math.sin(theta) * ring * aura.radius(), 0, 0, 0);
        }
    }

    /**
     * Two arcs sweeping back.
     *
     * <p>Emitted in the anchor's own frame, facing forward along {@code -z}: the caller turns
     * them to face wherever the wearer is looking. A pattern that computed a player's yaw for
     * itself could not be previewed in a box.</p>
     */
    private static void wings(Aura aura, Sink sink) {
        int perWing = Math.max(2, aura.density());

        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < perWing; i++) {
                double t = i / (double) perWing;
                sink.point((0.15D + t * aura.radius()) * side, t * 0.7D, -0.25D, 0, 0, 0);
            }
        }
    }

    private static void footfall(Aura aura, Sink sink) {
        int points = aura.density() * 2;
        for (int i = 0; i < points; i++) {
            double angle = i * (Math.PI * 2 / points);
            sink.point(Math.cos(angle) * aura.radius(), 0.05D, Math.sin(angle) * aura.radius(),
                    0, 0.01D * aura.speed(), 0);
        }
    }

    /** A ring that jumps between fixed positions instead of sliding between them. */
    private static void runes(Aura aura, long tick, Sink sink) {
        int stops = 8;
        double turn = ((int) (tick * aura.speed() / 6) % stops) * (Math.PI * 2 / stops);

        for (int i = 0; i < aura.density(); i++) {
            double angle = turn + i * (Math.PI * 2 / aura.density());
            sink.point(Math.cos(angle) * aura.radius(), 0.1D,
                    Math.sin(angle) * aura.radius(), 0, 0, 0);
        }
    }

    /**
     * Points that stay where they are.
     *
     * <p>Positions come from the index rather than from the random source, so the same point
     * is redrawn in the same place every frame. That is what separates a constellation from a
     * cloud: a cloud is what randomness gives you for free.</p>
     */
    private static void constellation(Aura aura, long tick, Sink sink) {
        double drift = Math.sin(tick * 0.02D * aura.speed()) * 0.1D;

        for (int i = 0; i < aura.density(); i++) {
            double a = i * 2.399963D;
            double r = aura.radius() * (0.4D + (i % 3) * 0.3D);

            sink.point(Math.cos(a) * r,
                    drift + ((i % 4) - 1.5D) * aura.radius() * 0.4D,
                    Math.sin(a) * r, 0, 0, 0);
        }
    }

    private static void ribbon(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.09D * aura.speed();

        for (int i = 0; i < aura.density(); i++) {
            double angle = turn + i * (Math.PI * 2 / aura.density());
            sink.point(Math.cos(angle) * aura.radius(),
                    Math.sin(angle * 3) * aura.radius() * 0.45D,
                    Math.sin(angle) * aura.radius(), 0, 0, 0);
        }
    }

    private static void tornado(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.3D * aura.speed();

        for (int i = 0; i < aura.density(); i++) {
            double height = i / (double) aura.density();
            double angle = turn + height * 6.0D;
            double widening = aura.radius() * (0.15D + height);

            sink.point(Math.cos(angle) * widening, -0.3D + height * 1.6D,
                    Math.sin(angle) * widening, 0, 0.01D, 0);
        }
    }

    private static void comet(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.35D * aura.speed();

        for (int i = 0; i < aura.density(); i++) {
            double angle = turn - i * 0.12D;
            double fade = 1.0D - i / (double) (aura.density() + 1);

            sink.point(Math.cos(angle) * aura.radius(),
                    Math.sin(angle * 0.5D) * aura.radius() * 0.3D,
                    Math.sin(angle) * aura.radius() * fade, 0, 0, 0);
        }
    }

    private static void lattice(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.05D * aura.speed();
        double side = aura.radius() * 0.8D;

        // The eight corners, turned about the vertical axis. Drawing edges would need far more
        // points than the budget allows, and the corners alone still read as a cube.
        for (int corner = 0; corner < 8; corner++) {
            if (corner >= aura.density() + 2) break;

            double sx = (corner & 1) == 0 ? -side : side;
            double sy = (corner & 2) == 0 ? -side : side;
            double sz = (corner & 4) == 0 ? -side : side;

            sink.point(sx * Math.cos(turn) - sz * Math.sin(turn), sy,
                    sx * Math.sin(turn) + sz * Math.cos(turn), 0, 0, 0);
        }
    }

    /** Two beats close together, then a rest: the rhythm is the whole pattern. */
    private static void heartbeat(Aura aura, long tick, Sink sink) {
        int period = Math.max(14, (int) (40 / Math.max(0.25D, aura.speed())));
        int phase = (int) (tick % period);

        boolean first = phase < 4;
        boolean second = phase >= 8 && phase < 12;
        if (!first && !second) return;

        double grown = aura.radius() * (first ? 0.5D + phase * 0.15D : 0.4D + (phase - 8) * 0.12D);
        int points = aura.density() * 3;

        for (int i = 0; i < points; i++) {
            double angle = i * (Math.PI * 2 / points);
            sink.point(Math.cos(angle) * grown, 0, Math.sin(angle) * grown, 0, 0, 0);
        }
    }

    /**
     * A five-pointed star lying flat, turning slowly.
     *
     * <p>Drawn by walking the vertices in the order that makes the figure -- every second one
     * -- and filling the line between each pair. A ring of five points would just be a ring;
     * the crossings are what make it a sigil.</p>
     */
    private static void sigil(Aura aura, long tick, Sink sink) {
        double turn = tick * 0.02D * aura.speed();
        int vertices = 5;
        int perEdge = Math.max(2, aura.density() / 2);

        for (int edge = 0; edge < vertices; edge++) {
            double a1 = turn + edge * 2 * (Math.PI * 2 / vertices);
            double a2 = turn + (edge + 1) * 2 * (Math.PI * 2 / vertices);

            double x1 = Math.cos(a1) * aura.radius();
            double z1 = Math.sin(a1) * aura.radius();
            double x2 = Math.cos(a2) * aura.radius();
            double z2 = Math.sin(a2) * aura.radius();

            for (int i = 0; i < perEdge; i++) {
                double t = i / (double) perEdge;
                sink.point(x1 + (x2 - x1) * t, -0.4D, z1 + (z2 - z1) * t, 0, 0, 0);
            }
        }
    }
}
