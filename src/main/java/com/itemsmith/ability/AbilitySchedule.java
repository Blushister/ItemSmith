package com.itemsmith.ability;

import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/**
 * Work an ability asked to happen later.
 *
 * <p>Every action until now resolved in the instant it fired, which quietly bounded what the
 * grammar could say: no effect could have a shape in time. A pull that becomes a throw, a
 * hold that wears off, a strike that repeats -- all of them are one idea, that an ability may
 * leave something behind for a later tick.</p>
 *
 * <p>Deliberately small. There is no persistence: a pending task is dropped when the server
 * stops, because the alternative is a save file full of half-finished effects that resume
 * against a world that has moved on. The queue is capped for the same reason a shape is
 * capped -- an ability must not be able to buy unbounded server work.</p>
 */
public final class AbilitySchedule {

    private AbilitySchedule() {}

    /** Tasks waiting at once, across every ability on the server. */
    private static final int MAX_PENDING = 512;

    /** Furthest ahead anything may be scheduled: a minute. */
    public static final int MAX_DELAY_TICKS = 1200;

    private record Task(ServerLevel level, long dueTick, Runnable action) {}

    private static final List<Task> PENDING = new ArrayList<>();

    /**
     * Runs {@code action} after a delay, on the server thread.
     *
     * <p>Silently drops the task when the queue is full. A refusal is the right failure here:
     * the caller is a cosmetic-to-mildly-destructive game effect, and there is nothing useful
     * it could do about being told no.</p>
     */
    public static void in(ServerLevel level, int ticks, Runnable action) {
        if (PENDING.size() < MAX_PENDING) always(level, ticks, action);
    }

    /** The same past the cap, for what ends an effect: dropping it would make it permanent. */
    public static void always(ServerLevel level, int ticks, Runnable action) {
        if (level == null || action == null) return;

        int delay = Math.max(1, Math.min(MAX_DELAY_TICKS, ticks));
        PENDING.add(new Task(level, level.getGameTime() + delay, action));
    }

    /** Runs whatever has come due. Called once per server tick. */
    public static void tick() {
        if (PENDING.isEmpty()) return;

        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Task task = PENDING.get(i);

            // A level that has gone away takes its pending work with it.
            if (task.level().getServer() == null) {
                PENDING.remove(i);
                continue;
            }
            if (task.level().getGameTime() < task.dueTick()) continue;

            PENDING.remove(i);
            try {
                task.action().run();
            } catch (RuntimeException e) {
                com.itemsmith.Itemsmith.LOGGER.warn(
                        "[Itemsmith] A delayed ability step failed.", e);
            }
        }
    }

    public static void clear() {
        PENDING.clear();
    }

    public static int pending() {
        return PENDING.size();
    }
}
