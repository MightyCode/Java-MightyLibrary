package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.ScriptSymbols;
import io.github.mightycode.mightylib.scripting.ScriptTable;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.Logger;
import party.iroiro.luajava.Lua;
import party.iroiro.luajava.LuaNatives;
import party.iroiro.luajava.lua54.Lua54;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The script service of the engine: one Lua 5.4 state (LuaJava), created with the service and closed by terminate.
 *
 * <p>The scripts run in the sandbox built by the prelude (PRELUDE_PATH, a Lua file of the source of the engine): the
 * prelude receives the functions of this class (host) and returns the ones this class calls (kernel), kept as
 * references of the Lua registry.
 *
 * <p>Every call into Lua is a lua_pcall whose message handler is the kernel function "handler" (message and Lua stack):
 * no Lua error ever leaves a call, and no Java exception crosses Lua (the functions given to Lua catch theirs).
 * Outside of any call from Lua, the stack of the state holds that handler at index 1, and above it only the call
 * begun by IScriptFunction.call (its function and arguments, then its results), until the next operation.
 *
 * <p>A level is one nesting of Lua and Java: 0 outside of any script, 1 inside a function of Java a script called, 2
 * inside a function of Java called by a script that a function of Java of the level 1 called... Each level has its
 * floor on the stack (what its calls never remove), its call frames, and its serial, which tells a frame that its
 * call is over.
 *
 * <p>A script that never ends is stopped by its budget: Lua calls the function "tick" every HOOK_INTERVAL instructions
 * (a count hook, set by the kernel function "budget"), which counts them since the last call of the level 0 and
 * raises a Lua error above the budget (the tweakable value scripting.budget). The pcall of the sandbox raises that
 * error again: a script cannot swallow it.
 */
public final class LuaScriptService implements IScriptService {
    public static final String LANGUAGE = "Lua 5.4";
    // The LC_NUMERIC of the process while a state runs: reals written with a point, whatever the system
    private static final String NUMERIC_LOCALE = "C";
    // The group of the tweakable values of the service, and its values
    public static final String TWEAKS = "scripting";
    public static final String BUDGET_TWEAK = "budget";
    // Instructions of Lua per call from Java: about one second of a script that does nothing else
    public static final int DEFAULT_BUDGET = 100_000_000;
    // Instructions between two counts: the budget is exact to that number
    private static final int HOOK_INTERVAL = 100_000;
    private static final int MIN_HOOK_INTERVAL = 100;
    // In the source of the engine and outside of scripts/: no require reaches it
    public static final String PRELUDE_PATH = "scripting/prelude.lua";

    private static final int UTF8_BOM_LENGTH = 3;
    // First byte of compiled Lua code (LUA_SIGNATURE)
    private static final byte COMPILED_CODE = 0x1B;
    private static final int LUA_TBOOLEAN = 1;
    private static final int LUA_TNUMBER = 3;
    private static final int LUA_TSTRING = 4;
    private static final int LUA_TFUNCTION = 6;
    // The floor of a level is read from the stack at its first call
    private static final int UNKNOWN_FLOOR = -1;
    // Lua guarantees 20 free slots (LUA_MINSTACK) to a function of Java and to a new state: the handler, the
    // function and this many values are pushed without asking for more
    private static final int UNCHECKED_STACK = 12;
    private static final int STACK_GROWTH = 16;

    // The thread of the state: the main thread of the engine, which creates its services
    private final Thread owner;
    // Null once closed
    private Lua lua;
    private final LuaNatives natives;
    private final long state;
    private final int registry;

    // What follows the files run (modules written in Lua), main thread
    private final List<IFileListener> fileListeners = new ArrayList<>();

    // Functions of the kernel, as references of the registry
    private final int handler;
    private final int compile;
    private final int field;
    private final int eval;
    private final int memory;
    private final int collect;
    private final int applyBudget;
    private final int glue;
    private final int wrap;
    private final int place;

    private final List<HostModule> modules;
    private final ScriptSymbols symbols = new ScriptSymbols();
    // What the other systems of the engine keep with this state (the scripts of the entities), by their class
    private final Map<Class<?>, Object> attachments = new HashMap<>();

    // The level: the functions of Java running for Lua. Above 0, the stack is the one of the last of them
    private int hostDepth;
    // What the calls of this level leave on the stack: the handler at the level 0, the arguments of the function of
    // Java above (UNKNOWN_FLOOR until its first call: most functions of Java call no script)
    private int floor = 1;
    // The stack of this level is above its floor: a call being built, or its results kept to be read
    private boolean dirty;
    // Per level, changed by each operation: a frame whose serial is not the one of its level is over
    private int[] serials = new int[8];
    // Per level, made at its first use
    private final List<HostFrame> hostFrames = new ArrayList<>();
    private final List<ScriptFrame> scriptFrames = new ArrayList<>();
    private int liveReferences;
    // The message of the last call that failed
    private String lastError;
    // Written before the message of a call that fails (the entity of a script), null for none
    private String errorContext;

    // Null: no script can be required
    private IRequire require;
    // The counters of the engine, null for a service without engine: nothing is counted nor timed
    private EngineStats stats;

    private final TweakGroup tweaks;
    private final IntTweak budgetTweak;
    // Set by the tweak on the thread that changes it: the budget is read again at the next call of the level 0
    private volatile boolean budgetStale = true;
    // Instructions per call of the level 0, 0 for no limit; counted by steps of `interval`
    private long budget;
    private int interval;
    private long used;

    // What require(name) of a script returns
    public interface IRequire {
        /**
         * The value of the script of this name, a handle of this service that stays owned by who gives it; null for
         * a script that returned nothing.
         *
         * @throws ScriptException with the reason, when no value can be given: an error of the script that requires
         */
        IScriptRef require(String name);
    }

    /**
     * The service of an engine, its prelude read from the source of the engine alone: a source above (the game, a
     * mod) cannot replace the sandbox.
     *
     * @throws LinkageError when the native library of Lua cannot be loaded (the service falls back)
     */
    public static LuaScriptService Open(Engine engine) {
        LuaScriptService service = new LuaScriptService(ReadPrelude(engine.resources().sources()),
                engine.registrations().scriptModules(), engine.random().game());
        // require("common/effect") is the value of the script resource of this name
        service.setRequire(name -> ScriptData.Require(engine.resources(), name));
        service.setStats(engine.stats());
        Logger.Info(Logger.CATEGORY_SCRIPTS, LANGUAGE + " state created");
        return service;
    }

