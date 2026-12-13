package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The scripts of the engines of the kit: a state of Lua per engine, closed with it, an error of a script is a problem
class ScriptingKitTest {
    private static final long TIMEOUT_SECONDS = 30;

    private static EngineConfig config() {
        return HeadlessTestEngineTest.config(Paths.get("target", "no-game-folder"));
    }

    private static TestEngine started() {
        return MightyTest.headless(config()).start();
    }

    private static byte[] bytes(String source) {
        return source.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void twoEnginesHaveTwoStatesEachCalledOnItsThread() throws Exception {
        CyclicBarrier together = new CyclicBarrier(2);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            Future<String> a = threads.submit(() -> evalAlongside("A", "B", together));
            Future<String> b = threads.submit(() -> evalAlongside("B", "A", together));

            assertEquals("\"A\"", a.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals("\"B\"", b.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } finally {
            threads.shutdownNow();
        }
    }

    // Writes two globals of the console once both engines run, then reads them once the other engine wrote its own
    private static String evalAlongside(String name, String other, CyclicBarrier together) throws Exception {
        try (TestEngine engine = started()) {
            assertTrue(engine.engine().scripting().available());
            together.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertTrue(engine.execute("lua eval shared = \"" + name + "\"").isSuccess());
            assertTrue(engine.execute("lua eval only" + name + " = 1").isSuccess());
            together.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);

            // What the other engine wrote is not in this state
            CommandResult absent = engine.execute("lua eval only" + other);
            assertFalse(absent.isSuccess(), absent.getMessage());
            assertTrue(absent.getMessage().contains("undeclared global 'only" + other + "'"), absent.getMessage());
            String shared = engine.execute("lua eval shared").getMessage();
            // Closed only once the other engine has read too
            together.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return shared;
        }
    }

    @Test
    void theStateIsClosedWithItsEngine() {
        IScriptService scripts;
        IScriptRef value;
        try (TestEngine engine = started()) {
            scripts = engine.engine().scripting();
            value = scripts.load("scripts/test.lua", bytes("return {}"));
            assertFalse(value.isReleased());
            assertEquals("2", engine.execute("lua eval 1 + 1").getMessage());
        }

        assertTrue(value.isReleased());
        assertThrows(IllegalStateException.class, () -> scripts.eval("1"));
    }

    @Test
    void anErrorOfAScriptFailsTheTestUnlessAnnounced() {
        try (TestEngine engine = started()) {
            IScriptRef script = engine.engine().scripting().load("scripts/test.lua",
                    bytes("local M = {}\nfunction M.run()\n  error(\"boom\")\nend\nreturn M"));
            IScriptFunction run = script.function("run");
            assertNotNull(run);

            // The call answers false, the engine goes on, the error is a problem of the test
            assertFalse(run.invoke());
            AssertionError failure = engine.endTest(false);
            assertNotNull(failure);
            assertTrue(failure.getMessage().contains("1 unexpected error(s)"), failure.getMessage());
            assertTrue(failure.getMessage().contains("scripts/test.lua:3: boom"), failure.getMessage());

            engine.expectProblem(ELogLevel.ERROR, "scripts/test\\.lua:3: boom");
            assertFalse(run.invoke());
            assertNull(engine.endTest(false));

            // The code typed in lua eval answers its error: no problem
            assertFalse(engine.execute("lua eval error(\"typed\")").isSuccess());
            assertNull(engine.endTest(false));
            run.release();
            script.release();
        }
    }
}
