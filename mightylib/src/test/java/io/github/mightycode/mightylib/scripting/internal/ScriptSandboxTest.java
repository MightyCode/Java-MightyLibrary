package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Bytes;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.LogOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// What a script sees and what it cannot reach
class ScriptSandboxTest {
    private LuaScriptService service;

    @BeforeEach
    void open() {
        service = ScriptTesting.Open();
    }

    @AfterEach
    void close() {
        service.terminate();
    }

    private String refusal(String source) {
        return assertThrows(ScriptException.class, () -> Load(service, source)).getMessage();
    }

    @Test
    void whatReachesJavaFilesOrCodeIsNotVisible() {
        for (String name : new String[]{"java", "io", "os", "package", "debug", "load", "loadstring", "loadfile",
                "dofile", "collectgarbage", "coroutine", "_G"}) {
            String message = refusal("local value = " + name + "\nreturn value");
            assertTrue(message.startsWith("scripts/test.lua:1: undeclared global '" + name + "'"), message);
        }
        assertEquals("true", service.eval("string.dump == nil"));
    }

    @Test
    void theBaseFunctionsAndLibrariesAreVisible() {
        for (String name : new String[]{"assert", "error", "ipairs", "pairs", "next", "select", "tonumber",
                "tostring", "type", "rawequal", "rawget", "rawset", "rawlen", "setmetatable", "getmetatable", "pcall",
                "xpcall", "print"})
            assertEquals("\"function\"", service.eval("type(" + name + ")"), name);
        for (String name : new String[]{"math", "string", "table", "utf8"})
            assertEquals("\"table\"", service.eval("type(" + name + ")"), name);

        assertEquals("3, \"AB\", \"a-b\", 2", service.eval(
                "math.floor(3.7), string.upper('ab'), table.concat({'a', 'b'}, '-'), utf8.len('hé')"));
        assertEquals("\"XX\"", service.eval("('x'):rep(2):upper()"));
    }

    @Test
    void aGlobalReadOrWrittenIsRefusedWithItsNameAndLine() {
        String written = refusal("local speed = 2\nsped = 3\nreturn speed");
        assertTrue(written.startsWith("scripts/test.lua:2: assignment to the global 'sped'"), written);

        String read = refusal("local speed = 2\n\nreturn sped");
        assertTrue(read.startsWith("scripts/test.lua:3: undeclared global 'sped'"), read);

        // Inside a function: refused when it runs, at its line
        IScriptRef script = Load(service, "local M = {}\nfunction M.run()\n  count = 1\nend\nreturn M");
        List<LogEntry> log = LogOf(() -> script.function("run").invoke());
        assertEquals(1, log.size());
        assertTrue(log.get(0).message().startsWith("scripts/test.lua:3: assignment to the global 'count'"),
                log.get(0).message());
    }

    @Test
    void requireAsksTheValueOfAnotherScriptToWhoAnswersIt() {
        // Nobody answers: the service of a test, without resources
        String none = refusal("local a = 1\nlocal effect = require(\"common/effect\")\nreturn effect");
        assertTrue(none.startsWith("scripts/test.lua:2: require(\"common/effect\"): no script can be required here"),
                none);

        IScriptRef effect = Load(service, "return {name = \"effect\"}");
        service.setRequire(name -> {
            if (name.equals("nothing"))
                return null;
            if (!name.equals("common/effect"))
                throw new ScriptException("require(\"" + name + "\"): unknown");
            return effect;
        });
        IScriptRef script = Load(service, "local effect = require(\"common/effect\")\n"
                + "local M = {}\nfunction M.run() return effect.name, require(\"nothing\") == nil end\nreturn M");
        IScriptCall call = script.function("run").call();
        assertTrue(call.invoke(2));
        assertEquals("effect", call.string(0));
        assertTrue(call.bool(1));

        // The refusal of who answers, and a name that is not a text: errors of the script, at its line
        String unknown = refusal("return require(\"other\")");
        assertTrue(unknown.startsWith("scripts/test.lua:1: require(\"other\"): unknown"), unknown);
        String typed = refusal("\nreturn require(12)");
        assertTrue(typed.startsWith("scripts/test.lua:2: require: argument 1 (name): string expected, got number"),
                typed);
    }

    @Test
    void aBaseFunctionCannotBeReplaced() {
        String message = refusal("print = nil");
        assertTrue(message.startsWith("scripts/test.lua:1: assignment to the global 'print'"), message);
        assertEquals("\"function\"", service.eval("type(print)"));
    }

