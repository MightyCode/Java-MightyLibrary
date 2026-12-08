package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about tweakable values: a value changed by the command tweak is read by the game, under its
// engine only; out of its bounds, it is refused
class RunnerTest {
    @Test
    void theCommandChangesTheSpeedOfThisEngine() {
        // @start region=test
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            Runner runner = new Runner();
            CommandResult result = engine.execute("tweak set manual:runner.speed 20");
            assertTrue(result.isSuccess(), result.getMessage());

            engine.run(() -> runner.update(1f));
            assertEquals(20f, runner.x());

            // Out of the bounds: refused, with the reason
            assertFalse(engine.execute("tweak set manual:runner.speed 50").isSuccess());
        }
        // @end
    }

    @Test
    void eachEngineStartsFromTheCode() {
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            Runner runner = new Runner();
            engine.run(() -> runner.update(1f));
            assertEquals(15f, runner.x());
        }
    }
}