    private static byte[] ReadPrelude(ResourceSources sources) {
        return ReadEngineFile(sources, PRELUDE_PATH, "The prelude of the scripts");
    }

    /**
     * A file of the source of the engine alone (a prelude, a glue): a source above (the game, a mod) cannot replace it.
     *
     * @param what the words that name the file in the message of the exception
     * @throws IllegalStateException when the file is not in the source of the engine or cannot be read
     */
    public static byte[] ReadEngineFile(ResourceSources sources, String path, String what) {
        for (IResourceSource source : sources.sources()) {
            if (!Identifier.ENGINE_NAMESPACE.equals(sources.owner(source)) || !source.exists(path))
                continue;

            try (InputStream input = source.open(path)) {
                return input.readAllBytes();
            } catch (IOException e) {
                throw new IllegalStateException(what + " " + path + " cannot be read", e);
            }
        }

        throw new IllegalStateException(what + " " + path + " is not in the source of the engine");
    }

    // Package-private: the tests give the prelude, the modules and the generator of math.random themselves
    LuaScriptService(byte[] prelude, List<HostModule> modules, SeededRandom random) {
        this.modules = List.copyOf(modules);
        owner = Thread.currentThread();
        Lua created;
        try {
            if (!NUMERIC_LOCALE.equals(NumericLocale(NUMERIC_LOCALE)))
                Logger.Error(Logger.CATEGORY_SCRIPTS, "the numbers of " + LANGUAGE + " cannot be written with a "
                        + "point: the C library refuses the locale " + NUMERIC_LOCALE);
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
            // Both are called by a Lua function of the prelude, itself called by the script
            pushHost(created, "print", ScriptSignature.of("One line of the log").argument("line", EScriptType.STRING),
                    call -> Logger.Info(Logger.CATEGORY_SCRIPTS, call.string(0)), true);
            created.setField(-2, "print");
            pushHost(created, "intern", ScriptSignature.of("The integer of a name")
                            .argument("name", EScriptType.STRING).returns("symbol", EScriptType.INTEGER),
                    call -> call.result(symbols.of(call.string(0))), true);
            created.setField(-2, "intern");
            // Called by Lua itself in the middle of the script that runs: its error has the line of that script
            pushHost(created, "tick", ScriptSignature.of("Counts the instructions of the script"), call -> tick(),
                    false);
            created.setField(-2, "tick");
            pushHost(created, "exhausted", ScriptSignature.of("True once the budget is used up")
                    .returns("exhausted", EScriptType.BOOLEAN), call -> call.result(isExhausted()), true);
            created.setField(-2, "exhausted");
            // math.random of the scripts, its arguments read by the prelude
            pushHost(created, "random_number", ScriptSignature.of("A number from 0 to 1 excluded")
                    .returns("value", EScriptType.NUMBER), call -> call.result(random.nextDouble()), true);
            created.setField(-2, "random_number");
            pushHost(created, "random_integer", ScriptSignature.of("An integer between two others, both included")
                            .argument("low", EScriptType.INTEGER).argument("high", EScriptType.INTEGER)
                            .returns("value", EScriptType.INTEGER),
                    call -> call.result(random.range(call.integer(0), call.integer(1))), true);
            created.setField(-2, "random_integer");
            // The global require of the scripts, called by them. Its result is a value of a script, which no
            // function of a module can return: the type declared for it is not read
            pushHost(created, "require", ScriptSignature.of("The value of another script")
                    .argument("name", EScriptType.STRING).returnsOptional("value", EScriptType.STRING),
                    call -> ((HostFrame) call).resultValue(required(call.string(0))), false);
            created.setField(-2, "require");
            created.pCall(1, 1);

            handler = kernelFunction("handler");
            compile = kernelFunction("compile");
            field = kernelFunction("field");
            eval = kernelFunction("eval");
            memory = kernelFunction("memory");
            collect = kernelFunction("collect");
            applyBudget = kernelFunction("budget");
            glue = kernelFunction("glue");
            wrap = kernelFunction("wrap");
            place = kernelFunction("place");
            for (HostModule module : this.modules)
                install(created, module);
            created.setTop(0);
            // The message handler of the calls made outside of any function of Java: always at index 1
            natives.luaJ_rawgeti(state, registry, handler);
        } catch (RuntimeException e) {
            lua = null;
            created.close();
            throw e;
        }

        // Listed by the engine of the thread, when there is one
        tweaks = Tweaks.group(TWEAKS);
        budgetTweak = tweaks.intValue(BUDGET_TWEAK, DEFAULT_BUDGET).range(0, Integer.MAX_VALUE)
                .describe("Instructions of Lua a call of a script may run before it is stopped (a script that never "
                        + "ends), 0 for no limit; taken at the next call")
                .onChange(() -> budgetStale = true);

        // The parts of the modules written in Lua, before any script: a glue that fails is a bug of its module
        try {
            for (HostModule module : this.modules) {
                ModuleGlue moduleGlue = module.glue();
                if (moduleGlue != null)
                    moduleGlue.listener().loaded(this, loadGlue(moduleGlue.file(), moduleGlue.source(),
                            moduleGlue.host(), module.name()));
            }
        } catch (RuntimeException e) {
            terminate();
            throw e;
        }
    }

