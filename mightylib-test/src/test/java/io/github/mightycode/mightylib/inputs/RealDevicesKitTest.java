package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.ContextManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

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

    // The gamepads of an engine follow its own setting, whatever thread asks for them first (a thread without engine
    // once read the real ones through GLFW, out of the main thread, and killed the JVM beside a windowed engine)
    @Test
    void theGamepadsOfAnEngineDoNotDependOnTheThreadThatAsks(@TempDir Path game) throws InterruptedException {
        try (TestEngine engine = MightyTest.headless(new EngineConfig().setResourcesFolder(game.toString())).start()) {
            // The engine itself, taken here: the test engine is driven only from the thread that started it
            ContextManager contexts = engine.engine().contexts();
            AtomicReference<EGamepadBackend> backend = new AtomicReference<>();
            Thread withoutEngine = new Thread(() -> backend.set(contexts.getGamepadManager().getBackend()),
                    "kit-no-engine");
            withoutEngine.start();
            withoutEngine.join();
            assertEquals(EGamepadBackend.NONE, backend.get());
        }
    }

    // An engine without window reads no real gamepad (SDL and GLFW belong to the main thread), even outside the kit
    @Test
    void anEngineWithoutWindowReadsNoRealGamepad(@TempDir Path game) {
        try (TestEngine engine = MightyTest.headless(new EngineConfig().setResourcesFolder(game.toString())).start()) {
            KitEngineAccess.setRealDevicesIgnored(engine.engine(), false);
            try {
                GamepadManager gamepads = new GamepadManager(engine.engine());
                assertEquals(EGamepadBackend.NONE, gamepads.getBackend());
            } finally {
                KitEngineAccess.setRealDevicesIgnored(engine.engine(), true);
            }
        }
    }
}