    @Test
    void theFieldsOfATableAreFree() {
        IScriptRef script = Load(service, "local lever = {}\nlever.on = true\nlever.count = 3\n"
                + "function lever.run() lever.count = lever.count + 1 end\nreturn lever");
        assertTrue(script.function("run").invoke());
    }

    // The rules of math.random of Lua 5.4, on the generator given to the service (seed 1)
    @Test
    void mathRandomDrawsFromTheGeneratorOfTheGame() {
        SeededRandom expected = new SeededRandom(1);
        assertEquals(Long.toString(expected.range(1, 6)), service.eval("math.random(6)"));
        assertEquals(Long.toString(expected.range(-2, 2)), service.eval("math.random(-2, 2)"));
        assertEquals(Long.toString(expected.range(Long.MIN_VALUE, Long.MAX_VALUE)), service.eval("math.random(0)"));
        // An integer written as a float or as a text
        assertEquals(Long.toString(expected.range(1, 9)), service.eval("math.random(9.0)"));
        assertEquals(Long.toString(expected.range(1, 9)), service.eval("math.random('9')"));
        double number = expected.nextDouble();
        assertEquals("true, \"float\"", service.eval(
                "(function() local r = math.random() return r == " + number + ", math.type(r) end)()"));
        assertEquals("\"integer\", 4", service.eval("math.type(math.random(3)), math.random(4, 4)"));
    }

    @Test
    void aWrongDrawIsRefusedAsByLua() {
        String[][] cases = {{"2, 1", "bad argument #2 to 'random' (interval is empty)"},
                {"-1", "bad argument #1 to 'random' (interval is empty)"},
                {"1.5", "bad argument #1 to 'random' (number has no integer representation)"},
                {"1, 'x'", "bad argument #2 to 'random' (number expected, got string)"},
                {"nil", "bad argument #1 to 'random' (number expected, got nil)"},
                {"1, 2, 3", "wrong number of arguments"}};
        for (String[] one : cases) {
            String message = refusal("\nlocal value = math.random(" + one[0] + ")\nreturn value");
            assertTrue(message.startsWith("scripts/test.lua:2: " + one[1]), message);
        }
    }

    @Test
    void theSeedOfTheDrawsBelongsToTheGame() {
        String message = refusal("\nmath.randomseed(42)");
        assertTrue(message.startsWith("scripts/test.lua:2: the seed belongs to the game: Engine.random().setSeed, or "
                + "the command random seed"), message);
        String written = refusal("math.random = nil");
        assertTrue(written.startsWith("scripts/test.lua:1: math is read-only: 'random' cannot be set"), written);
    }

    @Test
    void aLibraryIsReadOnly() {
        String assigned = refusal("math.pi = 3");
        assertTrue(assigned.startsWith("scripts/test.lua:1: math is read-only: 'pi' cannot be set"), assigned);
        String raw = refusal("rawset(string, 'upper', nil)");
        assertTrue(raw.startsWith("scripts/test.lua:1: this table is read-only"), raw);
        String meta = refusal("setmetatable(table, {})");
        assertTrue(meta.contains("protected metatable"), meta);

        assertEquals("false", service.eval("getmetatable(math)"));
        assertTrue(Double.parseDouble(service.eval("math.pi")) > 3.14);
        // Read like the real table
        assertEquals("true", service.eval("(function() for name in pairs(math) do if name == 'floor' then "
                + "return true end end return false end)()"));
    }

    @Test
    void pairsOfALibraryNeverGivesTheTableBehindIt() {
        // The state of the loop is the table the script already has: nothing to write through
        assertEquals("true", service.eval("select(2, pairs(math)) == math"));
        assertEquals("nil", service.eval("rawget(select(2, pairs(math)), 'pi')"));
        String written = refusal("local _, behind = pairs(string)\nbehind.upper = nil");
        assertTrue(written.startsWith("scripts/test.lua:2: string is read-only: 'upper' cannot be set"), written);
        assertEquals("\"AB\"", service.eval("string.upper('ab')"));
    }

    @Test
    void theConsoleCannotWriteAGlobalOfTheScripts() {
        assertEquals("false", service.eval("getmetatable(_ENV)"));
        // Its own globals stay its own
        service.eval("speed = 3");
        assertEquals("4", service.eval("speed + 1"));
        String read = refusal("return speed");
        assertTrue(read.startsWith("scripts/test.lua:1: undeclared global 'speed'"), read);
    }

