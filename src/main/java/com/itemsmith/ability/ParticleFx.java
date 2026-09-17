package com.itemsmith.ability;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Particle effects that happen over time rather than all at once.
 *
 * <p>A single burst is what the game already gives you, and it is why every mod's effects
 * look the same: one call, one puff, no shape and no duration. What reads as a spell is a
 * figure that is <em>drawn</em> -- a ring that grows, a column that climbs, a glyph that
 * turns -- and drawing needs frames. {@link AbilitySchedule} supplies them.</p>
 *
 * <p>These are the one part of the visual layer that does cost the server: unlike an aura,
 * a shaped figure has to be sent, one packet per point. So the budget is small and explicit
 * -- {@value #MAX_POINTS} points per frame and at most {@value #MAX_FRAMES} frames -- and it
 * is spread across ticks rather than spent in one. An effect on a cooldown can afford that;
 * anything continuous should be an aura instead.</p>
 */
public final class ParticleFx {

    private ParticleFx() {}

    /** Points drawn in one frame. Each is one packet to everyone who can see it. */
    private static final int MAX_POINTS = 24;

    /** Frames one effect may span, however long it was configured for. */
    private static final int MAX_FRAMES = 12;

    /** Ticks between frames: fast enough to read as motion, slow enough to stay cheap. */
    private static final int FRAME_GAP = 2;

    /** An expanding ring on the ground. The classic impact, done properly. */
    public static void shockwave(ServerLevel level, Vec3 at, ParticleOptions particle,
                                 double radius, int frames) {
        int total = frames(frames);

        for (int frame = 0; frame < total; frame++) {
            double grown = radius * (frame + 1) / total;
            schedule(level, frame, () -> ring(level, at, particle, grown, 0.05D));
        }
    }

    /** The same, inward: everything closing on a point. */
    public static void implode(ServerLevel level, Vec3 at, ParticleOptions particle,
                               double radius, int frames) {
        int total = frames(frames);

        for (int frame = 0; frame < total; frame++) {
            double shrunk = radius * (total - frame) / (double) total;
            schedule(level, frame, () -> ring(level, at, particle, shrunk, 0.05D));
        }
    }

    /** A column climbing out of the point. */
    public static void pillar(ServerLevel level, Vec3 at, ParticleOptions particle,
                              double radius, int frames) {
        int total = frames(frames);

        for (int frame = 0; frame < total; frame++) {
            double height = frame * 0.5D;
            schedule(level, frame, () -> ring(level, at.add(0, height, 0), particle,
                    radius * 0.4D, 0.02D));
        }
    }

    /**
     * A shell drawn once, from the ground up.
     *
     * <p>Built from latitude rings rather than random points on a sphere: randomness gives a
     * cloud, and a dome has to look built.</p>
     */
    public static void dome(ServerLevel level, Vec3 at, ParticleOptions particle,
                            double radius, int frames) {
        int total = frames(frames);

        for (int frame = 0; frame < total; frame++) {
            double lift = (frame + 0.5D) / total;
            double y = radius * lift;
            double band = radius * Math.sqrt(Math.max(0, 1 - lift * lift));

            schedule(level, frame, () -> ring(level, at.add(0, y, 0), particle, band, 0.0D));
        }
    }

    /**
     * A glyph circle that turns as it is drawn.
     *
     * <p>The ring and the star inside it are laid down together, a slice at a time, so the
     * figure appears to be written rather than to pop into existence.</p>
     */
    public static void rune(ServerLevel level, Vec3 at, ParticleOptions particle,
                            double radius, int frames) {
        int total = frames(frames);

        for (int frame = 0; frame < total; frame++) {
            double turn = frame * 0.3D;
            int slice = frame;

            schedule(level, frame, () -> {
                // The outer ring is completed slice by slice, so it closes as the effect ends.
                int drawn = Math.max(2, MAX_POINTS / 2);
                for (int i = 0; i < drawn; i++) {
                    double angle = turn + (slice * drawn + i) * (Math.PI * 2 / (total * drawn));
                    point(level, at.x + Math.cos(angle) * radius, at.y + 0.1D,
                            at.z + Math.sin(angle) * radius, particle, 0.0D);
                }

                // Then one edge of the star inside it, per frame.
                int vertices = 5;
                double a1 = turn + (slice % vertices) * 2 * (Math.PI * 2 / vertices);
                double a2 = turn + ((slice % vertices) + 1) * 2 * (Math.PI * 2 / vertices);

                double x1 = Math.cos(a1) * radius * 0.8D;
                double z1 = Math.sin(a1) * radius * 0.8D;
                double x2 = Math.cos(a2) * radius * 0.8D;
                double z2 = Math.sin(a2) * radius * 0.8D;

                for (int i = 0; i < 8; i++) {
                    double t = i / 8.0D;
                    point(level, at.x + x1 + (x2 - x1) * t, at.y + 0.1D,
                            at.z + z1 + (z2 - z1) * t, particle, 0.0D);
                }
            });
        }
    }

    /** A line from one point to another, laid down from the near end outward. */
    public static void trace(ServerLevel level, Vec3 from, Vec3 to, ParticleOptions particle,
                             int frames) {
        int total = frames(frames);
        Vec3 span = to.subtract(from);

        for (int frame = 0; frame < total; frame++) {
            double reached = (frame + 1) / (double) total;

            schedule(level, frame, () -> {
                int steps = Math.min(MAX_POINTS, Math.max(2, (int) (span.length() * 2)));
                for (int i = 0; i < steps; i++) {
                    double t = reached * i / (double) steps;
                    Vec3 on = from.add(span.scale(t));
                    point(level, on.x, on.y, on.z, particle, 0.0D);
                }
            });
        }
    }

    // -- primitives ----------------------------------------------------------

    private static void ring(ServerLevel level, Vec3 at, ParticleOptions particle,
                             double radius, double drift) {
        if (radius <= 0.01D) return;

        // Points scale with the circumference, so a small ring is not a dense blob and a
        // large one is not a dotted line -- but never past the per-frame budget.
        int points = Math.min(MAX_POINTS, Math.max(6, (int) (radius * 8)));

        for (int i = 0; i < points; i++) {
            double angle = i * (Math.PI * 2 / points);
            point(level, at.x + Math.cos(angle) * radius, at.y,
                    at.z + Math.sin(angle) * radius, particle, drift);
        }
    }

    private static void point(ServerLevel level, double x, double y, double z,
                              ParticleOptions particle, double drift) {
        level.sendParticles(particle, x, y, z, 1, 0, drift, 0, 0.0D);
    }

    private static void schedule(ServerLevel level, int frame, Runnable draw) {
        if (frame == 0) {
            draw.run();
            return;
        }
        AbilitySchedule.in(level, frame * FRAME_GAP, draw);
    }

    private static int frames(int requested) {
        return Math.max(3, Math.min(MAX_FRAMES, requested));
    }

    /** The particle a step named, falling back to something visible rather than to nothing. */
    public static ParticleOptions resolve(String id) {
        if (id == null) return ParticleTypes.END_ROD;

        // "itemsmith:glyph#ff3366" -- the colour rides in the same field as the name, because
        // an action step has room for one argument and a figure nobody can recolour is one
        // effect rather than a family of them.
        int hash = id.indexOf('#');
        if (hash < 0) return resolve(id, -1);

        try {
            return resolve(id.substring(0, hash),
                    Integer.parseInt(id.substring(hash + 1).trim(), 16) & 0xFFFFFF);
        } catch (NumberFormatException e) {
            return resolve(id.substring(0, hash), -1);
        }
    }

    /**
     * The same, with a tint when the particle can take one.
     *
     * <p>Ours all can, which is the point of having them: a drawn figure that cannot be
     * coloured is one effect rather than a family of them.</p>
     */
    public static ParticleOptions resolve(String id, int colour) {
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) return ParticleTypes.END_ROD;

        var type = BuiltInRegistries.PARTICLE_TYPE.get(parsed);
        if (type == null) return ParticleTypes.END_ROD;

        if (parsed.getNamespace().equals(com.itemsmith.Itemsmith.MOD_ID)) {
            @SuppressWarnings("unchecked")
            var ours = (net.minecraft.core.particles.ParticleType<
                    net.minecraft.core.particles.ColorParticleOption>) type;
            return net.minecraft.core.particles.ColorParticleOption.create(ours,
                    0xFF000000 | (colour < 0 ? 0xFFFFFF : colour));
        }

        return type instanceof SimpleParticleType simple ? simple : ParticleTypes.END_ROD;
    }
}
