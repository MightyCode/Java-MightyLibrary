package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scheduling.Phases;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibmanual.DuelPhases.EDuel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about what happens later: the title then the fight, a shell each half second that goes after
// two seconds, the result then another round
class DuelPhasesTest {
    // Ticks of 1 / 60 s, moved as the engine moves the phases of a scene; the trigger held or not
    private static void play(TestEngine engine, Phases<EDuel> phases, DuelPhases duel, double seconds, boolean shoots) {
        for (int i = 0; i < Math.round(seconds * 60); ++i) {
            engine.step();
            engine.run(() -> {
                phases.update(GameTime.DeltaTime());
                if (shoots)
                    duel.shoot();
                duel.world().update();
            });
        }
    }

    @Test
    void aRoundThenAnother() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            Phases<EDuel> phases = new Phases<>(EDuel.class);
            DuelPhases duel = engine.supply(() -> new DuelPhases(phases));

            play(engine, phases, duel, 1, true);
            assertTrue(phases.is(EDuel.COUNTDOWN));
            assertEquals(1, duel.titleAlpha());
            assertEquals(0, duel.shells(), "no shot before the fight");

            // 0.25 + 1.5 + 0.25 s
            play(engine, phases, duel, 1.1, false);
            assertTrue(phases.is(EDuel.FIGHT));
            assertEquals(0, duel.titleAlpha());
            assertEquals(1, duel.rounds());

            // Shots at 0, 0.5, 1 s
            play(engine, phases, duel, 1.2, true);
            assertEquals(3, duel.shells());
            play(engine, phases, duel, 2.2, false);
            assertEquals(0, duel.shells(), "each one goes after two seconds");

            play(engine, phases, duel, 6, true);
            assertTrue(duel.shells() > 0);
            play(engine, phases, duel, 1, false);
            assertTrue(phases.is(EDuel.RESULT));
            assertEquals(0, duel.shells(), "the exit of the fight clears the world");

            play(engine, phases, duel, 5.2, false);
            assertTrue(phases.is(EDuel.FIGHT));
            assertEquals(2, duel.rounds());

            engine.run(() -> duel.world().unregister());
        }
    }
}
