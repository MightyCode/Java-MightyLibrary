package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

// A test engine sees only the simulated inputs: what happens at the machine meanwhile (mouse, keys, gamepads) is ignored
class RealDevicesKitTest {
    @Test
    void theRealDevicesAreIgnoredByATestEngine(@TempDir Path game) throws InterruptedException {
        // No check on this thread before the engine: the engine kept by the @MightySceneTest classes of the run may rest
        // on it (it ignores the real devices too)
        try (TestEngine ignored = MightyTest.headless(new EngineConfig().setResourcesFolder(game.toString())).start()) {
            assertTrue(RealDevices.isIgnored());
            // No gamepad of the machine is seen, GLFW is not even asked
            assertFalse(new GlfwGamepadSource().isPresent(0));
            // Nor SDL: never started (no native library of SDL loaded) for the gamepads of a test engine
            GamepadManager gamepads = new GamepadManager();
            assertEquals(EGamepadBackend.NONE, gamepads.getBackend());
            gamepads.init();
            gamepads.updateInputs();
            assertTrue(gamepads.getConnectedGamepads().isEmpty());
            gamepads.unload();
        }

        // A setting of the engine: without engine on the thread, the real devices count
        AtomicBoolean ignoredWithoutEngine = new AtomicBoolean(true);
        Thread withoutEngine = new Thread(() -> ignoredWithoutEngine.set(RealDevices.isIgnored()), "kit-no-engine");
        withoutEngine.start();
        withoutEngine.join();
        assertFalse(ignoredWithoutEngine.get());
    }
}
