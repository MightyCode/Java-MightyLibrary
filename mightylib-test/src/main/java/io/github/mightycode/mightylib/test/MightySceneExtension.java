package io.github.mightycode.mightylib.test;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.platform.commons.support.AnnotationSupport;
import org.opentest4j.TestAbortedException;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The extension of @MightySceneTest: one engine with a hidden window per configuration, kept in the root store
 * (closed at the end of the run, or by the next class whose settings differ; it stays open while other engines start
 * and close), leak check around each test. The errors of the
 * shutdown of a kept engine fail the run when the root store closes, named by the last class that used the engine.
 * A class or a test that JUnit runs in parallel fails (RequireSequential): the engines with windows run on the thread
 * of GLFW; a kept engine is never used nor closed from another thread than the one that started it
 * (TestEngine.requireThread).
 */
public final class MightySceneExtension implements BeforeAllCallback, BeforeEachCallback, AfterEachCallback,
        ParameterResolver {
    private static final ExtensionContext.Namespace NAMESPACE =
            ExtensionContext.Namespace.create(MightySceneExtension.class);

    /** True (the CI): a test with GL fails without GL instead of being skipped, so none is skipped unseen. */
    public static final String REQUIRE_GL_PROPERTY = "mightylib.test.requireGL";

    // The property of JUnit that enables its parallel execution (the modes only count when it is true)
    static final String PARALLEL_PROPERTY = "junit.jupiter.execution.parallel.enabled";

    // The engine kept between the tests, and what it was started from
    static final class Kept implements ExtensionContext.Store.CloseableResource {
        TestEngine engine;
        Class<?> config;
        String[] sources;
        boolean strictResources;
        // GL unavailable here: every scene test is skipped with this reason
        String unavailable;
        // The last test class that used the engine, and the failures of the shutdowns of the engines closed so far
        String user;
        final List<AssertionError> shutdownFailures = new ArrayList<>();

        // The engine was started from these settings (the problems and leaks of a test do not count)
        boolean sameSettings(MightySceneTest settings) {
            return config == settings.config() && Arrays.equals(sources, settings.sources())
                    && strictResources == settings.strictResources();
        }

        void remember(MightySceneTest settings) {
            config = settings.config();
            sources = settings.sources().clone();
            strictResources = settings.strictResources();
        }

        // check false: closed after a test that failed, the problems of the shutdown may come from its failure
        void closeEngine(boolean check) {
            if (engine == null)
                return;
            TestEngine closing = engine;
            // Kept, not lost, when closed from another thread: the error names both threads
            closing.requireThread();
            engine = null;
            closing.close();
            AssertionError failure = closing.takeSharedShutdownFailure();
            if (check && failure != null)
                shutdownFailures.add(Named("the tests of " + user + " (shutdown of their engine)", failure));
        }

        // The root store closes (end of the run): JUnit reports the failure on the run
        @Override
        public void close() {
            closeEngine(true);
            if (shutdownFailures.isEmpty())
                return;
            AssertionError first = shutdownFailures.get(0);
            for (AssertionError other : shutdownFailures.subList(1, shutdownFailures.size()))
                first.addSuppressed(other);
            shutdownFailures.clear();
            throw first;
        }
    }

    private static MightySceneTest settings(ExtensionContext context) {
        return AnnotationSupport.findAnnotation(context.getRequiredTestClass(), MightySceneTest.class)
                .orElseThrow(() -> new ParameterResolutionException("A SceneRunner needs @MightySceneTest on the class"));
    }

    // The engine kept for the scene tests of the run, closed (a test that checks the end of GLFW with its engines)
    static void CloseKept(ExtensionContext context) {
        kept(context).closeEngine(true);
    }

    private static Kept kept(ExtensionContext context) {
        return context.getRoot().getStore(NAMESPACE).getOrComputeIfAbsent(Kept.class, key -> new Kept(), Kept.class);
    }

    private static SceneRunner runner(ExtensionContext context) {
        MightySceneTest settings = settings(context);
        Kept kept = kept(context);
        if (kept.unavailable != null)
            throw unavailable(kept.unavailable, null);

        // Its loading never ended: closed without its checks, they would fail on what the blocked loading holds
        if (kept.engine != null && !kept.engine.isClosed() && kept.engine.hasLoadingExpired())
            kept.closeEngine(false);
        boolean same = kept.engine != null && !kept.engine.isClosed() && kept.sameSettings(settings);
        if (!same) {
            kept.closeEngine(true);
            TestEngine engine = MightyTest.withWindow(MightyEngineExtension.newConfig(settings.config()));
            for (String source : settings.sources())
                engine.addSource(Paths.get(source));
            if (!settings.strictResources())
                engine.allowResourceFailures();
            try {
                engine.start();
            } catch (GLUnavailableException e) {
                kept.unavailable = e.getMessage();
                throw unavailable(kept.unavailable, e);
            }
            engine.markShared();
            kept.engine = engine;
            kept.remember(settings);
        }
        kept.user = context.getRequiredTestClass().getSimpleName();

        return kept.engine.scenes();
    }

    private static RuntimeException unavailable(String reason, Throwable cause) {
        if (Boolean.getBoolean(REQUIRE_GL_PROPERTY))
            throw new AssertionError("Test with GL without GL (" + REQUIRE_GL_PROPERTY + "=true): " + reason, cause);
        return new TestAbortedException("Test with GL skipped: " + reason, cause);
    }

    /**
     * The class or test of the context does not run in parallel: the effective mode counts, so the parallel execution
     * enabled with the scene classes in SAME_THREAD (their annotation) is accepted.
     * @throws IllegalStateException with what to do instead otherwise
     */
    static void RequireSequential(ExtensionContext context) {
        boolean parallel = context.getConfigurationParameter(PARALLEL_PROPERTY).map(Boolean::parseBoolean)
                .orElse(false);
        if (!parallel || context.getExecutionMode() != ExecutionMode.CONCURRENT)
            return;
        throw new IllegalStateException(context.getDisplayName() + " runs in parallel (CONCURRENT, "
                + PARALLEL_PROPERTY + "=true), refused by the test kit (the windows run on the thread of GLFW)"
                + TestEngine.PARALLEL_HINT);
    }

    @Override
    public void beforeAll(ExtensionContext context) {
        RequireSequential(context);
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        RequireSequential(context);
        SceneRunner runner = runner(context);
        // Applied by the ticks of the return to the empty scene: the test starts with nothing held, the schemes with
        // their first players, its game time running at scale 1 (a freeze or a pause left by the previous test would
        // delay its first ticks), without the music it left
        runner.releaseInputs().focusMainWindow().resetPlayers().resetGameTime().toEmptyScene().resetMusic();
        // After it: the scene left by the previous test may still draw until it is replaced
        runner.resetRandom();
        if (settings(context).checkLeaks())
            context.getStore(NAMESPACE).put(Map.class, runner.leakSnapshot());
        runner.engine().beginTest();
    }

    @Override
    @SuppressWarnings("unchecked")
    public void afterEach(ExtensionContext context) {
        Kept kept = kept(context);
        if (kept.engine == null || kept.engine.isClosed())
            return;

        SceneRunner runner = kept.engine.scenes();
        boolean testFailed = context.getExecutionException().isPresent();
        // A wait of the test expired, even one the test caught: no return to the empty scene (a second wait) nor
        // checks of what the blocked loading holds, the next test starts a new engine
        boolean expired = kept.engine.hasLoadingExpired();
        AssertionError leak = null;
        try {
            if (!expired)
                runner.toEmptyScene().resetMusic();
            Map<String, Integer> before = context.getStore(NAMESPACE).remove(Map.class, Map.class);
            if (before != null && !testFailed && !expired)
                runner.assertNoLeak(before);
        } catch (AssertionError e) {
            leak = e;
        } catch (RuntimeException e) {
            // The engine may be in a bad state: the next test starts a new one
            AssertionError problems = kept.engine.endTest(true);
            kept.closeEngine(false);
            if (problems != null)
                e.addSuppressed(problems);
            throw e;
        }

        // After the return to the empty scene: the unload of the scene of the test is part of it
        // An expired wait: the announces of the test may be unmet because of the blocked loading
        AssertionError problems = kept.engine.endTest(testFailed || expired);
        // A test that threw (not an assertion) may leave a half-loaded scene whose objects are freed later, in the
        // next test: the next test starts a new engine
        Throwable thrown = context.getExecutionException().orElse(null);
        if ((thrown != null && !(thrown instanceof AssertionError)) || expired)
            kept.closeEngine(false);
        AssertionError failure = Combined(leak, problems);
        if (failure != null)
            throw Named(context.getDisplayName(), failure);
    }

    // The check runs after the test: its failure names the test (the scene of a parameterized test, for example)
    static AssertionError Named(String test, AssertionError failure) {
        AssertionError named = new AssertionError("After " + test + ": " + failure.getMessage(), failure.getCause());
        for (Throwable suppressed : failure.getSuppressed())
            named.addSuppressed(suppressed);
        return named;
    }

    // One failure for the leaks and the problems of a test (the stack trace of the first error as cause)
    static AssertionError Combined(AssertionError leak, AssertionError problems) {
        if (leak == null)
            return problems;
        if (problems == null)
            return leak;
        AssertionError both = new AssertionError(leak.getMessage() + "\n" + problems.getMessage(), problems.getCause());
        both.addSuppressed(leak);
        return both;
    }

    @Override
    public boolean supportsParameter(ParameterContext parameter, ExtensionContext context) {
        Class<?> type = parameter.getParameter().getType();
        return type == SceneRunner.class || type == TestEngine.class;
    }

    @Override
    public Object resolveParameter(ParameterContext parameter, ExtensionContext context) {
        SceneRunner runner = Objects.requireNonNull(kept(context).engine, "no engine").scenes();
        return parameter.getParameter().getType() == SceneRunner.class ? runner : runner.engine();
    }
}
