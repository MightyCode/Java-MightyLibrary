package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;

import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Collectors;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

// @MightyEngineTest: a started headless engine per test, closed after it; the parallel execution of JUnit refused
@MightyEngineTest(config = EngineExtensionTest.Config.class)
class EngineExtensionTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder"));
        }
    }

    private static TestEngine previous;

    @AfterAll
    static void theLastEngineIsClosed() {
        assertThrows(IllegalStateException.class, previous::step);
    }

    private void check(TestEngine engine) {
        assertNotSame(previous, engine);
        if (previous != null)
            assertThrows(IllegalStateException.class, previous::step);
        previous = engine;

        assertTrue(engine.step(2).execute("kitgame:time").isSuccess());
        assertEquals(1f / 50f, GameTime.DeltaTime(), 1e-6);
    }

    @Test
    void anEngineIsGiven(TestEngine engine) {
        check(engine);
    }

    @Test
    void eachTestHasItsOwnEngine(TestEngine engine) {
        check(engine);
    }

    // Given by run() only, read by the condition of the nested classes
    private static final String INNER_RUN_PROPERTY = "mightylib.test.engineExtensionTest.innerRun";
    private static final String INNER_RUN = "io.github.mightycode.mightylib.test.EngineExtensionTest#isInnerRun";

    // The nested classes run only in the JUnit launched by run(): Surefire skips them, but a scan of the package
    // (IntelliJ on the module) finds them as top-level classes
    static boolean isInnerRun(ExtensionContext context) {
        return context.getConfigurationParameter(INNER_RUN_PROPERTY).map(Boolean::parseBoolean).orElse(false);
    }

    // Classes run by a JUnit launched from the tests below, never on their own (isInnerRun)
    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class KitClass {
        @Test
        void first(TestEngine engine) {
            assertTrue(engine.step().execute("kitgame:time").isSuccess());
        }

        @Test
        void second(TestEngine engine) {
            assertTrue(engine.step().execute("kitgame:time").isSuccess());
        }
    }

    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @Execution(ExecutionMode.CONCURRENT)
    static class ConcurrentKitClass {
        @Test
        void aTest(TestEngine engine) {
            assertTrue(engine.step().execute("kitgame:time").isSuccess());
        }
    }

    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class ConcurrentKitMethod {
        @Test
        @Execution(ExecutionMode.CONCURRENT)
        void aTest(TestEngine engine) {
            assertTrue(engine.step().execute("kitgame:time").isSuccess());
        }
    }

    // The scene extension refuses before any engine (no GL needed)
    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @Execution(ExecutionMode.CONCURRENT)
    static class ConcurrentSceneClass {
        @Test
        void aTest(SceneRunner scenes) {
            fail("never run: refused before");
        }
    }

    private static EngineExecutionResults run(Class<?> type, boolean parallel) {
        // An engine kept by the scene tests of this run is closed here, on its own thread: the JUnit launched below
        // runs on the threads of its pool (parallel execution), which may not close it
        MightyTest.headless(new Config().get()).start().close();
        return EngineTestKit.engine("junit-jupiter")
                .selectors(selectClass(type))
                .configurationParameter(INNER_RUN_PROPERTY, "true")
                .configurationParameter(MightyEngineExtension.PARALLEL_PROPERTY, Boolean.toString(parallel))
                .configurationParameter("junit.jupiter.execution.parallel.mode.default", "concurrent")
                .configurationParameter("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
                .execute();
    }

    private static List<Throwable> failures(EngineExecutionResults results) {
        return results.allEvents().failed().stream()
                .map(event -> event.getRequiredPayload(TestExecutionResult.class).getThrowable()
                        .orElseThrow(AssertionError::new))
                .collect(Collectors.toList());
    }

    private static void assertRefused(EngineExecutionResults results, String name) {
        List<Throwable> failures = failures(results);
        assertEquals(1, failures.size(), failures.toString());
        Throwable refused = failures.get(0);
        assertInstanceOf(IllegalStateException.class, refused);
        assertTrue(refused.getMessage().contains(name), refused.getMessage());
        assertTrue(refused.getMessage().contains("runs in parallel"), refused.getMessage());
        assertTrue(refused.getMessage().contains("SAME_THREAD"), refused.getMessage());
    }

    @Test
    void theClassesOfTheKitRunOnOneThreadWhateverTheDefaultModes() {
        EngineExecutionResults results = run(KitClass.class, true);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.started(2).succeeded(2));
    }

    @Test
    void anEffectiveParallelExecutionIsRefused() {
        assertRefused(run(ConcurrentKitClass.class, true), "ConcurrentKitClass");
        assertRefused(run(ConcurrentKitMethod.class, true), "aTest");
        assertRefused(run(ConcurrentSceneClass.class, true), "ConcurrentSceneClass");
    }

    @Test
    void aConcurrentModeWithoutTheParallelExecutionIsAccepted() {
        EngineExecutionResults results = run(ConcurrentKitClass.class, false);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.succeeded(1));
    }
}
