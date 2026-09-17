package com.itemsmith.ability;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bounds on delayed work.
 *
 * <p>The queue is the one place an ability can ask for server work that outlives the tick it
 * fired on, so its ceilings are what stop a composed effect from becoming a way to schedule
 * unbounded work. The timing itself needs a level and is left to play; what is checked here
 * is that the limits hold and that nothing is queued without one.</p>
 */
class AbilityScheduleTest {

    @AfterEach
    void emptyQueue() {
        AbilitySchedule.clear();
    }

    @Test
    @DisplayName("a task with no level is refused rather than queued")
    void nullLevelIsRefused() {
        AbilitySchedule.in(null, 20, () -> {});

        assertEquals(0, AbilitySchedule.pending());
    }

    @Test
    @DisplayName("ticking an empty queue does nothing and costs nothing")
    void emptyTickIsSafe() {
        AbilitySchedule.tick();

        assertEquals(0, AbilitySchedule.pending());
    }

    @Test
    @DisplayName("the delay ceiling is short enough that nothing outlives interest in it")
    void delayIsBounded() {
        // A minute. Long enough for any effect worth composing, short enough that a pending
        // task always belongs to something a player still remembers doing.
        assertTrue(AbilitySchedule.MAX_DELAY_TICKS <= 20 * 60);
        assertTrue(AbilitySchedule.MAX_DELAY_TICKS >= 20);
    }

    @Test
    @DisplayName("every action declares parameters it actually has a default for")
    void actionDefaultsMatchDeclarations() {
        // The editor builds an action form from these flags alone, so a mismatch shows up as
        // a field with nothing sensible in it rather than as an error anywhere.
        for (Action action : Action.values()) {
            if (action.usesDuration()) {
                assertTrue(action.defaultDuration() > 0,
                        action + " offers a duration field with no default to put in it");
            } else {
                assertEquals(0, action.defaultDuration(),
                        action + " carries a duration it never reads");
            }
            if (!action.usesPower()) {
                assertEquals(0.0D, action.defaultPower(),
                        action + " carries a power it never reads");
            }
        }
    }

    @Test
    @DisplayName("every drawn effect lets its particle be chosen")
    void drawnEffectsTakeAParticle() {
        // These exist to look like something, so the particle is not a detail to hard-code:
        // an effect whose particle cannot be picked is one effect, not a family of them.
        for (Action action : new Action[]{Action.SHOCKWAVE, Action.IMPLODE, Action.PILLAR,
                Action.DOME, Action.RUNE, Action.TRACE}) {
            assertTrue(action.usesArgument(), action + " must accept a particle id");
            assertTrue(action.usesDuration(), action + " is drawn over time and needs frames");
        }
    }
}