    @Test
    void theMetatableOfTheStringsIsProtected() {
        assertEquals("false", service.eval("getmetatable('')"));
        String message = refusal("getmetatable('').__index.upper = nil");
        assertTrue(message.startsWith("scripts/test.lua:1: attempt to index a boolean value"), message);
        String replaced = refusal("setmetatable('', {})");
        assertTrue(replaced.startsWith("scripts/test.lua:1:"), replaced);
    }

    @Test
    void theEnvironmentItselfIsProtected() {
        String raw = refusal("rawset(_ENV, 'speed', 3)");
        assertTrue(raw.startsWith("scripts/test.lua:1: this table is read-only"), raw);
        String meta = refusal("setmetatable(_ENV, nil)");
        assertTrue(meta.contains("protected metatable"), meta);
    }

    @Test
    void compiledCodeIsRefused() {
        ByteArrayOutputStream compiled = new ByteArrayOutputStream();
        compiled.write(0x1B);
        compiled.writeBytes(Bytes("LuaT"));
        ScriptException refused = assertThrows(ScriptException.class,
                () -> service.load("scripts/compiled.lua", compiled.toByteArray()));
        assertEquals("scripts/compiled.lua: compiled code is refused, a script is a text file", refused.getMessage());
    }

    @Test
    void aFileWithAByteOrderMarkIsRead() {
        ByteArrayOutputStream marked = new ByteArrayOutputStream();
        marked.writeBytes(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        marked.writeBytes(Bytes("return { run = function() end }"));
        IScriptRef script = service.load("scripts/marked.lua", marked.toByteArray());
        assertTrue(script.function("run").invoke());
    }

    @Test
    void printWritesOneLineOfTheLog() {
        List<LogEntry> log = LogOf(() -> Load(service, "print('lever', 3, true, nil)\nprint('héllo 🎮')\nprint()"));
        assertEquals(3, log.size());
        assertEquals(ELogLevel.INFO, log.get(0).level());
        assertEquals("lever\t3\ttrue\tnil", log.get(0).message());
        // Not the modified UTF-8 of JNI: the characters above U+FFFF too
        assertEquals("héllo 🎮", log.get(1).message());
        assertEquals("", log.get(2).message());
    }

    @Test
    void evalShowsAnExpressionAndRunsStatements() {
        assertEquals("2", service.eval("1 + 1"));
        assertEquals("1, \"two\", nil, true", service.eval("1, 'two', nil, true"));
        assertEquals("", service.eval("local a = 1"));
        // A global of the console stays for the session
        assertEquals("", service.eval("x = 3"));
        assertEquals("4", service.eval("x + 1"));
        // And is not a global of the scripts
        String message = refusal("return x");
        assertTrue(message.startsWith("scripts/test.lua:1: undeclared global 'x'"), message);
        assertEquals("\"🎮\"", service.eval("'🎮'"));
    }

    @Test
    void evalFailsWithTheLineOfItsCode() {
        ScriptException syntax = assertThrows(ScriptException.class, () -> service.eval("local = 3"));
        assertTrue(syntax.getMessage().startsWith("lua eval:1:"), syntax.getMessage());
        ScriptException runtime = assertThrows(ScriptException.class, () -> service.eval("nil + 1"));
        assertTrue(runtime.getMessage().startsWith("lua eval:1: attempt to perform arithmetic on a nil value"),
                runtime.getMessage());
        ScriptException undeclared = assertThrows(ScriptException.class, () -> service.eval("unknown + 1"));
        assertTrue(undeclared.getMessage().startsWith("lua eval:1: undeclared global 'unknown'"),
                undeclared.getMessage());
        // Nothing is logged: the message goes to who typed the code
        assertTrue(LogOf(() -> assertThrows(ScriptException.class, () -> service.eval("nil + 1"))).isEmpty());
    }

    @Test
    void theMemoryOfTheStateIsMeasured() {
        long before = service.memoryBytes();
        assertTrue(before > 0);
        service.eval("big = {} for i = 1, 10000 do big[i] = {} end");
        long grown = service.memoryBytes();
        assertTrue(grown > before + 100_000, before + " -> " + grown);
        service.eval("big = nil");
        long collected = service.collectGarbage();
        assertTrue(collected < grown - 100_000, grown + " -> " + collected);
    }
}
