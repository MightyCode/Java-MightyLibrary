package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.Logger;
import party.iroiro.luajava.JFunction;
import party.iroiro.luajava.Lua;
import party.iroiro.luajava.LuaNatives;
import party.iroiro.luajava.lua54.Lua54;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * The script service of the engine: one Lua 5.4 state (LuaJava), created with the service and closed by terminate.
 *
 * The scripts run in the sandbox built by the prelude (PRELUDE_PATH, a Lua file of the source of the engine): the
 * prelude receives the functions of this class (host) and returns the ones this class calls (kernel), kept as
 * references of the Lua registry.
 *
 * Every call into Lua is a lua_pcall whose message handler is the kernel function "handler" (message and Lua stack):
 * no Lua error ever leaves a call, and no Java exception crosses Lua (the functions given to Lua catch theirs).
 * Outside of any call from Lua, the stack of the state holds that handler at index 1, and nothing else between two
 * operations.
 */
public final class LuaScriptService implements IScriptService {
    public static final String LANGUAGE = "Lua 5.4";
    // In the source of the engine and outside of scripts/: no require reaches it
    public static final String PRELUDE_PATH = "scripting/prelude.lua";

    private static final int UTF8_BOM_LENGTH = 3;
    // First byte of compiled Lua code (LUA_SIGNATURE)
    private static final byte COMPILED_CODE = 0x1B;

    // The thread of the state: the main thread of the engine, which creates its services
    private final Thread owner;
    // Null once closed
    private Lua lua;
    private final LuaNatives natives;
    private final long state;
    private final int registry;

    // Functions of the kernel, as references of the registry
    private final int handler;
    private final int compile;
    private final int field;
    private final int eval;
    private final int memory;
    private final int collect;

    // Functions of Java running for Lua (a call from Lua into Java): above 0, the stack is the one of that function
    private int hostDepth;
    private int liveReferences;
    // The message of the last call that failed
    private String lastError;

    /**
     * The service of an engine, its prelude read from the source of the engine alone: a source above (the game, a
     * mod) cannot replace the sandbox.
     *
     * @throws LinkageError when the native library of Lua cannot be loaded (the service falls back)
     */
    public static LuaScriptService Open(Engine engine) {
        LuaScriptService service = new LuaScriptService(ReadPrelude(engine.resources().sources()));
        Logger.Info(Logger.CATEGORY_SCRIPTS, LANGUAGE + " state created");
        return service;
    }

    private static byte[] ReadPrelude(ResourceSources sources) {
        for (IResourceSource source : sources.sources()) {
            if (!Identifier.ENGINE_NAMESPACE.equals(sources.owner(source)) || !source.exists(PRELUDE_PATH))
                continue;

            try (InputStream input = source.open(PRELUDE_PATH)) {
                return input.readAllBytes();
            } catch (IOException e) {
                throw new IllegalStateException("The prelude of the scripts " + PRELUDE_PATH + " cannot be read", e);
            }
        }

        throw new IllegalStateException("The prelude of the scripts " + PRELUDE_PATH
                + " is not in the source of the engine");
    }

    // Package-private: the tests give the prelude themselves
    LuaScriptService(byte[] prelude) {
        owner = Thread.currentThread();
        Lua created;
        try {
            created = new Lua54();
        } catch (LinkageError e) {
            throw new LinkageError(NativesHint(), e);
        }

        lua = created;
        natives = created.getLuaNatives();
        state = created.getPointer();
        registry = natives.getRegistryIndex();
        try {
            for (String library : new String[]{"string", "table", "math", "utf8", "debug"})
                created.openLibrary(library);

            // The prelude: a function that receives the host and returns the kernel
            created.load(Direct(prelude, 0, prelude.length), "@mightylib/" + PRELUDE_PATH);
            created.newTable();
            created.push((JFunction) this::hostPrint);
            created.setField(-2, "print");
            created.pCall(1, 1);

            handler = kernelFunction("handler");
            compile = kernelFunction("compile");
            field = kernelFunction("field");
            eval = kernelFunction("eval");
            memory = kernelFunction("memory");
            collect = kernelFunction("collect");
            created.setTop(0);
            // The message handler of the calls made outside of any function of Java: always at index 1
            natives.luaJ_rawgeti(state, registry, handler);
        } catch (RuntimeException e) {
            lua = null;
            created.close();
            throw e;
        }
    }

