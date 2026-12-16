package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The errors of the shutdown of an engine kept by @MightySceneTest fail the run when the root store closes, named by
// the last class that used it; the problems it received between its tests are not its own
// Isolated: it sends an error without engine on purpose, which every engine running meanwhile would receive
@Isolated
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

    // Another engine starts and closes: the kept one stays open, then reports its shutdown only
    @Test
    void aKeptEngineOutlivesTheNextEngineAndReportsItsShutdownOnly() {
        MightySceneExtension.Kept kept = kept(true);

        TestEngine next = MightyTest.headless(HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder")));
        try {
            next.start();
            assertFalse(kept.engine.isClosed());
            // Sent without engine: received by both, announced by the test of the next one, not a problem of the
            // shutdown of the kept one
            next.expectProblem(ELogLevel.ERROR, "between its tests");
            Thread withoutEngine = new Thread(() -> Logger.Error("shared-shutdown-test", "between its tests"));
            withoutEngine.start();
            withoutEngine.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        } finally {
            next.close();
        }

        AssertionError failure = assertThrows(AssertionError.class, kept::close);
        assertTrue(failure.getMessage().contains(MESSAGE), failure.getMessage());
        assertFalse(failure.getMessage().contains("between its tests"), failure.getMessage());
    }

    // Its own problems after its last test (a task of its workers that fails late) are still reported at its shutdown
    @Test
    void theOwnProblemsOfAKeptEngineAfterItsLastTestAreReported() {
        MightySceneExtension.Kept kept = kept(false);
        kept.engine.run(() -> Logger.Error("shared-shutdown-test", "own error after its last test"));

        AssertionError failure = assertThrows(AssertionError.class, kept::close);
        assertTrue(failure.getMessage().contains("own error after its last test"), failure.getMessage());
    }

    @Test
    void aCleanShutdownOrAFailedTestReportsNothing() {
        assertDoesNotThrow(kept(false)::close);

        MightySceneExtension.Kept afterAFailure = kept(true);
        afterAFailure.closeEngine(false);
        assertDoesNotThrow(afterAFailure::close);
    }
}
