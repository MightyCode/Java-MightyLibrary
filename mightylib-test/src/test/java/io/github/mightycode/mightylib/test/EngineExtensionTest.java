package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;
import org.lwjgl.glfw.GLFW;
import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.junit.platform.testkit.engine.EngineTestKit;

import java.nio.file.Paths;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// @MightyEngineTest: a started headless engine per test, closed after it, the classes and methods in parallel under
// the parallel execution of JUnit; @MightySceneTest: the classes in series on one thread, CONCURRENT refused.
// Isolated: it runs JUnit itself (its own parallel runs, windows on the root thread of its JUnit), nothing else running
// meanwhile. SAME_THREAD: on the root thread of the run, where the engine kept by the scene classes rests (closed by
// KeptEngineClosed: the windows of its JUnit take GLFW)
@MightyEngineTest(config = EngineExtensionTest.Config.class)
@ExtendWith(KeptEngineClosed.class)
@Isolated
@Execution(ExecutionMode.SAME_THREAD)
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

    // Counted down by each test that meets the others, set before each run
    private static volatile CountDownLatch together;

    // Waits for the other tests of the run to be running too: they ran one after the other otherwise (bounded wait)
    private static void meet(TestEngine engine) throws InterruptedException {
        assertTrue(engine.step().execute("kitgame:time").isSuccess());
        together.countDown();
        assertTrue(together.await(MEET_SECONDS, TimeUnit.SECONDS), "the other tests did not run meanwhile");
        assertSame(engine.engine(), Engine.current());
        assertTrue(engine.step().execute("kitgame:time").isSuccess());
    }

    private static final int MEET_SECONDS = 20;

    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class ParallelClassA {
        @Test
        void meets(TestEngine engine) throws InterruptedException {
            meet(engine);
        }
    }

    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class ParallelClassB {
        @Test
        void meets(TestEngine engine) throws InterruptedException {
            meet(engine);
        }
    }

    @MightyEngineTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @Execution(ExecutionMode.CONCURRENT)
    static class ConcurrentMethods {
        @Test
        void first(TestEngine engine) throws InterruptedException {
            meet(engine);
        }

        @Test
        void second(TestEngine engine) throws InterruptedException {
            meet(engine);
        }
    }

    // The threads the scene classes of a run started on (before any engine: recorded without GL too)
    private static final Set<Thread> SCENE_THREADS = ConcurrentHashMap.newKeySet();

    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class SceneClassA {
        @BeforeAll
        static void recordThread() {
            SCENE_THREADS.add(Thread.currentThread());
        }

        @Test
        void aTest(SceneRunner scenes) {
            SCENE_THREADS.add(Thread.currentThread());
            scenes.frames(1);
        }
    }

    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class SceneClassB {
        @BeforeAll
        static void recordThread() {
            SCENE_THREADS.add(Thread.currentThread());
        }

        @Test
        void aTest(SceneRunner scenes) {
            SCENE_THREADS.add(Thread.currentThread());
            scenes.frames(1);
        }
    }

    // A test that fails while it holds a button, then a test on the same engine: the button is up from its start
    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class HeldInputClass {
        @Test
        @Order(1)
        void failsWhileItHoldsAButton(SceneRunner scenes) {
            scenes.mouseHold(GLFW.GLFW_MOUSE_BUTTON_RIGHT).frames(3);
            assertTrue(scenes.inputs().getMouseManager().getButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT));
            fail("failed on purpose before its release");
        }

        @Test
        @Order(2)
        void startsWithNothingHeld(SceneRunner scenes) {
            for (int i = 0; i < 3; ++i) {
                scenes.frames(1);
                assertFalse(scenes.inputs().getMouseManager().getButton(GLFW.GLFW_MOUSE_BUTTON_RIGHT), "tick " + i);
            }
        }
    }

    // A test that leaves the time of the game paused with steps left, frozen and slowed, then a test on the same
    // engine: its game time runs at scale 1 from its start
    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class LeftGameTimeClass {
        @Test
        @Order(1)
        void leavesTheGameTimeStopped(SceneRunner scenes) {
            scenes.engine().run(() -> {
                Clock game = scenes.engine().engine().time().game();
                game.setScale(0.5f);
                game.freeze(60f);
                game.pause();
                game.pause(Identifier.of("game", "menu"));
                game.step(5);
            });
            scenes.frames(1);
        }

        @Test
        @Order(2)
        void startsWithTheGameTimeRunning(SceneRunner scenes) {
            Clock game = scenes.engine().supply(() -> scenes.engine().engine().time().game());
            double before = scenes.engine().supply(game::now);
            scenes.frames(1);
            scenes.engine().run(() -> {
                assertFalse(game.isPaused(), "paused");
                assertEquals(0, game.stepsLeft(), "steps left");
                assertFalse(game.isFrozen(), "frozen");
                assertEquals(1f, game.scale(), "scale");
                assertTrue(game.now() > before, "the game time moves at the first tick");
            });
        }
    }

    // A scene whose loading never ends: its loading scene waits for an element never loaded
    public static final class NeverLoadedScene extends Scene {
        @Override
        protected TemplateSceneLoading createLoadingScene(String[] args) {
            TemplateSceneLoading loading = new TemplateSceneLoading() { };
            loading.addElementToLoad(() -> false);
            return loading;
        }
    }

    private static volatile TestEngine stuckEngine;

    // A test whose wait of the loading expires, then a test of the same class: it runs on a new engine, without
    // waiting for the loading of the first
    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    @TestMethodOrder(MethodOrderer.OrderAnnotation.class)
    static class StuckLoadingClass {
        @Test
        @Order(1)
        void waitsForALoadingThatNeverEnds(SceneRunner scenes) {
            stuckEngine = scenes.engine();
            scenes.start(NeverLoadedScene::new).untilLoaded(Duration.ofMillis(STUCK_WAIT_MILLISECONDS));
        }

        @Test
        @Order(2)
        void runsOnANewEngine(SceneRunner scenes) {
            assertNotSame(stuckEngine, scenes.engine());
            assertTrue(stuckEngine.isClosed(), "the engine of the expired wait is closed");
            scenes.toEmptyScene();
        }
    }

    private static final int STUCK_WAIT_MILLISECONDS = 300;

    // A test that expects the expiry of its wait: it passes, nothing is checked on what the blocked loading holds
    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class CaughtExpiryClass {
        @Test
        void catchesTheExpiry(SceneRunner scenes) {
            scenes.start(NeverLoadedScene::new);
            assertThrows(AssertionError.class, () -> scenes.untilLoaded(Duration.ofMillis(STUCK_WAIT_MILLISECONDS)));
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

    @MightySceneTest(config = Config.class)
    @EnabledIf(INNER_RUN)
    static class ConcurrentSceneMethod {
        @Test
        @Execution(ExecutionMode.CONCURRENT)
        void aTest(SceneRunner scenes) {
            fail("never run: refused before");
        }
    }

    // A JUnit of its own, parallel execution enabled or not, everything CONCURRENT by default (as the parallel
    // configuration of a game), a fixed pool: the tests that meet run together even on a small machine
    private static EngineExecutionResults run(boolean parallel, Class<?>... types) {
        together = new CountDownLatch(2);
        SCENE_THREADS.clear();
        return EngineTestKit.engine("junit-jupiter")
                .selectors(Arrays.stream(types).map(DiscoverySelectors::selectClass).toArray(DiscoverySelector[]::new))
                .configurationParameter(INNER_RUN_PROPERTY, "true")
                .configurationParameter(MightySceneExtension.PARALLEL_PROPERTY, Boolean.toString(parallel))
                .configurationParameter("junit.jupiter.execution.parallel.mode.default", "concurrent")
                .configurationParameter("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
                .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
                .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", "4")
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
    void theHeadlessClassesRunUnderTheParallelExecution() {
        EngineExecutionResults results = run(true, KitClass.class);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.started(2).succeeded(2));
    }

    @Test
    void twoHeadlessClassesRunAtTheSameTime() {
        EngineExecutionResults results = run(true, ParallelClassA.class, ParallelClassB.class);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.succeeded(2));
    }

    @Test
    void theConcurrentMethodsOfAHeadlessClassRunAtTheSameTime() {
        EngineExecutionResults results = run(true, ConcurrentMethods.class);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.succeeded(2));
    }

    // With windows: the engine kept by the scene classes of this run was closed (KeptEngineClosed), the JUnit below
    // takes GLFW on its own root thread
    @Test
    @Tag("gl")
    void theSceneClassesRunInSeriesOnOneThread() {
        EngineExecutionResults results = run(true, SceneClassA.class, ParallelClassA.class, SceneClassB.class,
                ParallelClassB.class);
        assertEquals(List.of(), failures(results));
        assertEquals(1, SCENE_THREADS.size(), SCENE_THREADS.toString());
        // The headless classes met meanwhile
        assertEquals(0, together.getCount());
    }

    // What a test holds never reaches the next one, even when it fails before its release
    @Test
    @Tag("gl")
    void theSimulatedInputsAreReleasedBeforeEachTest() {
        EngineExecutionResults results = run(false, HeldInputClass.class);
        List<Throwable> failures = failures(results);
        assertEquals(1, failures.size(), failures.toString());
        assertEquals("failed on purpose before its release", failures.get(0).getMessage());
        results.testEvents().assertStatistics(stats -> stats.started(2).failed(1).succeeded(1));
    }

    @Test
    @Tag("gl")
    void theGameTimeIsResetBeforeEachTest() {
        EngineExecutionResults results = run(false, LeftGameTimeClass.class);
        List<Throwable> failures = failures(results);
        assertTrue(failures.isEmpty(), failures.toString());
        results.testEvents().assertStatistics(stats -> stats.started(2).succeeded(2));
    }

    // An expired wait says what the loading waits for, and does not make the next tests wait for it
    @Test
    @Tag("gl")
    void aWaitOfTheLoadingThatExpiresClosesTheEngine() {
        EngineExecutionResults results = run(false, StuckLoadingClass.class);
        List<Throwable> failures = failures(results);
        assertEquals(1, failures.size(), failures.toString());
        String message = failures.get(0).getMessage();
        assertTrue(message.startsWith("Scene NeverLoadedScene not loaded after " + STUCK_WAIT_MILLISECONDS + " ms"),
                message);
        assertTrue(message.contains("scene loading: true") && message.contains("\"sceneLoading\":true"), message);
        results.testEvents().assertStatistics(stats -> stats.started(2).failed(1).succeeded(1));
    }

    // Caught by the test, the expiry fails nothing after it (no leak check on the blocked loading)
    @Test
    @Tag("gl")
    void anExpiryCaughtByTheTestFailsNothing() {
        EngineExecutionResults results = run(false, CaughtExpiryClass.class);
        assertEquals(List.of(), failures(results));
        results.testEvents().assertStatistics(stats -> stats.started(1).succeeded(1));
    }

    @Test
    void aSceneClassOrTestMadeConcurrentIsRefused() {
        assertRefused(run(true, ConcurrentSceneClass.class), "ConcurrentSceneClass");
        assertRefused(run(true, ConcurrentSceneMethod.class), "aTest");
    }
}
