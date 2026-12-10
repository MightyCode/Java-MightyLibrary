package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about tweakable values: the monitors of a group read by tweak get, its button pressed by
// tweak press, its entries gone once the group is closed
class MovingPlatformTest {
    @Test
    void monitorReadAndButtonPressed() {
        // @start region=test
        try (TestEngine engine = MightyTest.headless(new ManualTestConfig().get()).start()) {
            MovingPlatform platform = engine.supply(MovingPlatform::new);
            engine.run(() -> platform.update(1f));
            assertEquals("2", engine.execute("tweak get platform.x").getData().getString("value"));

            CommandResult pressed = engine.execute("tweak press platform.restart");
            assertTrue(pressed.isSuccess(), pressed.getMessage());
            assertEquals(0f, platform.x());

            engine.run(platform::close);
            assertFalse(engine.execute("tweak get platform.x").isSuccess());
        }
        // @end
    }
}
