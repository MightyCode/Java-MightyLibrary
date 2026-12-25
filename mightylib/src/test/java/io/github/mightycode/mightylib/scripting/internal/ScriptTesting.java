package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertNotNull;

// What the tests of the Lua service share: a service without engine, the log of an action
final class ScriptTesting {
    private ScriptTesting() {}

    // The prelude of the engine, read where the source of the engine reads it
    static byte[] Prelude() {
        String path = "/assets/mightylib/" + LuaScriptService.PRELUDE_PATH;
        try (InputStream input = LuaScriptService.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return input.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // A service owned by the calling thread, closed by the test (terminate)
    static LuaScriptService Open(HostModule... modules) {
        return Open(new SeededRandom(1), modules);
    }

    // The same, whose math.random draws from this generator
    static LuaScriptService Open(SeededRandom random, HostModule... modules) {
        return new LuaScriptService(Prelude(), List.of(modules), random);
    }

    // A function of the module "test", as a module of its own: OpenWith(Function("add", signature, body), ...)
    static HostFunction Function(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("test", name, signature, body, "test");
    }

    // A service whose scripts call test.<name>(...)
    static LuaScriptService OpenWith(HostFunction... functions) {
        return Open(new HostModule("test", "test", List.of(functions)));
    }

    static byte[] Bytes(String source) {
        return source.getBytes(StandardCharsets.UTF_8);
    }

    static IScriptRef Load(LuaScriptService service, String source) {
        return service.load("scripts/test.lua", Bytes(source));
    }

    // The function "run" of the table the source returns
    static IScriptFunction Run(LuaScriptService service, String source) {
        IScriptFunction function = Load(service, source).function("run");
        assertNotNull(function, "the source returns a table with a function run");
        return function;
    }

    // What the action logs, nothing of it printed
    static List<LogEntry> LogOf(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.of(() -> OutputCapture.errorsOf(action));
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries.stream().filter(entry -> Logger.CATEGORY_SCRIPTS.equals(entry.category()))
                .collect(Collectors.toList());
    }

    static List<LogEntry> ErrorsOf(Runnable action) {
        return LogOf(action).stream().filter(entry -> entry.level() == ELogLevel.ERROR).collect(Collectors.toList());
    }
}