    /*
     * Sets the LC_NUMERIC of the process and returns the locale now in place, null when the C library refuses it.
     * Lua writes and reads its reals (tostring, string.format, tonumber, the numbers given to Java as text) in this
     * locale, which the JVM takes from the system at its start: "3,0" on a system in French. Done by os.setlocale in a
     * state of its own, so that it is the C library that Lua uses (a native may link its own). Only the numbers: the
     * characters, the messages and the dates of the process keep the locale of the system, and Java formats its
     * numbers with its own Locale. Package-private: a test puts a locale with a comma
     */
    static String NumericLocale(String locale) {
        try (Lua setter = new Lua54()) {
            setter.openLibrary("os");
            setter.getGlobal("os");
            setter.getField(-1, "setlocale");
            setter.push(locale);
            setter.push("numeric");
            setter.pCall(2, 1);
            return setter.isNil(-1) ? null : setter.toString(-1);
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

    // A function of the engine for the prelude, pushed on the stack
    private void pushHost(Lua created, String name, ScriptSignature signature, IHostFunction body,
                          boolean behindLua) {
        Binding binding = new Binding(new HostFunction("host", name, signature, body, Identifier.ENGINE_NAMESPACE),
                behindLua, false);
        created.push(caller -> hostCall(binding));
    }

    // The kernel is on the top of the stack: the module becomes a read-only table of the scripts, each function
    // that takes names behind the Lua function that replaces them by their integers
    private void install(Lua created, HostModule module) {
        for (HostFunction function : module.functions()) {
            if (function.isMethod())
                throw new IllegalArgumentException("The module " + module.name() + " holds the method "
                        + function.name() + ": a method of the entities is bound by bindMethod");
        }
        created.getField(-1, "module");
        created.push(module.name());
        created.pCall(1, 0);
        for (HostFunction function : module.functions()) {
            if (function.isScripted()) {
                created.getField(-1, "scripted");
                created.push(module.name());
                created.push(function.name());
                created.pCall(2, 0);
                continue;
            }
            String wrapper = LuaBindings.WrapperSource(function);
            created.getField(-1, "bind");
            created.push(module.name());
            created.push(function.name());
            if (wrapper == null)
                created.pushNil();
            else
                created.push(wrapper);
            Binding binding = new Binding(function, wrapper != null, true);
            created.push(caller -> hostCall(binding));
            created.pCall(4, 0);
        }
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

    /**
     * What follows the script files the service runs: a module written in Lua that keeps a state by file (its
     * tweaks, its commands). Main thread.
     */
    public interface IFileListener {
        /** A file starts to run: its first version, or a new one (reload). */
        void running(String file);

        /**
         * Why the value a file returned cannot be used, null when it can: a version refused fails as one that throws
         * ({@link #ran} with ok false). The value is lent for the call.
         */
        default String refusal(String file, IScriptRef value) {
            return null;
        }

        /**
         * The file ran; ok false when it failed or its value was refused (its previous version, if any, stays in
         * use), also for a file that cannot be compiled (then without {@link #running} before).
         */
        void ran(String file, boolean ok);

        /** The file is unloaded for good ({@link LuaScriptService#unloaded(String)}). */
        void unloaded(String file);
    }

    // A file that cannot be compiled failed without running
    private void notCompiled(String file) {
        for (int i = 0; i < fileListeners.size(); ++i)
            fileListeners.get(i).ran(file, false);
    }

    /** Follows the files the service runs, until the service ends. Main thread. */
    public void addFileListener(IFileListener listener) {
        fileListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    @Override
    public void unloaded(String file) {
        for (int i = 0; i < fileListeners.size(); ++i)
            fileListeners.get(i).unloaded(file);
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
        if (!protectedCall(call, 2, 2)) {
            notCompiled(file);
            throw new ScriptException(lastError);
        }
        if (natives.lua_isfunction(state, -2) == 0) {
            String message = text(-1);
            closeCall();
            notCompiled(file);
            throw new ScriptException(message == null ? file + ": cannot be compiled" : message);
        }

        // The compiled file, right above the handler: run, its first value kept
        natives.lua_pop(state, 1);
        for (int i = 0; i < fileListeners.size(); ++i)
            fileListeners.get(i).running(file);
        IScriptRef value = null;
        String failure;
        if (protectedCall(call, 0, 1)) {
            // A file that returns nothing has the reference of nil, read back as nil
            int reference = natives.luaL_ref(state, registry);
            closeCall();
            ++liveReferences;
            value = new Ref(this, reference);
            failure = refusal(file, value);
        } else {
            failure = String.valueOf(lastError);
        }
        // What the file declared is kept or given back only once its value is known to be used
        for (int i = 0; i < fileListeners.size(); ++i)
            fileListeners.get(i).ran(file, failure == null);
        if (failure != null) {
            if (value != null)
                value.release();
            throw new ScriptException(failure);
        }
        return value;
    }

    private String refusal(String file, IScriptRef value) {
        for (int i = 0; i < fileListeners.size(); ++i) {
            String refusal = fileListeners.get(i).refusal(file, value);
            if (refusal != null)
                return refusal;
        }
        return null;
    }

    /**
     * Runs a glue of the engine (kernel.glue of the prelude): a Lua file that builds what the scripts see of a system
     * of the engine, called with a table of these functions of Java (each at its name; never seen by a script, which
     * calls them through the glue: their errors are at the line of the script that called the glue). Returns what the
     * file returns, released by the caller.
     *
     * @param file the name of the file in the messages ({@code mightylib/scripting/entity.lua})
     * @throws ScriptException when the file does not compile or fails
     */
    public IScriptRef loadGlue(String file, byte[] source, List<HostFunction> functions) {
        return loadGlue(file, source, functions, null);
    }

    // module: the module whose functions written in Lua the glue gives (implement), null for none
    private IScriptRef loadGlue(String file, byte[] source, List<HostFunction> functions, String module) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(source, "source");
        checkUsable();

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, glue);
        lua.push(Direct(source, 0, source.length));
        pushString("@" + file);
        natives.lua_createtable(state, 0, functions.size());
        for (HostFunction function : functions) {
            Binding binding = new Binding(function, true, true);
            lua.push(caller -> hostCall(binding));
            lua.setField(-2, function.name());
        }
        if (module == null)
            natives.lua_pushnil(state);
        else
            pushString(module);
        if (!protectedCall(call, 4, 1))
            throw new ScriptException(lastError);
        int reference = natives.luaL_ref(state, registry);
        closeCall();
        ++liveReferences;
        return new Ref(this, reference);
    }

    /**
     * What another system of the engine keeps with this state (the scripts of the entities, which convert the
     * values {@link EScriptType#ENTITY}), {@code null} for none. Main thread.
     */
    public <T> T attachment(Class<T> type) {
        return type.cast(attachments.get(type));
    }

    /**
     * Keeps this value with the state, for {@link #attachment}: one per class.
     *
     * @throws IllegalStateException when the class already has one
     */
    public <T> void attach(Class<T> type, T value) {
        checkThread();
        Objects.requireNonNull(value, "value");
        if (attachments.putIfAbsent(type, value) != null)
            throw new IllegalStateException("The script service already keeps a " + type.getSimpleName());
    }

    /** No longer keeps this value (one that failed to start): nothing when the class keeps another one. */
    public <T> void detach(Class<T> type, T value) {
        checkThread();
        attachments.remove(type, value);
    }

    /**
     * The Lua function of a method of the entities ({@link HostFunction#Method}): it converts {@code self} and the
     * arguments as the signature says (an error at the line of the script for what does not fit) and calls the body.
     * Placed on the tables of the entities by their glue; released by the caller.
     *
     * @throws IllegalArgumentException for a function that is not a method
     */
    public IScriptRef bindMethod(HostFunction method) {
        Objects.requireNonNull(method, "method");
        if (!method.isMethod())
            throw new IllegalArgumentException(method.qualifiedName() + " is not a method of the entities");
        checkUsable();
        Binding binding = new Binding(method, true, true);

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, wrap);
        pushString(method.qualifiedName());
        pushString(LuaBindings.WrapperSource(method));
        lua.push(caller -> hostCall(binding));
        if (!protectedCall(call, 3, 1))
            throw new ScriptException(lastError);
        int reference = natives.luaL_ref(state, registry);
        closeCall();
        ++liveReferences;
        return new Ref(this, reference);
    }

    /** The message of the last call of a script that failed, {@code null} before any. */
    public String lastError() {
        return lastError;
    }

    /**
     * Written before the message of each call that fails from now on (an entity and its script), {@code null} for
     * none; the caller sets it back afterwards.
     */
    public void setErrorContext(String context) {
        errorContext = context;
    }

    private void logFailure() {
        if (errorContext == null)
            Logger.Error(Logger.CATEGORY_SCRIPTS, lastError);
        else
            Logger.Error(Logger.CATEGORY_SCRIPTS, errorContext + ": " + lastError);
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
        closeCall();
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
        closeCall();
        return value;
    }

    @Override
    public int liveReferences() {
        return liveReferences;
    }

    @Override
    public int symbol(String name) {
        checkThread();
        return symbols.of(name);
    }

    @Override
    public String symbolName(int symbol) {
        checkThread();
        return symbols.name(symbol);
    }

    // The modules of the registry, as the scripts see them
    public List<HostModule> modules() {
        return modules;
    }

    // The counters that receive the calls in each direction and the time spent in the scripts, null for none
    public void setStats(EngineStats stats) {
        checkThread();
        this.stats = stats;
    }

    // Who answers the require of the scripts, null for none
    public void setRequire(IRequire require) {
        checkThread();
        this.require = require;
    }

    private Ref required(String name) {
        if (require == null)
            throw new ScriptException("require(\"" + name + "\"): no script can be required here");
        IScriptRef value = require.require(name);
        if (value == null)
            return null;
        if (!(value instanceof Ref) || ((Ref) value).service != this || ((Ref) value).released)
            throw new IllegalStateException("The value given for require(\"" + name + "\") is not a live value of "
                    + "this script service");
        return (Ref) value;
    }

    // The tweakable value scripting.budget of this service
    public IntTweak budgetTweak() {
        return budgetTweak;
    }

    // Called by Lua every `interval` instructions
    private void tick() {
        used += interval;
        if (isExhausted())
            throw new ScriptException(tooLong());
    }

    private String tooLong() {
        return "script ran too long (budget of " + budget + " instructions, " + tweaks.name() + "." + BUDGET_TWEAK
                + ")";
    }

    // True from the count that passes the budget to the next call of the level 0: every script that still runs is
    // stopped at its next count
    private boolean isExhausted() {
        return budget > 0 && used >= budget;
    }

    // The stack holds the handler only
    private void readBudget() {
        budgetStale = false;
        budget = Math.max(0, budgetTweak.get());
        // A small budget (a test) is counted in four steps, of 100 instructions at least: the message handler of an
        // error runs fewer than that between two counts
        interval = budget == 0 ? 0 : (int) Math.min(HOOK_INTERVAL, Math.max(MIN_HOOK_INTERVAL, budget / 4));
        natives.luaJ_rawgeti(state, registry, applyBudget);
        natives.lua_pushinteger(state, interval);
        if (natives.lua_pcall(state, 1, 0, 1) != 0) {
            Logger.Error(Logger.CATEGORY_SCRIPTS, "The budget of the scripts cannot be set: " + text(-1));
            natives.lua_settop(state, 1);
        }
    }

    // Closes the state: after the resources, which released their references
    @Override
    public void terminate() {
        if (lua == null)
            return;

        checkThread();
        if (liveReferences > 0)
            Logger.Debug(Logger.CATEGORY_SCRIPTS, liveReferences + " script reference(s) not released at the end");
        tweaks.close();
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
     * Before the function and the arguments of a call are pushed: ends the call of this level that was being built
     * or read, and returns the index of the message handler, given to protectedCall.
     */
    private int openCall() {
        ++serials[hostDepth];
        if (dirty) {
            natives.lua_settop(state, floor);
            dirty = false;
        }
        if (hostDepth == 0) {
            // A new call from Java: its own budget
            used = 0;
            if (budgetStale)
                readBudget();
            return 1;
        }

        // Inside a function of Java called by Lua: the stack is its own, the handler goes above its arguments
        if (floor == UNKNOWN_FLOOR)
            floor = natives.lua_gettop(state);
        natives.luaJ_rawgeti(state, registry, handler);
        return floor + 1;
    }

    // Removes what the call left on the stack, its handler included when it was pushed for it
    private void closeCall() {
        natives.lua_settop(state, floor);
    }

    /**
     * Calls the function below its arguments on the stack. True: the results replace them, to be removed by
     * closeCall. False: the message is in lastError and the call is closed.
     */
    private boolean protectedCall(int handlerIndex, int arguments, int results) {
        int status;
        if (stats == null) {
            status = natives.lua_pcall(state, arguments, results, handlerIndex);
        } else if (hostDepth > 0) {
            // Inside a script already timed
            stats.countScriptCall();
            status = natives.lua_pcall(state, arguments, results, handlerIndex);
        } else {
            stats.countScriptCall();
            long start = System.nanoTime();
            status = natives.lua_pcall(state, arguments, results, handlerIndex);
            stats.countScriptNanos(System.nanoTime() - start);
        }
        if (status == 0)
            return true;

        String message = text(-1);
        lastError = message == null ? "unknown error of a script" : message;
        closeCall();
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

    private void growStack(int slots) {
        if (natives.lua_checkstack(state, slots) == 0)
            throw new IllegalStateException("The stack of the scripts cannot hold " + slots + " more values");
    }

    // What a call reads of a function of Java, made once
    private static final class Binding {
        final String name;
        final IHostFunction body;
        final List<ScriptSignature.Parameter> arguments;
        final List<ScriptSignature.Parameter> results;
        final EScriptType[] argumentTypes;
        final boolean[] optionalArguments;
        final EScriptType[] resultTypes;
        final boolean[] optionalResults;
        // The level of the script that called, seen from the function of Java (0): 1, or 2 behind a Lua function
        final int callerLevel;
        // A function of a module of the registry, not one of the service for its prelude
        final boolean registered;
        // The stack index of the argument out of a result ENTITIES, 0 for none
        final int outIndex;
        // The arguments of the signature are after self for a method: 1, else 0
        final int offset;

        Binding(HostFunction function, boolean behindLua, boolean registered) {
            this.registered = registered;
            // A function of the prelude is named as the scripts call it (require, print)
            name = registered ? function.qualifiedName() : function.name();
            body = function.body();
            arguments = function.signature().arguments();
            results = function.signature().results();
            argumentTypes = LuaBindings.Types(arguments);
            optionalArguments = LuaBindings.Optional(arguments);
            resultTypes = LuaBindings.Types(results);
            optionalResults = LuaBindings.Optional(results);
            callerLevel = behindLua ? 2 : 1;
            offset = function.isMethod() ? 1 : 0;
            int out = 0;
            for (int index = 0; index < argumentTypes.length; ++index) {
                if (argumentTypes[index] == EScriptType.ENTITIES)
                    out = index + 1 + offset;
                if (argumentTypes[index] == EScriptType.VALUE)
                    throw new IllegalArgumentException(name + " takes an argument VALUE: no function of Java does");
            }
            for (EScriptType type : resultTypes) {
                if (type == EScriptType.VALUE)
                    throw new IllegalArgumentException(name + " returns a VALUE: no function of Java does");
                if (type == EScriptType.TABLE)
                    throw new IllegalArgumentException(name + " returns a TABLE: an argument only");
            }
            outIndex = out;
        }
    }

    /**
     * A function of Java called by a script. The arguments are on the stack, as the script gave them (a name already
     * replaced by its integer): they are checked against the signature before the function runs. Returns the number
     * of results pushed, or -1 with the message of a Lua error on the stack.
     */
    private int hostCall(Binding binding) {
        int refused = refusedArgument(binding);
        if (refused >= 0)
            return raise(binding.callerLevel, refusal(binding, refused));

        if (stats != null && binding.registered)
            stats.countHostCall();
        int outerFloor = floor;
        boolean outerDirty = dirty;
        floor = UNKNOWN_FLOOR;
        dirty = false;
        ++hostDepth;
        if (hostDepth == serials.length)
            serials = Arrays.copyOf(serials, serials.length * 2);
        // The frames left by the previous function of Java of this level are over
        ++serials[hostDepth];
        while (hostFrames.size() < hostDepth)
            hostFrames.add(new HostFrame());
        HostFrame frame = hostFrames.get(hostDepth - 1);
        frame.binding = binding;
        frame.given = 0;
        frame.handlesPlace = -1;
        try {
            binding.body.call(frame);
            // A script the function called used up the budget: the one that called the function stops here, not at
            // its next count
            if (binding.registered && isExhausted())
                return raise(binding.callerLevel, tooLong());
            return frame.pushResults();
        } catch (ScriptException e) {
            // The function refuses what the script gave: an error of the script, at the line that called
            return raise(binding.callerLevel, e.getMessage());
        } catch (RuntimeException e) {
            // A bug of the function: logged with its Java stack, then an error of the script that called it
            Logger.Error(Logger.CATEGORY_SCRIPTS, "The function " + binding.name + " of the scripts failed", e);
            return raise(binding.callerLevel, binding.name + ": internal error of the engine (" + e + ")");
        } finally {
            frame.binding = null;
            --hostDepth;
            floor = outerFloor;
            dirty = outerDirty;
        }
    }

    // The index of the first argument the signature refuses, -1 when the script gave what the function declares
    private int refusedArgument(Binding binding) {
        EScriptType[] types = binding.argumentTypes;
        for (int index = 0; index < types.length; ++index) {
            int stackIndex = index + 1 + binding.offset;
            int type;
            switch (types[index]) {
                case NUMBER:
                    type = natives.lua_type(state, stackIndex);
                    if (type == LUA_TNUMBER)
                        continue;
                    break;
                case INTEGER:
                    if (natives.luaJ_isinteger(state, stackIndex) != 0)
                        continue;
                    type = natives.lua_type(state, stackIndex);
                    // A float without fractional part: read as its integer
                    if (type == LUA_TNUMBER && IsWhole(natives.lua_tonumber(state, stackIndex)))
                        continue;
                    if (type == LUA_TNUMBER)
                        return index;
                    break;
                case BOOLEAN:
                    type = natives.lua_type(state, stackIndex);
                    if (type == LUA_TBOOLEAN)
                        continue;
                    break;
                case STRING:
                    type = natives.lua_type(state, stackIndex);
                    if (type == LUA_TSTRING)
                        continue;
                    break;
                default:
                    // SYMBOL, ENTITY, ENTITIES: the Lua function of the signature (or the glue) checked it and gave
                    // its integer, or the table out
                    continue;
            }

            // Not of the type: nothing given is accepted for an optional argument only
            if (type > 0 || !binding.optionalArguments[index])
                return index;
        }
        return -1;
    }

    private static boolean IsWhole(double value) {
        return value == Math.rint(value) && value >= -0x1p63 && value < 0x1p63;
    }

    // The message of an argument the signature refuses: the same words as the prelude for a name
    private String refusal(Binding binding, int index) {
        ScriptSignature.Parameter parameter = binding.arguments.get(index);
        int stackIndex = index + 1 + binding.offset;
        int type = natives.lua_type(state, stackIndex);
        String got;
        if (type <= 0) {
            got = "nil";
        } else if (type == LUA_TNUMBER && parameter.type() == EScriptType.INTEGER) {
            double value = natives.lua_tonumber(state, stackIndex);
            got = Double.isNaN(value) ? "nan" : Double.isInfinite(value) ? (value > 0 ? "inf" : "-inf")
                    : Double.toString(value);
        } else {
            got = natives.luaL_typename(state, stackIndex);
        }
        return binding.name + ": argument " + (index + 1) + " (" + parameter.name() + "): "
                + LuaBindings.Expected(parameter) + " expected, got " + got;
    }

    // A Lua error raised by the function of Java that returns this: the message after the file:line of the script,
    // at this level above the function of Java
    private int raise(int callerLevel, String message) {
        natives.lua_settop(state, 0);
        // The place as luaL_where gives it, or the nearest one left when a tail call of the script lost the line
        natives.luaJ_rawgeti(state, registry, place);
        natives.lua_pushinteger(state, callerLevel);
        pushString(message == null ? "error" : message);
        natives.lua_pcall(state, 2, 1, 0);
        return -1;
    }

    private static final byte RESULT_NONE = 0;
    private static final byte RESULT_NUMBER = 1;
    private static final byte RESULT_INTEGER = 2;
    private static final byte RESULT_BOOLEAN = 3;
    private static final byte RESULT_TEXT = 4;
    private static final byte RESULT_VALUE = 5;
    private static final byte RESULT_HANDLES = 6;

    // The kinds of the fields of a table TABLE, as the prelude writes them (flat_table)
    private static final int TABLE_BOOLEAN = 1;
    private static final int TABLE_INTEGER = 2;
    private static final int TABLE_NUMBER = 3;
    private static final int TABLE_STRING = 4;
    private static final int TABLE_ENTITY = 5;

    // The call of a function of Java by a script, one per level: the arguments are read on the stack, the results
    // are kept here and pushed once the function returned (it may call scripts in between)
    private final class HostFrame implements IHostCall {
        // Null outside of the call
        Binding binding;
        int given;
        byte[] kinds = new byte[4];
        double[] numbers = new double[4];
        long[] integers = new long[4];
        String[] texts = new String[4];
        // The handles of the result ENTITIES, written into the table out once the function returned
        long[] handles = new long[16];
        int handleCount;
        // The place of the result ENTITIES being filled, -1 for none
        int handlesPlace = -1;

        private Binding active() {
            if (binding == null)
                throw new IllegalStateException("The call of the function of Java is over: its arguments and its "
                        + "results are valid during the call only");
            return binding;
        }

        private void checkIndex(Binding called, int index) {
            if (index < 0 || index >= called.argumentTypes.length)
                throw new IllegalStateException(called.name + " reads the argument " + index + ": its signature "
                        + "declares " + called.argumentTypes.length);
        }

        // The index on the stack of an argument declared with one of these types
        private int argument(int index, EScriptType type, EScriptType other) {
            Binding called = active();
            checkIndex(called, index);
            EScriptType declared = called.argumentTypes[index];
            if (declared != type && declared != other)
                throw new IllegalStateException(called.name + " reads the argument " + index + " ("
                        + called.arguments.get(index).name() + ") as " + type + ": its signature declares "
                        + declared);
            return index + 1 + called.offset;
        }

        // Nil, or beyond what the script gave
        private boolean isNil(int stackIndex) {
            return natives.lua_type(state, stackIndex) <= 0;
        }

        @Override
        public boolean has(int index) {
            Binding called = active();
            checkIndex(called, index);
            return !isNil(index + 1 + called.offset);
        }

        @Override
        public long receiver() {
            // The Lua function of the method gave the handle of self
            return active().offset == 0 ? 0 : natives.lua_tointeger(state, 1);
        }

        @Override
        public double number(int index) {
            // 0 for nil
            return natives.lua_tonumber(state, argument(index, EScriptType.NUMBER, EScriptType.INTEGER));
        }

        @Override
        public double number(int index, double fallback) {
            int stackIndex = argument(index, EScriptType.NUMBER, EScriptType.INTEGER);
            return isNil(stackIndex) ? fallback : natives.lua_tonumber(state, stackIndex);
        }

        @Override
        public long integer(int index) {
            return natives.lua_tointeger(state, argument(index, EScriptType.INTEGER, EScriptType.INTEGER));
        }

        @Override
        public int intValue(int index) {
            long value = integer(index);
            if (value != (int) value)
                throw new ScriptException(binding.name + ": argument " + (index + 1) + " ("
                        + binding.arguments.get(index).name() + "): " + value + " is outside of the range of an int");
            return (int) value;
        }

        @Override
        public int intValue(int index, int fallback) {
            return isNil(argument(index, EScriptType.INTEGER, EScriptType.INTEGER)) ? fallback : intValue(index);
        }

        @Override
        public boolean bool(int index) {
            return natives.lua_toboolean(state, argument(index, EScriptType.BOOLEAN, EScriptType.BOOLEAN)) != 0;
        }

        @Override
        public boolean bool(int index, boolean fallback) {
            int stackIndex = argument(index, EScriptType.BOOLEAN, EScriptType.BOOLEAN);
            return isNil(stackIndex) ? fallback : natives.lua_toboolean(state, stackIndex) != 0;
        }

        @Override
        public String string(int index) {
            return text(argument(index, EScriptType.STRING, EScriptType.STRING));
        }

        @Override
        public long handle(int index) {
            // The Lua function (or the glue) gave the handle of the entity; 0 for nil
            return natives.lua_tointeger(state, argument(index, EScriptType.ENTITY, EScriptType.ENTITY));
        }

        @Override
        public ScriptTable table(int index) {
            // The Lua function of the signature gave its triples: name, kind, value (the handle of an entity)
            int stackIndex = argument(index, EScriptType.TABLE, EScriptType.TABLE);
            if (isNil(stackIndex))
                return null;
            growStack(2);
            MapProperties.Builder values = MapProperties.builder();
            List<String> entityNames = new ArrayList<>(0);
            long[] entityHandles = new long[0];
            for (int place = 1; ; place += 3) {
                natives.luaJ_rawgeti(state, stackIndex, place);
                if (natives.lua_type(state, -1) <= 0) {
                    natives.lua_pop(state, 1);
                    break;
                }
                String name = text(-1);
                natives.luaJ_rawgeti(state, stackIndex, place + 1);
                int kind = (int) natives.lua_tointeger(state, -1);
                natives.lua_pop(state, 2);
                natives.luaJ_rawgeti(state, stackIndex, place + 2);
                switch (kind) {
                    case TABLE_BOOLEAN:
                        values.bool(name, natives.lua_toboolean(state, -1) != 0);
                        break;
                    case TABLE_INTEGER:
                        values.integer(name, natives.lua_tointeger(state, -1));
                        break;
                    case TABLE_NUMBER:
                        values.decimal(name, natives.lua_tonumber(state, -1));
                        break;
                    case TABLE_STRING:
                        values.string(name, text(-1));
                        break;
                    case TABLE_ENTITY:
                        entityNames.add(name);
                        entityHandles = Arrays.copyOf(entityHandles, entityHandles.length + 1);
                        entityHandles[entityHandles.length - 1] = natives.lua_tointeger(state, -1);
                        break;
                    default:
                        natives.lua_pop(state, 1);
                        throw new IllegalStateException("A field of kind " + kind + " in the table of "
                                + binding.name);
                }
                natives.lua_pop(state, 1);
            }
            return new ScriptTable(values.build(), entityNames, entityHandles);
        }

        @Override
        public int symbol(int index) {
            // The Lua function replaced the name by its integer; 0 for nil
            return (int) natives.lua_tointeger(state, argument(index, EScriptType.SYMBOL, EScriptType.SYMBOL));
        }

        // The place of the next result, declared with one of these types (null: left out, whatever its type)
        private int next(EScriptType type, EScriptType other) {
            Binding called = active();
            if (given >= called.resultTypes.length)
                throw new IllegalStateException(called.name + " gives more results than the "
                        + called.resultTypes.length + " of its signature");
            EScriptType declared = called.resultTypes[given];
            if (type == null) {
                if (!called.optionalResults[given])
                    throw new IllegalStateException(called.name + " leaves out its result " + given + " ("
                            + called.results.get(given).name() + "), which its signature does not declare optional");
            } else if (declared != type && declared != other) {
                throw new IllegalStateException(called.name + " gives its result " + given + " ("
                        + called.results.get(given).name() + ") as " + type + ": its signature declares " + declared);
            }

            if (given == kinds.length) {
                int size = kinds.length * 2;
                kinds = Arrays.copyOf(kinds, size);
                numbers = Arrays.copyOf(numbers, size);
                integers = Arrays.copyOf(integers, size);
                texts = Arrays.copyOf(texts, size);
            }
            return given++;
        }

        @Override
        public void result(double value) {
            int place = next(EScriptType.NUMBER, EScriptType.NUMBER);
            kinds[place] = RESULT_NUMBER;
            numbers[place] = value;
        }

        @Override
        public void result(long value) {
            int place = next(EScriptType.INTEGER, EScriptType.NUMBER);
            kinds[place] = RESULT_INTEGER;
            integers[place] = value;
        }

        @Override
        public void result(boolean value) {
            int place = next(EScriptType.BOOLEAN, EScriptType.BOOLEAN);
            kinds[place] = RESULT_BOOLEAN;
            integers[place] = value ? 1 : 0;
        }

        @Override
        public void result(String value) {
            if (value == null) {
                resultNone();
                return;
            }

            int place = next(EScriptType.STRING, EScriptType.STRING);
            kinds[place] = RESULT_TEXT;
            texts[place] = value;
        }

        @Override
        public void resultSymbol(int symbol) {
            // The script reads a name: Lua keeps one string per short text, so nothing is allocated for a name
            // already met
            String name = symbols.name(symbol);
            int place = next(EScriptType.SYMBOL, EScriptType.SYMBOL);
            kinds[place] = RESULT_TEXT;
            texts[place] = name;
        }

        @Override
        public void resultHandle(long handle) {
            if (handle == 0) {
                resultNone();
                return;
            }

            int place = next(EScriptType.ENTITY, EScriptType.ENTITY);
            kinds[place] = RESULT_INTEGER;
            integers[place] = handle;
        }

        @Override
        public void resultHandles() {
            int place = next(EScriptType.ENTITIES, EScriptType.ENTITIES);
            kinds[place] = RESULT_HANDLES;
            handleCount = 0;
            handlesPlace = place;
        }

        @Override
        public void addHandle(long handle) {
            Binding called = active();
            if (handlesPlace < 0 || handlesPlace != given - 1)
                throw new IllegalStateException(called.name + " adds an entity without a result ENTITIES begun "
                        + "just before (resultHandles)");
            if (handle == 0)
                throw new IllegalArgumentException(called.name + " adds the handle 0 to its result ENTITIES");
            if (handleCount == handles.length)
                handles = Arrays.copyOf(handles, handles.length * 2);
            handles[handleCount++] = handle;
        }

        @Override
        public void resultNone() {
            kinds[next(null, null)] = RESULT_NONE;
        }

        // For the functions of the service itself: a value of a script as the next result, declared optional
        void resultValue(Ref value) {
            int place = next(null, null);
            kinds[place] = value == null ? RESULT_NONE : RESULT_VALUE;
            if (value != null)
                integers[place] = value.reference;
        }

        @Override
        public String where() {
            Binding called = active();
            // The path of the file, whole: Lua shortens a long one
            natives.luaJ_rawgeti(state, registry, place);
            natives.lua_pushinteger(state, called.callerLevel);
            natives.lua_pcall(state, 1, 1, 0);
            String where = text(-1);
            natives.lua_settop(state, -2);
            return where == null ? "" : where;
        }

        @Override
        public IScriptService service() {
            return LuaScriptService.this;
        }

        int pushResults() {
            Binding called = binding;
            for (int missing = given; missing < called.resultTypes.length; ++missing) {
                if (!called.optionalResults[missing])
                    throw new IllegalStateException(called.name + " gives " + given + " result(s): its signature "
                            + "declares " + called.resultTypes.length + ", and " + called.results.get(missing).name()
                            + " is not optional");
            }

            // Above the arguments, which Lua drops; what the calls of the function left is removed first
            if (dirty)
                natives.lua_settop(state, floor);
            if (given > UNCHECKED_STACK)
                growStack(given);
            for (int place = 0; place < given; ++place) {
                switch (kinds[place]) {
                    case RESULT_NUMBER:
                        natives.lua_pushnumber(state, numbers[place]);
                        break;
                    case RESULT_INTEGER:
                        natives.lua_pushinteger(state, integers[place]);
                        break;
                    case RESULT_BOOLEAN:
                        natives.lua_pushboolean(state, (int) integers[place]);
                        break;
                    case RESULT_TEXT:
                        pushString(texts[place]);
                        texts[place] = null;
                        break;
                    case RESULT_VALUE:
                        natives.luaJ_rawgeti(state, registry, (int) integers[place]);
                        break;
                    case RESULT_HANDLES:
                        // The handles into the table out (the Lua function of the signature empties what follows
                        // and makes the tables), then their count
                        for (int handle = 0; handle < handleCount; ++handle) {
                            natives.lua_pushinteger(state, handles[handle]);
                            natives.lua_rawseti(state, called.outIndex, handle + 1);
                        }
                        natives.lua_pushinteger(state, handleCount);
                        break;
                    default:
                        natives.lua_pushnil(state);
                        break;
                }
            }
            return given;
        }
    }

    private static final int CALL_BUILDING = 0;
    // The function was unusable when the call began: the arguments are ignored, invoke logs why
    private static final int CALL_DEAD = 1;
    private static final int CALL_RESULTS = 2;
    private static final int CALL_OVER = 3;

    // The call of a function of a script by Java, one per level: the function and the arguments are pushed as they
    // are given, the results stay on the stack until the next operation of the level
    private final class ScriptFrame implements IScriptCall {
        final int level;
        int serial;
        int handlerIndex;
        int phase = CALL_OVER;
        int arguments;
        int results;
        String unusable;

        ScriptFrame(int level) {
            this.level = level;
        }

        void begin(Function function) {
            if (lua == null || function.released) {
                unusable = lua == null ? "A script function is called after the script service was closed"
                        : "A released script function is called";
                phase = CALL_DEAD;
                return;
            }

            handlerIndex = openCall();
            serial = serials[level];
            dirty = true;
            natives.luaJ_rawgeti(state, registry, function.reference);
            arguments = 0;
            phase = CALL_BUILDING;
        }

        private boolean current() {
            return hostDepth == level && serials[level] == serial;
        }

        // False: the argument is ignored
        private boolean pushing() {
            if (phase == CALL_DEAD)
                return false;
            if (phase != CALL_BUILDING || !current())
                throw new IllegalStateException("No call is being built: an argument is given after call(), before "
                        + "invoke and before any other use of the script service");
            if (++arguments > UNCHECKED_STACK && (arguments - UNCHECKED_STACK) % STACK_GROWTH == 1)
                growStack(STACK_GROWTH + 2);
            return true;
        }

        @Override
        public IScriptCall arg(double value) {
            if (pushing())
                natives.lua_pushnumber(state, value);
            return this;
        }

        @Override
        public IScriptCall arg(long value) {
            if (pushing())
                natives.lua_pushinteger(state, value);
            return this;
        }

        @Override
        public IScriptCall arg(boolean value) {
            if (pushing())
                natives.lua_pushboolean(state, value ? 1 : 0);
            return this;
        }

        @Override
        public IScriptCall arg(String value) {
            if (value == null)
                return argNone();
            if (pushing())
                pushString(value);
            return this;
        }

        @Override
        public IScriptCall argSymbol(int symbol) {
            String name = symbols.name(symbol);
            if (pushing())
                pushString(name);
            return this;
        }

        @Override
        public IScriptCall arg(IScriptRef value) {
            if (!(value instanceof Ref) || ((Ref) value).service != LuaScriptService.this)
                throw new IllegalArgumentException("The script value given as an argument is not one of this "
                        + "script service");
            Ref given = (Ref) value;
            if (given.released)
                throw new IllegalArgumentException("The script value given as an argument is released");
            if (pushing())
                natives.luaJ_rawgeti(state, registry, given.reference);
            return this;
        }

        @Override
        public IScriptCall argNone() {
            if (pushing())
                natives.lua_pushnil(state);
            return this;
        }

        @Override
        public boolean invoke() {
            return invoke(0);
        }

        @Override
        public boolean invoke(int kept) {
            if (kept < 0)
                throw new IllegalArgumentException("A call keeps " + kept + " results");
            checkThread();
            if (phase == CALL_DEAD) {
                phase = CALL_OVER;
                // The reason of the failure for the caller (a script of an entity disabled with it)
                lastError = unusable;
                Logger.Error(Logger.CATEGORY_SCRIPTS, unusable);
                return false;
            }
            if (phase != CALL_BUILDING || !current())
                throw new IllegalStateException("No call is being built: invoke comes once after call(), before any "
                        + "other use of the script service");

            phase = CALL_OVER;
            // Lua asks the room of the results kept to who calls
            if (kept > UNCHECKED_STACK)
                growStack(kept);
            if (!protectedCall(handlerIndex, arguments, kept)) {
                dirty = false;
                logFailure();
                return false;
            }

            results = kept;
            phase = CALL_RESULTS;
            if (kept == 0) {
                // Nothing to read: the stack of the level 0 is already at its handler
                if (level != 0)
                    closeCall();
                dirty = false;
            }
            return true;
        }

        // The index on the stack of a result
        private int result(int index) {
            if (phase != CALL_RESULTS || !current())
                throw new IllegalStateException("No result to read: the call failed, was not invoked, or the script "
                        + "service was used since");
            if (index < 0 || index >= results)
                throw new IndexOutOfBoundsException("Result " + index + " of a call that keeps " + results);
            return handlerIndex + 1 + index;
        }

        @Override
        public boolean isNone(int index) {
            return natives.lua_type(state, result(index)) <= 0;
        }

        @Override
        public double number(int index) {
            return natives.lua_tonumber(state, result(index));
        }

        @Override
        public long integer(int index) {
            return natives.lua_tointeger(state, result(index));
        }

        @Override
        public boolean bool(int index) {
            int stackIndex = result(index);
            return natives.lua_type(state, stackIndex) == LUA_TBOOLEAN
                    && natives.lua_toboolean(state, stackIndex) != 0;
        }

        @Override
        public String string(int index) {
            return text(result(index));
        }

        @Override
        public IScriptRef ref(int index) {
            int stackIndex = result(index);
            int type = natives.lua_type(state, stackIndex);
            if (type <= 0)
                return null;

            natives.lua_pushvalue(state, stackIndex);
            int reference = natives.luaL_ref(state, registry);
            ++liveReferences;
            return type == LUA_TFUNCTION ? new Function(LuaScriptService.this, reference)
                    : new Ref(LuaScriptService.this, reference);
        }
    }

    private IScriptCall call(Function function) {
        checkThread();
        while (scriptFrames.size() <= hostDepth)
            scriptFrames.add(new ScriptFrame(scriptFrames.size()));
        ScriptFrame frame = scriptFrames.get(hostDepth);
        frame.begin(function);
        return frame;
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
            logFailure();
            return null;
        }
        if (natives.lua_isfunction(state, -1) == 0) {
            closeCall();
            return null;
        }

        int reference = natives.luaL_ref(state, registry);
        closeCall();
        ++liveReferences;
        return new Function(this, reference);
    }

    private boolean invoke(Function function) {
        checkThread();
        if (lua == null || function.released) {
            lastError = lua == null ? "A script function is called after the script service was closed"
                    : "A released script function is called";
            Logger.Error(Logger.CATEGORY_SCRIPTS, lastError);
            return false;
        }

        int call = openCall();
        natives.luaJ_rawgeti(state, registry, function.reference);
        if (!protectedCall(call, 0, 0)) {
            logFailure();
            return false;
        }
        // Without result nor pushed handler, the stack is already clean
        if (hostDepth != 0)
            closeCall();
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
        public IScriptCall call() {
            return service.call(this);
        }

        @Override
        public boolean invoke() {
            return service.invoke(this);
        }
    }
}
