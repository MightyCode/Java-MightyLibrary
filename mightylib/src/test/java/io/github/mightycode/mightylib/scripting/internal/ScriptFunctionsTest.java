package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.ErrorsOf;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Function;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The functions of Java the scripts call (test.<name>) and the functions of the scripts Java calls: each type in
// both directions, what is refused and where the error is raised
class ScriptFunctionsTest {
    private static final ScriptSignature NOTHING = ScriptSignature.of("Nothing");

    private LuaScriptService service;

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

    private void runs(String source) {
        IScriptFunction run = Run(service, source);
        List<LogEntry> errors = ErrorsOf(() -> assertTrue(run.invoke()));
        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void theContractGivesTheMessageOfTheLastFailure() {
        service = ScriptTesting.Open();
        IScriptService contract = service;
        assertNull(contract.lastError(), "nothing failed yet");
        String logged = failure("return { run = function() local none = nil; return none.field end }");
        assertEquals(logged, contract.lastError());
        assertTrue(logged.contains("attempt to index a nil value"), logged);
        // Kept by a call that succeeds
        runs("return { run = function() end }");
        assertEquals(logged, contract.lastError());

        assertNull(new NoScriptService("test").lastError());
    }

    @Test
    void aFunctionOfJavaReadsEachTypeAndReturnsEachType() {
        List<Object> read = new ArrayList<>();
        service = ScriptTesting.OpenWith(Function("all", ScriptSignature.of("Every type")
                        .argument("number", EScriptType.NUMBER).argument("integer", EScriptType.INTEGER)
                        .argument("flag", EScriptType.BOOLEAN).argument("text", EScriptType.STRING)
                        .argument("name", EScriptType.SYMBOL)
                        .returns("number", EScriptType.NUMBER).returns("integer", EScriptType.INTEGER)
                        .returns("flag", EScriptType.BOOLEAN).returns("text", EScriptType.STRING)
                        .returns("name", EScriptType.SYMBOL),
                call -> {
                    read.add(call.number(0));
                    read.add(call.integer(1));
                    read.add(call.bool(2));
                    read.add(call.string(3));
                    read.add(call.service().symbolName(call.symbol(4)));
                    call.result(call.number(0) * 2);
                    call.result(call.integer(1) + 1);
                    call.result(!call.bool(2));
                    call.result(call.string(3) + "!");
                    call.resultSymbol(call.symbol(4));
                }));

        runs("return { run = function()\n"
                + "  local number, integer, flag, text, name = test.all(1.5, 7, true, 'héllo €', 'jump')\n"
                + "  assert(number == 3.0 and math.type(number) == 'float')\n"
                + "  assert(integer == 8 and math.type(integer) == 'integer')\n"
                + "  assert(flag == false)\n"
                + "  assert(text == 'héllo €!')\n"
                + "  assert(name == 'jump')\n"
                + "end }");
        assertEquals(List.of(1.5, 7L, true, "héllo €", "jump"), read);
    }

    @Test
    void aFunctionOfAScriptReceivesEachTypeAndReturnsEachType() {
        service = ScriptTesting.Open();
        IScriptRef script = Load(service, "local M = { kept = { door = 'open' } }\n"
                + "function M.all(number, integer, flag, text, name, value, nothing)\n"
                + "  assert(math.type(number) == 'float' and math.type(integer) == 'integer')\n"
                + "  assert(name == 'jump' and value == M.kept and nothing == nil)\n"
                + "  return number * 2, integer + 1, not flag, text .. '!', value, M.all\n"
                + "end\nreturn M");
        IScriptFunction all = script.function("all");
        IScriptRef kept = keptOf(script);

        IScriptCall call = all.call().arg(1.5).arg(7L).arg(true).arg("héllo €").argSymbol(service.symbol("jump"))
                .arg(kept).argNone();
        assertTrue(call.invoke(7));
        assertEquals(3.0, call.number(0));
        assertEquals(8L, call.integer(1));
        assertFalse(call.bool(2));
        assertEquals("héllo €!", call.string(3));
        IScriptRef table = call.ref(4);
        assertNotNull(table);
        assertFalse(table instanceof IScriptFunction);
        assertInstanceOf(IScriptFunction.class, call.ref(5));
        assertTrue(call.isNone(6), "a result the function does not return is nil");
        assertNull(call.ref(6));
        assertNull(call.string(6));
        // Read as another type: the neutral value, never an exception
        assertEquals(0.0, call.number(2));
        assertEquals(3L, call.integer(0), "a float without fractional part");
        assertEquals(0L, call.integer(3), "a text");
        assertFalse(call.bool(0), "strictly a boolean");
        assertThrows(IndexOutOfBoundsException.class, () -> call.number(7));
    }

    // The table at the field "kept" of the value of a script, through a function of the script
    private IScriptRef keptOf(IScriptRef script) {
        IScriptRef getter = Load(service, "return { get = function(script) return script.kept end }");
        IScriptCall call = getter.function("get").call().arg(script);
        assertTrue(call.invoke(1));
        return call.ref(0);
    }

    @Test
    void aRefusedTypeNamesTheFunctionTheArgumentBothTypesAndTheLineOfTheScript() {
        service = ScriptTesting.OpenWith(Function("play", ScriptSignature.of("Plays a sound")
                .argument("name", EScriptType.SYMBOL).optional("volume", EScriptType.NUMBER)
                .optional("loop", EScriptType.BOOLEAN).optional("label", EScriptType.STRING), call -> {}));

        String message = failure("return { run = function()\n  local volume = 'loud'\n"
                + "  test.play('door', volume)\nend }");
        assertTrue(message.startsWith("scripts/test.lua:3: test.play: argument 2 (volume): number or nil expected, "
                + "got string\nstack traceback:"), message);

        assertTrue(failure("return { run = function()\n  test.play()\nend }").startsWith(
                "scripts/test.lua:2: test.play: argument 1 (name): string expected, got nil"));
        assertTrue(failure("return { run = function()\n  test.play(12)\nend }").startsWith(
                "scripts/test.lua:2: test.play: argument 1 (name): string expected, got number"));
        // No truth of Lua for a boolean
        assertTrue(failure("return { run = function()\n  test.play('door', 1, 1)\nend }").startsWith(
                "scripts/test.lua:2: test.play: argument 3 (loop): boolean or nil expected, got number"));
        // No number silently written as a text
        assertTrue(failure("return { run = function()\n  test.play('door', 1, true, 5)\nend }").startsWith(
                "scripts/test.lua:2: test.play: argument 4 (label): string or nil expected, got number"));
    }

    @Test
    void anIntegerRefusesAFractionAndAnIntItsRange() {
        List<Long> read = new ArrayList<>();
        service = ScriptTesting.OpenWith(
                Function("count", NOTHING.argument("count", EScriptType.INTEGER), call -> read.add(call.integer(0))),
                Function("small", NOTHING.argument("count", EScriptType.INTEGER),
                        call -> read.add((long) call.intValue(0))),
                Function("half", NOTHING.argument("value", EScriptType.NUMBER),
                        call -> read.add((long) (call.number(0) * 2))));

        // A float without fractional part is the integer; an integer is a number
        runs("return { run = function()\n  test.count(3.0)\n  test.count(-4)\n  test.small(2147483647)\n"
                + "  test.count(1 << 40)\n  test.half(21)\nend }");
        assertEquals(List.of(3L, -4L, 2147483647L, 1L << 40, 42L), read);

        assertTrue(failure("return { run = function()\n  test.count(2.5)\nend }").startsWith(
                "scripts/test.lua:2: test.count: argument 1 (count): integer expected, got 2.5"));
        assertTrue(failure("return { run = function()\n  test.count(1 / 0)\nend }").startsWith(
                "scripts/test.lua:2: test.count: argument 1 (count): integer expected, got inf"));
        assertTrue(failure("return { run = function()\n  test.count('3')\nend }").startsWith(
                "scripts/test.lua:2: test.count: argument 1 (count): integer expected, got string"));
        assertTrue(failure("return { run = function()\n\n  test.small(2147483648)\nend }").startsWith(
                "scripts/test.lua:3: test.small: argument 1 (count): 2147483648 is outside of the range of an int"));
    }

    @Test
    void anOptionalArgumentMayBeLeftOutOrNil() {
        List<String> read = new ArrayList<>();
        service = ScriptTesting.OpenWith(Function("options", NOTHING.argument("id", EScriptType.INTEGER)
                .optional("volume", EScriptType.NUMBER).optional("count", EScriptType.INTEGER)
                .optional("loop", EScriptType.BOOLEAN).optional("label", EScriptType.STRING)
                .optional("name", EScriptType.SYMBOL), call -> read.add(call.has(1) + " " + call.number(1, 0.5)
                + " " + call.intValue(2, 9) + " " + call.bool(3, true) + " " + call.string(4) + " " + call.symbol(5)
                + " " + call.has(5))));

        runs("return { run = function()\n  test.options(1)\n  test.options(1, nil, nil, nil, nil, nil)\n"
                + "  test.options(1, 2, 3.0, false, 'x', 'jump')\n  test.options(1, nil, 4)\nend }");
        int jump = service.symbol("jump");
        assertEquals(List.of("false 0.5 9 true null 0 false", "false 0.5 9 true null 0 false",
                "true 2.0 3 false x " + jump + " true", "false 0.5 4 true null 0 false"), read);
    }

    @Test
    void severalResultsAndOptionalOnes() {
        service = ScriptTesting.OpenWith(
                Function("position", NOTHING.returns("x", EScriptType.NUMBER).returns("y", EScriptType.NUMBER),
                        call -> {
                            call.result(3.5);
                            call.result(-2.0);
                        }),
                Function("holder", NOTHING.argument("held", EScriptType.BOOLEAN)
                                .returnsOptional("name", EScriptType.STRING).returnsOptional("slot", EScriptType.INTEGER),
                        call -> {
                            if (call.bool(0)) {
                                call.result("ada");
                                call.result(2L);
                            } else {
                                call.result(null);
                            }
                        }),
                // An integer given to a result declared as a number
                Function("ticks", NOTHING.returns("ticks", EScriptType.NUMBER), call -> call.result(60L)));

        runs("return { run = function()\n"
                + "  local x, y, more = test.position()\n  assert(x == 3.5 and y == -2.0 and more == nil)\n"
                + "  local name, slot = test.holder(true)\n  assert(name == 'ada' and slot == 2)\n"
                + "  assert(select('#', test.holder(false)) == 1 and test.holder(false) == nil)\n"
                + "  assert(test.ticks() == 60)\n"
                + "end }");
    }

    @Test
    void aNameIsTheSameIntegerEachTimeAndJavaFindsItBack() {
        List<Integer> read = new ArrayList<>();
        service = ScriptTesting.OpenWith(
                Function("play", NOTHING.argument("name", EScriptType.SYMBOL), call -> read.add(call.symbol(0))),
                Function("current", NOTHING.returns("name", EScriptType.SYMBOL),
                        call -> call.resultSymbol(call.service().symbol("walk"))));
        int walk = service.symbol("walk");
        assertEquals(walk, service.symbol("walk"));
        assertEquals("walk", service.symbolName(walk));
        assertTrue(walk > 0, "0 is no name");

        runs("return { run = function()\n  test.play('jump')\n  test.play('walk')\n  test.play('ju' .. 'mp')\n"
                + "  assert(test.current() == 'walk')\nend }");
        int jump = service.symbol("jump");
        assertEquals(List.of(jump, walk, jump), read);
        assertEquals("jump", service.symbolName(jump));
        assertThrows(IllegalArgumentException.class, () -> service.symbolName(0));
        assertThrows(IllegalArgumentException.class, () -> service.symbolName(jump + walk + 1));

        // Java gives a name to a script as a string
        IScriptRef script = Load(service, "return { is = function(name) return name == 'jump' end }");
        IScriptCall call = script.function("is").call().argSymbol(jump);
        assertTrue(call.invoke(1));
        assertTrue(call.bool(0));
    }

    @Test
    void aScriptExceptionIsAnErrorAtTheLineOfTheCaller() {
        service = ScriptTesting.OpenWith(Function("play", NOTHING.argument("name", EScriptType.STRING), call -> {
            throw new ScriptException("test.play: no sound is named '" + call.string(0) + "'");
        }));

        IScriptFunction run = Run(service, "return { run = function()\n  local name = 'dor'\n"
                + "  test.play(name)\nend }");
        List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
        assertEquals(1, errors.size(), errors.toString());
        assertTrue(errors.get(0).message().startsWith("scripts/test.lua:3: test.play: no sound is named 'dor'\n"
                + "stack traceback:"), errors.get(0).message());
        assertNull(errors.get(0).error(), "an error of the script: no Java stack");

        // The script may catch it, as any error
        runs("return { run = function()\n  local ok, message = pcall(test.play, 'dor')\n"
                + "  assert(not ok and message:find(\"no sound is named 'dor'\", 1, true))\nend }");
    }

    @Test
    void anotherExceptionIsABugLoggedWithItsJavaStackAndStopsTheScript() {
        List<String> after = new ArrayList<>();
        service = ScriptTesting.OpenWith(
                Function("broken", NOTHING, call -> {
                    throw new IllegalArgumentException("no such door");
                }),
                Function("after", NOTHING, call -> after.add("reached")));

        IScriptFunction run = Run(service, "return { run = function()\n  test.broken()\n  test.after()\nend }");
        List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
        assertEquals(2, errors.size(), errors.toString());
        assertEquals("The function test.broken of the scripts failed", errors.get(0).message());
        assertInstanceOf(IllegalArgumentException.class, errors.get(0).error());
        assertTrue(errors.get(1).message().startsWith("scripts/test.lua:2: test.broken: internal error of the engine "
                + "(java.lang.IllegalArgumentException: no such door)\nstack traceback:"), errors.get(1).message());
        assertTrue(after.isEmpty(), "the script stopped at the failed call");

        // The service still runs
        runs("return { run = function()\n  test.after()\nend }");
        assertEquals(List.of("reached"), after);
    }

    @Test
    void aFunctionThatBreaksItsSignatureIsABug() {
        service = ScriptTesting.OpenWith(
                Function("wrongRead", NOTHING.argument("name", EScriptType.STRING), call -> call.number(0)),
                Function("noSuchArgument", NOTHING, call -> call.has(0)),
                Function("wrongResult", NOTHING.returns("x", EScriptType.NUMBER), call -> call.result("three")),
                Function("tooMany", NOTHING.returns("x", EScriptType.NUMBER), call -> {
                    call.result(1.0);
                    call.result(2.0);
                }),
                Function("tooFew", NOTHING.returns("x", EScriptType.NUMBER), call -> {}),
                Function("leftOut", NOTHING.returns("x", EScriptType.NUMBER), IHostCall::resultNone));

        for (String name : new String[]{"wrongRead", "noSuchArgument", "wrongResult", "tooMany", "tooFew",
                "leftOut"}) {
            IScriptFunction run = Run(service, "return { run = function()\n  test." + name + "('x')\nend }");
            List<LogEntry> errors = ErrorsOf(() -> assertFalse(run.invoke()));
            assertEquals(2, errors.size(), name + ": " + errors);
            assertInstanceOf(IllegalStateException.class, errors.get(0).error(), name);
            assertTrue(errors.get(0).error().getMessage().contains("test." + name),
                    errors.get(0).error().getMessage());
            assertTrue(errors.get(1).message().startsWith("scripts/test.lua:2: test." + name
                    + ": internal error of the engine"), errors.get(1).message());
        }
    }

    @Test
    void theArgumentsOfACallAreValidDuringTheCallOnly() {
        IHostCall[] kept = new IHostCall[1];
        service = ScriptTesting.OpenWith(Function("keep", NOTHING.argument("x", EScriptType.NUMBER),
                call -> kept[0] = call));
        runs("return { run = function()\n  test.keep(1)\nend }");
        assertThrows(IllegalStateException.class, () -> kept[0].number(0));
        assertThrows(IllegalStateException.class, () -> kept[0].result(1.0));
    }

    @Test
    void aCallNestedInAFunctionOfJavaCalledByAScript() {
        // Java -> run -> test.twice (Java) -> double (Lua) -> test.add (Java) -> ... each level with its own frames
        IScriptFunction[] doubler = new IScriptFunction[1];
        List<String> trace = new ArrayList<>();
        service = ScriptTesting.OpenWith(
                Function("add", NOTHING.argument("a", EScriptType.NUMBER).argument("b", EScriptType.NUMBER)
                        .returns("sum", EScriptType.NUMBER), call -> call.result(call.number(0) + call.number(1))),
                Function("twice", NOTHING.argument("value", EScriptType.NUMBER).argument("label", EScriptType.STRING)
                        .returns("first", EScriptType.NUMBER).returns("second", EScriptType.NUMBER), call -> {
                    IScriptCall first = doubler[0].call().arg(call.number(0));
                    assertTrue(first.invoke(1));
                    double doubled = first.number(0);
                    // A second call of the same level, the results of the first one read before
                    IScriptCall second = doubler[0].call().arg(doubled);
                    assertTrue(second.invoke(1));
                    // The arguments of the function of Java are still there after the calls it made
                    trace.add(call.string(1) + " " + call.number(0));
                    call.result(doubled);
                    call.result(second.number(0));
                }));
        IScriptRef script = Load(service, "local M = {}\n"
                + "function M.double(value) return test.add(value, value) end\n"
                + "function M.run(value) local a, b = test.twice(value, 'label') return a, b, test.add(a, b) end\n"
                + "return M");
        doubler[0] = script.function("double");

        IScriptCall call = script.function("run").call().arg(5.0);
        assertTrue(call.invoke(3));
        assertEquals(10.0, call.number(0));
        assertEquals(20.0, call.number(1));
        assertEquals(30.0, call.number(2));
        assertEquals(List.of("label 5.0"), trace);
    }

    @Test
    void aCallKeepsMoreResultsThanTheStackHoldsUnasked() {
        service = ScriptTesting.Open();
        int kept = 200;
        IScriptFunction many = Run(service, "return { run = function(first)\n"
                + "  local values = {}\n  for index = 1, " + kept + " do values[index] = first + index end\n"
                + "  return table.unpack(values)\nend }");

        IScriptCall call = many.call().arg(10L);
        assertTrue(call.invoke(kept));
        assertEquals(11, call.integer(0));
        assertEquals(10 + kept, call.integer(kept - 1));
        // The level is clean for the next call
        IScriptCall next = many.call().arg(0L);
        assertTrue(next.invoke(1));
        assertEquals(1, next.integer(0));
    }

    @Test
    void anErrorInANestedCallIsLoggedOnceAndTheOuterScriptContinues() {
        IScriptFunction[] inner = new IScriptFunction[1];
        boolean[] innerResult = {true};
        service = ScriptTesting.OpenWith(Function("callInner", NOTHING.returns("ok", EScriptType.BOOLEAN), call -> {
            innerResult[0] = inner[0].call().arg(1.0).invoke(1);
            call.result(innerResult[0]);
        }));
        IScriptRef script = Load(service, "local M = {}\nfunction M.inner() error('inner broke') end\n"
                + "function M.run() return test.callInner() end\nreturn M");
        inner[0] = script.function("inner");

        IScriptCall call = script.function("run").call();
        List<LogEntry> errors = ErrorsOf(() -> assertTrue(call.invoke(1)));
        assertEquals(1, errors.size(), errors.toString());
        assertTrue(errors.get(0).message().startsWith("scripts/test.lua:2: inner broke"), errors.get(0).message());
        assertFalse(innerResult[0]);
        assertFalse(call.bool(0));
    }

    @Test
    void theResultsOfACallLastUntilTheNextUseOfTheService() {
        service = ScriptTesting.Open();
        IScriptRef script = Load(service, "return { one = function() return 1 end, two = function() return 2 end }");
        IScriptFunction one = script.function("one");
        IScriptFunction two = script.function("two");

        IScriptCall first = one.call();
        assertTrue(first.invoke(1));
        assertEquals(1.0, first.number(0));
        assertEquals(1.0, first.number(0), "read as often as wanted");

        // The frame of the level is reused: the next call ends this one
        IScriptCall second = two.call();
        assertTrue(second.invoke(1));
        assertEquals(2.0, second.number(0));

        // Any other use of the service ends the call too
        assertEquals("3", service.eval("1 + 2"));
        assertThrows(IllegalStateException.class, () -> second.number(0));

        // A call is invoked once, and built before any other use
        IScriptCall built = one.call();
        assertTrue(built.invoke());
        assertThrows(IllegalStateException.class, built::invoke);
        assertThrows(IllegalStateException.class, () -> built.arg(1.0));
        assertThrows(IndexOutOfBoundsException.class, () -> built.number(0), "no result was kept");
        IScriptCall interrupted = one.call().arg(1.0);
        service.eval("1");
        assertThrows(IllegalStateException.class, () -> interrupted.arg(2.0));
        assertThrows(IllegalStateException.class, interrupted::invoke);

        // The service is as before
        IScriptCall again = two.call();
        assertTrue(again.invoke(1));
        assertEquals(2.0, again.number(0));
    }

    @Test
    void aCallThatFailsHasNoResultAndAReleasedFunctionIsAnError() {
        service = ScriptTesting.Open();
        IScriptRef script = Load(service, "return { fail = function() error('broke') end, fine = function() end }");
        IScriptFunction fail = script.function("fail");
        IScriptFunction fine = script.function("fine");

        IScriptCall call = fail.call().arg(1.0);
        assertEquals(1, ErrorsOf(() -> assertFalse(call.invoke(2))).size());
        assertThrows(IllegalStateException.class, () -> call.number(0));

        fine.release();
        List<LogEntry> errors = ErrorsOf(() -> assertFalse(fine.call().arg(1.0).arg("x").invoke(1)));
        assertEquals(1, errors.size());
        assertEquals("A released script function is called", errors.get(0).message());
        assertEquals("A released script function is called", service.lastError(), "the reason for the caller");

        IScriptRef other = Load(service, "return {}");
        other.release();
        assertThrows(IllegalArgumentException.class, () -> fail.call().arg(other));
        LuaScriptService second = ScriptTesting.Open();
        try {
            IScriptRef foreign = Load(second, "return {}");
            assertThrows(IllegalArgumentException.class, () -> fail.call().arg(foreign));
        } finally {
            second.terminate();
        }
    }

    @Test
    void aReferenceReadFromAResultIsReleasedByItsReader() {
        service = ScriptTesting.Open();
        IScriptRef script = Load(service, "return { make = function() return { hit = function() return 7 end } end }");
        IScriptFunction make = script.function("make");
        int before = service.liveReferences();

        IScriptCall call = make.call();
        assertTrue(call.invoke(1));
        IScriptRef made = call.ref(0);
        assertEquals(before + 1, service.liveReferences());
        IScriptFunction hit = made.function("hit");
        IScriptCall hitCall = hit.call();
        assertTrue(hitCall.invoke(1));
        assertEquals(7L, hitCall.integer(0));
        hit.release();
        made.release();
        assertEquals(before, service.liveReferences());
    }

    @Test
    void moreArgumentsAndResultsThanTheStackOfLuaGuarantees() {
        ScriptSignature signature = NOTHING;
        for (int index = 0; index < 40; ++index)
            signature = signature.argument("a" + index, EScriptType.INTEGER).returns("r" + index, EScriptType.INTEGER);
        service = ScriptTesting.OpenWith(Function("many", signature, call -> {
            for (int index = 0; index < 40; ++index)
                call.result(call.integer(index) + 1);
        }));
        IScriptRef script = Load(service, "return { sum = function(...)\n  local total = 0\n"
                + "  for _, value in ipairs({ test.many(...) }) do total = total + value end\n"
                + "  return total, ...\nend }");

        IScriptCall call = script.function("sum").call();
        for (int index = 0; index < 40; ++index)
            call.arg(index);
        assertTrue(call.invoke(41));
        assertEquals(40 * 39 / 2 + 40, call.integer(0));
        assertEquals(39L, call.integer(40));
    }

    @Test
    void aModuleIsAReadOnlyTableOfTheScripts() {
        service = ScriptTesting.Open(new HostModule("empty", "game", List.of()),
                new HostModule("sound", "game", List.of(new HostFunction("sound", "play", NOTHING, call -> {}, "game"))));
        assertEquals(2, service.modules().size());

        runs("return { run = function()\n  sound.play()\n  assert(empty.anything == nil)\n"
                + "  local names = {}\n  for name in pairs(sound) do names[#names + 1] = name end\n"
                + "  assert(#names == 1 and names[1] == 'play')\nend }");
        assertTrue(failure("return { run = function()\n  sound.play = nil\nend }").startsWith(
                "scripts/test.lua:2: sound is read-only: 'play' cannot be set"));
        assertTrue(failure("return { run = function()\n  rawset(sound, 'play', nil)\nend }").startsWith(
                "scripts/test.lua:2: this table is read-only"));
        assertTrue(failure("return { run = function()\n  sound = {}\nend }").startsWith(
                "scripts/test.lua:2: assignment to the global 'sound'"));
        assertTrue(failure("return { run = function()\n  sound.stop()\nend }").startsWith(
                "scripts/test.lua:2: attempt to call a nil value (field 'stop')"));
    }
}
