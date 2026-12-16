package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.regex.Pattern;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Bytes;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.ErrorsOf;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Function;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The budget of instructions of a call: a script that never ends is stopped, whatever it does to stay
@ExtendWith(BareEngineExtension.class)
class ScriptBudgetTest {
    private static final int BUDGET = 10_000;
    private static final String TOO_LONG = "script ran too long (budget of 10000 instructions, scripting.budget)";

    private LuaScriptService service;

    private void open(HostFunction... functions) {
        service = ScriptTesting.OpenWith(functions);
        service.budgetTweak().set(BUDGET);
    }

    @AfterEach
    void close() {
        if (service != null)
            service.terminate();
    }

    // The message of the only error logged by a call of "run" that fails
    private String failure(String source) {
        IScriptFunction run = Run(service, source);
        List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0).message();
    }

    @Test
    void aScriptThatNeverEndsIsStoppedAtItsLine() {
        open();
        String message = failure("return { run = function()\n  local count = 0\n  while true do\n"
                + "    count = count + 1\n  end\nend }");
        assertTrue(message.matches("(?s)scripts/test\\.lua:[34]: " + Pattern.quote(TOO_LONG)
                + "\nstack traceback:.*"), message);

        // The next call has its own budget
        IScriptFunction fine = Run(service, "return { run = function() local x = 0 for i = 1, 100 do x = x + i end "
                + "end }");
        assertTrue(ErrorsOf(() -> assertTrue(fine.invoke())).isEmpty());
    }

    @Test
    void noPcallOfTheScriptCatchesIt() {
        open();
        String loop = "local function loop() while true do end end\n";
        assertTrue(failure(loop + "return { run = function()\n  pcall(loop)\nend }").contains(TOO_LONG));
        assertTrue(failure(loop + "return { run = function()\n  while true do pcall(loop) end\nend }")
                .contains(TOO_LONG));
        assertTrue(failure(loop + "return { run = function()\n"
                + "  xpcall(loop, function(message) return 'swallowed' end)\nend }").contains(TOO_LONG));
        // Nor a pcall inside a pcall, nor one that calls pcall itself
        assertTrue(failure(loop + "return { run = function()\n"
                + "  pcall(pcall, function() pcall(loop) end)\nend }").contains(TOO_LONG));

        // Every other error is caught as before, with every value pcall returns
        IScriptRef script = Load(service, "return { run = function()\n"
                + "  local ok, message = pcall(error, 'broke', 0)\n"
                + "  local fine, a, b = pcall(function(x) return x, x + 1 end, 1)\n"
                + "  local handled, text = xpcall(function() error('deep', 0) end, function(m) return m .. '!' end)\n"
                + "  local passed, sum = xpcall(function(x, y) return x + y end, print, 2, 3)\n"
                + "  return ok, message, fine and a == 1 and b == 2, handled, text, passed and sum == 5\n"
                + "end }");
        IScriptCall call = script.function("run").call();
        assertTrue(call.invoke(6));
        assertFalse(call.bool(0));
        assertEquals("broke", call.string(1));
        assertTrue(call.bool(2));
        assertFalse(call.bool(3));
        assertEquals("deep!", call.string(4));
        assertTrue(call.bool(5));
    }

    @Test
    void anErrorValueThatNeverEndsItsTextIsStoppedToo() {
        open();
        String message = failure("return { run = function()\n"
                + "  error(setmetatable({}, { __tostring = function() while true do end end }))\nend }");
        assertTrue(message.contains(TOO_LONG), message);
    }

    @Test
    void aThousandShortCallsDoNotAddUp() {
        open();
        IScriptFunction step = Run(service, "return { run = function()\n"
                + "  local sum = 0\n  for index = 1, 500 do sum = sum + index end\n  return sum\nend }");
        List<LogEntry> errors = ErrorsOf(() -> {
            for (int index = 0; index < 1000; ++index)
                assertTrue(step.invoke());
        });
        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void aNestedCallKeepsTheBudgetOfTheCallItStartedFrom() {
        IScriptFunction[] inner = new IScriptFunction[1];
        int[] calls = new int[1];
        open(Function("inner", ScriptSignature.of("Calls the script").returns("ok", EScriptType.BOOLEAN), call -> {
            ++calls[0];
            call.result(inner[0].invoke());
        }));
        // Each inner call is far below the budget; a hundred of them are not
        IScriptRef script = Load(service, "local M = {}\n"
                + "function M.inner() local sum = 0 for index = 1, 1000 do sum = sum + index end end\n"
                + "function M.run() for _ = 1, 100 do test.inner() end end\nreturn M");
        inner[0] = script.function("inner");
        IScriptFunction run = script.function("run");

        List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
        assertFalse(errors.isEmpty());
        for (LogEntry error : errors)
            assertTrue(error.message().contains(TOO_LONG), error.message());
        assertTrue(calls[0] > 1 && calls[0] < 100, calls[0] + " inner calls before the budget of the outer one");

        // From Java, each of these calls has its own budget
        List<LogEntry> separate = ErrorsOf(() -> {
            for (int index = 0; index < 100; ++index)
                assertTrue(inner[0].invoke());
        });
        assertTrue(separate.isEmpty(), separate.toString());
    }

    @Test
    void theTweakIsTakenAtTheNextCall() {
        service = ScriptTesting.Open();
        Tweak<?> budget = Tweaks.find("scripting.budget");
        assertNotNull(budget, "the budget is a tweakable value of the group scripting");
        assertEquals(String.valueOf(LuaScriptService.DEFAULT_BUDGET), budget.defaultText());
        IScriptFunction work = Run(service, "return { run = function()\n"
                + "  local sum = 0\n  for index = 1, 50000 do sum = sum + index end\nend }");

        assertTrue(ErrorsOf(() -> assertTrue(work.invoke())).isEmpty(), "far below the default budget");
        budget.setText("10000");
        List<LogEntry> errors = ErrorsOf(() -> assertFalse(work.invoke()));
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).message().contains(TOO_LONG), errors.get(0).message());
        // 0: no limit
        budget.setText("0");
        assertTrue(ErrorsOf(() -> assertTrue(work.invoke())).isEmpty());
        budget.setText("10000");
        assertEquals(1, ErrorsOf(() -> assertFalse(work.invoke())).size());
        budget.reset();
        assertTrue(ErrorsOf(() -> assertTrue(work.invoke())).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> budget.setText("-5"));

        // The group ends with the service
        service.terminate();
        assertNull(Tweaks.find("scripting.budget"));
    }

    @Test
    void aFileThatNeverEndsFailsToLoadAndSoDoesCodeTyped() {
        open();
        ScriptException load = assertThrows(ScriptException.class,
                () -> service.load("scripts/loop.lua", Bytes("local x = 0\nwhile true do x = x + 1 end\n")));
        assertTrue(load.getMessage().startsWith("scripts/loop.lua:2: " + TOO_LONG), load.getMessage());
        assertEquals(0, service.liveReferences());

        ScriptException eval = assertThrows(ScriptException.class, () -> service.eval("while true do end"));
        assertTrue(eval.getMessage().contains(TOO_LONG), eval.getMessage());
        assertEquals("3", service.eval("1 + 2"));
    }
}
