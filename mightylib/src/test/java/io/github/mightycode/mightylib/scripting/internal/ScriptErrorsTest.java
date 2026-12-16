package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Bytes;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.ErrorsOf;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The errors of a script: a message with its file and line, never an exception that stops the game
class ScriptErrorsTest {
    private LuaScriptService service;

    @BeforeEach
    void open() {
        service = ScriptTesting.Open();
    }

    @AfterEach
    void close() {
        service.terminate();
    }

    @Test
    void aSyntaxErrorNamesItsFileAndLine() {
        ScriptException error = assertThrows(ScriptException.class,
                () -> service.load("scripts/mechanisms/lever.lua", Bytes("local lever = {}\nlever.on = = true\n")));
        assertTrue(error.getMessage().startsWith("scripts/mechanisms/lever.lua:2:"), error.getMessage());
        // The compiler has no stack to show
        assertFalse(error.getMessage().contains("stack traceback"), error.getMessage());
        assertEquals(0, service.liveReferences());
    }

    // Known, not fixed: Lua shortens the name of a file above 59 characters in its messages (LUA_IDSIZE, compiled in
    // the native library), "...uary/mechanisms/doors/great_door_of_the_vision_stone.lua:2:"
    @Disabled("Lua shortens a path above 59 characters at its start (LUA_IDSIZE of the native library)")
    @Test
    void anErrorNamesTheWholePathOfADeepFile() {
        String file = "scripts/world/sanctuary/mechanisms/doors/great_door_of_the_vision_stone.lua";
        ScriptException error = assertThrows(ScriptException.class,
                () -> service.load(file, Bytes("local door = {}\ndoor.open = = true\n")));
        assertTrue(error.getMessage().startsWith(file + ":2:"), error.getMessage());
    }

    @Test
    void anErrorWhileTheFileRunsHasItsLineAndStack() {
        ScriptException error = assertThrows(ScriptException.class, () -> service.load("scripts/door.lua",
                Bytes("local function open(door)\n  return door.height + 1\nend\nlocal height = open(nil)\nreturn height\n")));
        assertTrue(error.getMessage().startsWith("scripts/door.lua:2: attempt to index a nil value"),
                error.getMessage());
        assertTrue(error.getMessage().contains("stack traceback:"), error.getMessage());
        assertTrue(error.getMessage().contains("scripts/door.lua:4:"), error.getMessage());
    }

    @Test
    void aCallThatFailsReturnsFalseAndTheNextOneRuns() {
        IScriptRef script = Load(service, "local M = {}\nlocal function deep()\n  error('lever stuck')\nend\n"
                + "function M.run()\n  deep()\nend\nfunction M.fine() end\nreturn M");
        IScriptFunction run = script.function("run");
        IScriptFunction fine = script.function("fine");

        List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
        assertEquals(1, errors.size());
        String message = errors.get(0).message();
        assertTrue(message.startsWith("scripts/test.lua:3: lever stuck\nstack traceback:"), message);
        assertTrue(message.contains("scripts/test.lua:6:"), message);
        assertNull(errors.get(0).error(), "the stack is the one of the script");

        // The state is intact: the same function fails again, another one runs
        assertTrue(ErrorsOf(() -> assertTrue(fine.invoke())).isEmpty());
        assertEquals(1, ErrorsOf(() -> assertFalse(run.invoke())).size());
        assertEquals("2", service.eval("1 + 1"));
    }

    @Test
    void anErrorValueThatIsNotAStringIsDescribed() {
        IScriptFunction table = Run(service, "return { run = function() error({ code = 3 }) end }");
        List<LogEntry> errors = ErrorsOf(table::invoke);
        assertTrue(errors.get(0).message().startsWith("(error object is a table value)"), errors.get(0).message());

        IScriptFunction described = Run(service, "return { run = function() "
                + "error(setmetatable({}, { __tostring = function() return 'door jammed' end })) end }");
        errors = ErrorsOf(described::invoke);
        assertTrue(errors.get(0).message().startsWith("door jammed"), errors.get(0).message());
    }

    @Test
    void aFunctionThatIsNotDefinedIsNull() {
        IScriptRef script = Load(service, "return { update = function() end, speed = 3 }");
        assertNull(script.function("draw"));
        assertNull(script.function("speed"), "a number is not a function");
        assertNull(Load(service, "return 3").function("update"), "a number has no field");
        assertNull(Load(service, "local a = 1").function("update"), "a file that returns nothing");
    }

    @Test
    void theHandlesAreCountedUntilReleased() {
        IScriptRef script = Load(service, "return { run = function() end }");
        IScriptFunction run = script.function("run");
        assertEquals(2, service.liveReferences());

        run.release();
        run.release();
        assertTrue(run.isReleased());
        assertEquals(1, service.liveReferences());
        assertEquals(1, ErrorsOf(() -> assertFalse(run.invoke())).size());

        script.release();
        assertEquals(0, service.liveReferences());
        assertThrows(IllegalStateException.class, () -> script.function("run"));
    }

    @Test
    void anotherThreadIsRefused() throws InterruptedException {
        IScriptFunction run = Run(service, "return { run = function() end }");
        for (Runnable use : new Runnable[]{() -> service.eval("1"), () -> Load(service, "return 1"), run::invoke,
                run::release, service::memoryBytes, service::terminate}) {
            AtomicReference<Throwable> thrown = new AtomicReference<>();
            Thread other = new Thread(() -> {
                try {
                    use.run();
                } catch (Throwable e) {
                    thrown.set(e);
                }
            }, "not-the-main-thread");
            other.start();
            other.join(10_000);
            assertInstanceOf(IllegalStateException.class, thrown.get());
            assertTrue(thrown.get().getMessage().contains("not-the-main-thread"), thrown.get().getMessage());
        }
        assertTrue(run.invoke());
    }

    @Test
    void aClosedServiceRunsNothing() {
        IScriptFunction run = Run(service, "return { run = function() end }");
        service.terminate();

        assertTrue(run.isReleased());
        assertEquals(1, ErrorsOf(() -> assertFalse(run.invoke())).size());
        assertThrows(IllegalStateException.class, () -> service.eval("1"));
        assertThrows(IllegalStateException.class, () -> Load(service, "return 1"));
        // Releasing after the end is harmless, closing twice too
        run.release();
        service.terminate();
    }
}