    private static String NativesHint() {
        String hint = "The native library of " + LANGUAGE + " cannot be loaded";
        // LuaJava reads the library as a resource of its loader: seen only from the class path
        if (LuaScriptService.class.getModule().isNamed())
            hint += ": when the game runs as a Java module, the jars lua54-platform, jnigen-loader and jnigen-commons "
                    + "stay on the class path";
        return hint;
    }

    // The kernel is on the top of the stack
    private int kernelFunction(String name) {
        lua.getField(-1, name);
        if (!lua.isFunction(-1))
            throw new IllegalStateException("The prelude of the scripts returns no function " + name);
        return lua.ref();
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public String language() {
        return LANGUAGE;
    }

    @Override
    public IScriptRef load(String file, byte[] source) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(source, "source");
        checkUsable();

        int start = 0;
        if (source.length >= UTF8_BOM_LENGTH && source[0] == (byte) 0xEF && source[1] == (byte) 0xBB
                && source[2] == (byte) 0xBF)
            start = UTF8_BOM_LENGTH;
        // The kernel compiles as text only; refused here first, with a message that says why
        if (source.length > start && source[start] == COMPILED_CODE)
            throw new ScriptException(file + ": compiled code is refused, a script is a text file");

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, compile);
        lua.push(Direct(source, start, source.length - start));
        pushString("@" + file);
        if (!protectedCall(call, 2, 2))
            throw new ScriptException(lastError);
        if (natives.lua_isfunction(state, -2) == 0) {
            String message = text(-1);
            closeCall(call);
            throw new ScriptException(message == null ? file + ": cannot be compiled" : message);
        }

