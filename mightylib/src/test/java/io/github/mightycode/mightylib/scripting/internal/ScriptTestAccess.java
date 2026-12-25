package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.scripting.HostModule;

// For the tests of the other packages: a Lua service without engine
public final class ScriptTestAccess {
    private ScriptTestAccess() {}

    // A service without module owned by the calling thread, closed by the test (terminate)
    public static LuaScriptService open() {
        return ScriptTesting.Open();
    }

    // The same, with the modules of functions of Java its scripts call
    public static LuaScriptService open(HostModule... modules) {
        return ScriptTesting.Open(modules);
    }

    // The same, whose math.random draws from this generator
    public static LuaScriptService open(SeededRandom random, HostModule... modules) {
        return ScriptTesting.Open(random, modules);
    }
}
