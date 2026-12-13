package io.github.mightycode.mightylib.scripting.internal;

// For the tests of the other packages: a Lua service without engine
public final class ScriptTestAccess {
    private ScriptTestAccess() {}

    // A service without module owned by the calling thread, closed by the test (terminate)
    public static LuaScriptService open() {
        return ScriptTesting.Open();
    }
}