        // The compiled file, right above the handler: run, its first value kept
        natives.lua_pop(state, 1);
        if (!protectedCall(call, 0, 1))
            throw new ScriptException(lastError);
        // A file that returns nothing has the reference of nil, read back as nil
        int reference = natives.luaL_ref(state, registry);
        closeCall(call);
        ++liveReferences;
        return new Ref(this, reference);
    }

    @Override
    public String eval(String code) {
        Objects.requireNonNull(code, "code");
        checkUsable();

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, eval);
        pushString(code);
        if (!protectedCall(call, 1, 2))
            throw new ScriptException(lastError);
        boolean compiled = natives.lua_toboolean(state, -2) != 0;
        String text = text(-1);
        closeCall(call);
        if (!compiled)
            throw new ScriptException(text == null ? "the code cannot be compiled" : text);
        return text == null ? "" : text;
    }

    @Override
    public long memoryBytes() {
        return kernelNumber(memory);
    }

    @Override
    public long collectGarbage() {
        return kernelNumber(collect);
    }

    // A function of the kernel without argument that returns a number
    private long kernelNumber(int function) {
        checkUsable();
        int call = openCall();
        natives.luaJ_rawgeti(state, registry, function);
        if (!protectedCall(call, 0, 1)) {
            Logger.Error(Logger.CATEGORY_SCRIPTS, lastError);
            return 0;
        }
        long value = (long) natives.lua_tonumber(state, -1);
        closeCall(call);
        return value;
    }

    @Override
    public int liveReferences() {
        return liveReferences;
    }

    // Closes the state: after the resources, which released their references
    @Override
    public void terminate() {
        if (lua == null)
            return;

        checkThread();
        if (liveReferences > 0)
            Logger.Debug(Logger.CATEGORY_SCRIPTS, liveReferences + " script reference(s) not released at the end");
        lua.close();
        lua = null;
    }

    private void checkThread() {
        if (Thread.currentThread() != owner)
            throw new IllegalStateException("The script service is used on the thread "
                    + Thread.currentThread().getName() + ": only on the main thread of its engine ("
                    + owner.getName() + ")");
    }

    private void checkUsable() {
        checkThread();
        if (lua == null)
            throw new IllegalStateException("The script service is closed");
    }

    /**
     * Before the function and the arguments of a call are pushed: the index of its message handler, given to
     * protectedCall and closeCall.
     */
    private int openCall() {
        if (hostDepth == 0)
            return 1;

        // Inside a function of Java called by Lua: the stack is its own, the handler goes above what it holds
        int top = natives.lua_gettop(state);
        natives.luaJ_rawgeti(state, registry, handler);
        return top + 1;
    }

    // Removes what the call left on the stack, its handler included when it was pushed for it
    private void closeCall(int handlerIndex) {
        natives.lua_settop(state, hostDepth == 0 ? 1 : handlerIndex - 1);
    }

    /**
     * Calls the function below its arguments on the stack. True: the results replace them, to be removed by
     * closeCall. False: the message is in lastError and the call is closed.
     */
    private boolean protectedCall(int handlerIndex, int arguments, int results) {
        if (natives.lua_pcall(state, arguments, results, handlerIndex) == 0)
            return true;

        String message = text(-1);
        lastError = message == null ? "unknown error of a script" : message;
        closeCall(handlerIndex);
        return false;
    }

    // The string at this index of the stack as UTF-8 (lua_tostring of LuaJava reads modified UTF-8); null if none
    private String text(int index) {
        ByteBuffer bytes = lua.toBuffer(index);
        return bytes == null ? null : StandardCharsets.UTF_8.decode(bytes).toString();
    }

    private void pushString(String text) {
        // The JNI string is modified UTF-8: the same bytes as UTF-8 but for U+0000 and the characters above U+FFFF
        for (int index = 0; index < text.length(); ++index) {
            char character = text.charAt(index);
            if (character == 0 || Character.isSurrogate(character)) {
                byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                lua.push(Direct(bytes, 0, bytes.length));
                return;
            }
        }

        natives.luaJ_pushstring(state, text);
    }

    private static ByteBuffer Direct(byte[] bytes, int start, int length) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(length);
        buffer.put(bytes, start, length).flip();
        return buffer;
    }

    // print of the scripts: one line of the log
    private int hostPrint(Lua caller) {
        ++hostDepth;
        try {
            String line = text(1);
            Logger.Info(Logger.CATEGORY_SCRIPTS, line == null ? "" : line);
            return 0;
        } catch (RuntimeException e) {
            return hostFailure("print", e);
        } finally {
            --hostDepth;
        }
    }

    // A bug of a function of Java: logged with its Java stack, then an error of the script that called it
    private int hostFailure(String function, RuntimeException failure) {
        Logger.Error(Logger.CATEGORY_SCRIPTS, "The function " + function + " of the scripts failed", failure);
        natives.lua_settop(state, 0);
        pushString(function + ": internal error of the engine (" + failure + ")");
        return -1;
    }

    private IScriptFunction function(Ref value, String name) {
        Objects.requireNonNull(name, "name");
        checkUsable();
        if (value.released)
            throw new IllegalStateException("The script value is released");

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, field);
        natives.luaJ_rawgeti(state, registry, value.reference);
        pushString(name);
        if (!protectedCall(call, 2, 1)) {
            Logger.Error(Logger.CATEGORY_SCRIPTS, lastError);
            return null;
        }
        if (natives.lua_isfunction(state, -1) == 0) {
            closeCall(call);
            return null;
        }

        int reference = natives.luaL_ref(state, registry);
        closeCall(call);
        ++liveReferences;
        return new Function(this, reference);
    }

    private boolean invoke(Function function) {
        checkThread();
        if (lua == null || function.released) {
            Logger.Error(Logger.CATEGORY_SCRIPTS, lua == null ? "A script function is called after the script service "
                    + "was closed" : "A released script function is called");
            return false;
        }

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, function.reference);
        if (!protectedCall(call, 0, 0)) {
            Logger.Error(Logger.CATEGORY_SCRIPTS, lastError);
            return false;
        }
        // Without result nor pushed handler, the stack is already clean
        if (hostDepth != 0)
            closeCall(call);
        return true;
    }

    private void release(Ref value) {
        checkThread();
        if (value.released)
            return;

        value.released = true;
        // The state closed took every value with it
        if (lua == null)
            return;

        natives.luaL_unref(state, registry, value.reference);
        --liveReferences;
    }

    private static class Ref implements IScriptRef {
        final LuaScriptService service;
        final int reference;
        boolean released;

        Ref(LuaScriptService service, int reference) {
            this.service = service;
            this.reference = reference;
        }

        @Override
        public void release() {
            service.release(this);
        }

        @Override
        public boolean isReleased() {
            return released || service.lua == null;
        }

        @Override
        public IScriptFunction function(String name) {
            return service.function(this, name);
        }
    }

    private static final class Function extends Ref implements IScriptFunction {
        Function(LuaScriptService service, int reference) {
            super(service, reference);
        }

        @Override
        public boolean invoke() {
            return service.invoke(this);
        }
    }
}
