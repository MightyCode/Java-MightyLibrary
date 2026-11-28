package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The errors of the shutdown of an engine kept by @MightySceneTest fail the run when the root store closes, named by
// the last class that used it, wherever the engine was closed from
class SharedShutdownTest {
    private static final String MESSAGE = "error of the shutdown of the shared engine";

    private static final class FailingShutdown implements IPlugin {
        @Override
        public String namespace() {
            return "sharedshutdown";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.lifecycle().onShutdown(() -> Logger.Error("shared-shutdown-test", MESSAGE));
        }
    }

    private static MightySceneExtension.Kept kept(boolean failingShutdown) {
        TestEngine engine = MightyTest.headless(HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder")));
        if (failingShutdown)
            engine.config().addPlugin(new FailingShutdown());
        engine.start();
        engine.markShared();

        MightySceneExtension.Kept kept = new MightySceneExtension.Kept();
        kept.engine = engine;
        kept.user = "SomeSceneGLTest";
        return kept;
    }

    @Test
    void anErrorOfTheShutdownFailsTheCloseOfTheRootStore() {
        MightySceneExtension.Kept kept = kept(true);

        AssertionError failure = assertThrows(AssertionError.class, kept::close);
        assertTrue(failure.getMessage().contains("SomeSceneGLTest"), failure.getMessage());
        assertTrue(failure.getMessage().contains(MESSAGE), failure.getMessage());
        // Reported once
        assertDoesNotThrow(kept::close);
    }

    @Test
    void anEngineClosedByTheNextEngineIsStillReported() {
        MightySceneExtension.Kept kept = kept(true);

        // The next engine closes the shared one at its start
        TestEngine next = MightyTest.headless(HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder")));
        try {
            next.start();
            assertTrue(kept.engine.isClosed());
        } finally {
            next.close();
        }

        AssertionError failure = assertThrows(AssertionError.class, kept::close);
        assertTrue(failure.getMessage().contains(MESSAGE), failure.getMessage());
    }

    @Test
    void aCleanShutdownOrAFailedTestReportsNothing() {
        assertDoesNotThrow(kept(false)::close);

        MightySceneExtension.Kept afterAFailure = kept(true);
        afterAFailure.closeEngine(false);
        assertDoesNotThrow(afterAFailure::close);
    }
}
