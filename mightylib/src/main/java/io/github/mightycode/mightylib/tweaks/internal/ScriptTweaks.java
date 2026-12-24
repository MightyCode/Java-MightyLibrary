package io.github.mightycode.mightylib.tweaks.internal;

import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.StringTweak;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The module {@code tweaks} of the scripts: the values of a script the debug tools change, read by the script as the
 * fields of a table the engine keeps up to date ({@code local T = tweaks.declare { speed = 9 }}), its monitors and
 * its buttons. One group of tweaks per script file ({@code script.<name>}), whose place is the line of the
 * declaration; made again at each version of the script, its values changed by hand kept ({@link TweakGroup#replace});
 * given back to the version that runs when the new one fails; closed when the script is unloaded, or when a new version
 * declares nothing. Written in Lua by its glue ({@link #GLUE_PATH}).
 */
public final class ScriptTweaks {
    public static final String MODULE = "tweaks";
    /** The glue in the sources of the engine. */
    public static final String GLUE_PATH = "assets/mightylib/scripting/tweaks.lua";
    private static final String GLUE_FILE = "mightylib/scripting/tweaks.lua";
    // The kinds of the values, as the glue gives them
    private static final int FLOAT = 0;
    private static final int INT = 1;
    private static final int BOOL = 2;
    private static final int STRING = 3;

    private ScriptTweaks() {}

    /** Registers the module tweaks and its glue. */
    public static void Register(ScriptingSection scripting) {
        scripting.module(MODULE)
                .scriptFunction("declare", ScriptSignature.of("Declares the values of the script the debug tools "
                                + "change (command tweak, window, page), once at the top of its file: name = "
                                + "default (number, boolean, string) or name = { default, min =, max =, step =, int "
                                + "= true, choices = { ... }, description = }. Returns the table of the values, kept "
                                + "up to date by the engine, read only; a value changed by hand stays across the "
                                + "reloads of the script").argument("values", EScriptType.TABLE)
                                .returns("values", EScriptType.TABLE))
                .scriptFunction("watch", ScriptSignature.of("A value of the script the debug tools show, read "
                                + "by the function when they show it (after tweaks.declare, at the top of the file)")
                        .argument("name", EScriptType.STRING).argument("read", EScriptType.FUNCTION))
                .scriptFunction("button", ScriptSignature.of("An action of the script the debug tools run on the "
                                + "main thread (after tweaks.declare, at the top of the file)")
                        .argument("name", EScriptType.STRING).argument("action", EScriptType.FUNCTION))
                .glue(new ModuleGlue(GLUE_FILE, ScriptTweaks::ReadGlue, HostFunctions(), State::Loaded));
    }

    private static byte[] ReadGlue() {
        try (InputStream input = ScriptTweaks.class.getResourceAsStream("/" + GLUE_PATH)) {
            if (input == null)
                throw new IllegalStateException("The glue of the module tweaks " + GLUE_PATH + " is not in the engine");
            return input.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("The glue of the module tweaks " + GLUE_PATH + " cannot be read", e);
        }
    }

    /** The name of the group of a script file: {@code scripts/demo/platformer/lever.lua} gives
     * {@code script.demo.platformer.lever}. */
    public static String GroupName(String file) {
        String name = file;
        if (name.startsWith("scripts/"))
            name = name.substring("scripts/".length());
        if (name.endsWith(".lua"))
            name = name.substring(0, name.length() - ".lua".length());
        StringBuilder made = new StringBuilder("script");
        for (String part : name.toLowerCase(Locale.ROOT).split("/")) {
            if (part.isEmpty())
                continue;
            made.append('.');
            for (int i = 0; i < part.length(); ++i) {
                char c = part.charAt(i);
                boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
                made.append(allowed ? c : '_');
            }
        }
        return made.toString();
    }

    private static List<HostFunction> HostFunctions() {
        return List.of(
                Host("group", ScriptSignature.of("The group of a file at the line of its declaration")
                        .argument("file", EScriptType.STRING).argument("line", EScriptType.INTEGER)
                        .returns("group", EScriptType.INTEGER), call -> State.Of(call).group(call)),
                Host("value", ScriptSignature.of("A value of the group, its current value returned")
                        .argument("group", EScriptType.INTEGER).argument("name", EScriptType.STRING)
                        .argument("kind", EScriptType.INTEGER).argument("number", EScriptType.NUMBER)
                        .argument("flag", EScriptType.BOOLEAN).argument("text", EScriptType.STRING)
                        .argument("description", EScriptType.STRING).optional("min", EScriptType.NUMBER)
                        .optional("max", EScriptType.NUMBER).optional("step", EScriptType.NUMBER)
                        .optional("choices", EScriptType.STRING)
                        // The current value, at the place of its kind
                        .returnsOptional("number", EScriptType.NUMBER).returnsOptional("integer", EScriptType.INTEGER)
                        .returnsOptional("flag", EScriptType.BOOLEAN).returnsOptional("text", EScriptType.STRING),
                        call -> State.Of(call).value(call)),
                Host("watch", ScriptSignature.of("A monitor of the group").argument("group", EScriptType.INTEGER)
                        .argument("name", EScriptType.STRING), call -> State.Of(call).watch(call)),
                Host("button", ScriptSignature.of("A button of the group").argument("group", EScriptType.INTEGER)
                        .argument("name", EScriptType.STRING), call -> State.Of(call).button(call)));
    }

    private static HostFunction Host(String name, ScriptSignature signature,
                                     IHostFunction body) {
        return new HostFunction("host", name, signature, body, "mightylib");
    }

    // The groups of the scripts of one service, main thread
    private static final class State implements LuaScriptService.IFileListener {
        private final LuaScriptService service;
        private final IScriptFunction set;
        private final IScriptFunction read;
        private final IScriptFunction press;
        private final IScriptFunction forget;
        // The groups by their integer, and the integer of the group of each file
        private final Map<Integer, TweakGroup> groups = new HashMap<>();
        private final Map<String, Integer> byFile = new HashMap<>();
        // The files running that declared their group
        private final Set<String> declaring = new HashSet<>();
        // By file running, the integer of the group its new version replaced: dropped when the run succeeds, given
        // back when it fails
        private final Map<String, Integer> replaced = new HashMap<>();
        private int next;

        private State(LuaScriptService service, IScriptRef glue) {
            this.service = service;
            set = glue.function("set");
            read = glue.function("read");
            press = glue.function("press");
            forget = glue.function("forget");
        }

        static void Loaded(IScriptService service, IScriptRef glue) {
            if (!(service instanceof LuaScriptService))
                throw new IllegalStateException("The module tweaks runs in the Lua service, not " + service);
            LuaScriptService lua = (LuaScriptService) service;
            State state = new State(lua, glue);
            lua.attach(State.class, state);
            lua.addFileListener(state);
        }

        static State Of(IHostCall call) {
            State state = ((LuaScriptService) call.service()).attachment(State.class);
            if (state == null)
                throw new IllegalStateException("The module tweaks is not loaded in this service");
            return state;
        }

        // Groups

        void group(IHostCall call) {
            String file = call.string(0);
            String site = file + ":" + call.integer(1);
            boolean first = declaring.add(file);
            Integer previous = byFile.get(file);
            TweakGroup made;
            if (previous != null) {
                made = groups.get(previous).replace();
                if (first)
                    replaced.put(file, previous);
                else
                    drop(previous);
            } else {
                made = Tweaks.group(GroupName(file));
            }
            made.declaringAt(site);
            int index = ++next;
            groups.put(index, made);
            byFile.put(file, index);
            call.result((long) index);
        }

        private TweakGroup groupOf(IHostCall call) {
            TweakGroup group = groups.get(call.intValue(0));
            if (group == null)
                throw new IllegalStateException("No group of tweaks " + call.intValue(0));
            return group;
        }

        void value(IHostCall call) {
            TweakGroup group = groupOf(call);
            int index = call.intValue(0);
            String name = call.string(1);
            int kind = call.intValue(2);
            String description = call.string(6);
            try {
                Tweak<?> tweak;
                switch (kind) {
                    case FLOAT: {
                        FloatTweak value = group.floatValue(name, (float) call.number(3));
                        if (call.has(7) || call.has(8))
                            value.range(call.has(7) ? (float) call.number(7) : -Float.MAX_VALUE,
                                    call.has(8) ? (float) call.number(8) : Float.MAX_VALUE);
                        if (call.has(9))
                            value.step((float) call.number(9));
                        tweak = value.onChange(() -> set(index, name, (double) value.get()));
                        call.result((double) value.get());
                        break;
                    }
                    case INT: {
                        IntTweak value = group.intValue(name, (int) call.number(3));
                        if (call.has(7) || call.has(8))
                            value.range(call.has(7) ? (int) call.number(7) : Integer.MIN_VALUE,
                                    call.has(8) ? (int) call.number(8) : Integer.MAX_VALUE);
                        if (call.has(9))
                            value.step((int) call.number(9));
                        tweak = value.onChange(() -> set(index, name, (long) value.get()));
                        call.resultNone();
                        call.result((long) value.get());
                        break;
                    }
                    case BOOL: {
                        BoolTweak value = group.boolValue(name, call.bool(4));
                        tweak = value.onChange(() -> set(index, name, value.get()));
                        call.resultNone();
                        call.resultNone();
                        call.result(value.get());
                        break;
                    }
                    case STRING: {
                        StringTweak value = group.stringValue(name, call.string(5));
                        if (call.has(10))
                            value.oneOf(call.string(10).split("\n", -1));
                        tweak = value.onChange(() -> set(index, name, value.get()));
                        call.resultNone();
                        call.resultNone();
                        call.resultNone();
                        call.result(value.get());
                        break;
                    }
                    default:
                        throw new IllegalStateException("Unknown kind of tweak " + kind);
                }
                if (!description.isEmpty())
                    tweak.describe(description);
            } catch (IllegalArgumentException | IllegalStateException e) {
                // A name, bounds or choices refused: an error of the script, at its line
                throw new ScriptException("tweaks.declare: " + name + ": " + e.getMessage());
            }
        }

        void watch(IHostCall call) {
            TweakGroup group = groupOf(call);
            int index = call.intValue(0);
            String name = call.string(1);
            try {
                group.watchText(name, () -> read(index, name));
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new ScriptException("tweaks.watch: " + e.getMessage());
            }
        }

        void button(IHostCall call) {
            TweakGroup group = groupOf(call);
            int index = call.intValue(0);
            String name = call.string(1);
            try {
                group.button(name, () -> press(index, name));
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw new ScriptException("tweaks.button: " + e.getMessage());
            }
        }

        // Calls of the glue

        private IScriptCall setCall(int index, String name) {
            return set.call().arg((long) index).arg(name);
        }

        private void set(int index, String name, double value) {
            setCall(index, name).arg(value).invoke();
        }

        private void set(int index, String name, long value) {
            setCall(index, name).arg(value).invoke();
        }

        private void set(int index, String name, boolean value) {
            setCall(index, name).arg(value).invoke();
        }

        private void set(int index, String name, String value) {
            setCall(index, name).arg(value).invoke();
        }

        private String read(int index, String name) {
            IScriptCall call = read.call().arg((long) index).arg(name);
            if (!call.invoke(1))
                throw new IllegalStateException(service.lastError());
            return call.string(0);
        }

        private void press(int index, String name) {
            if (!press.call().arg((long) index).arg(name).invoke())
                Logger.Error(Logger.CATEGORY_SCRIPTS, "The button " + name + " of a script failed: "
                        + service.lastError());
        }

        private void forget(int index) {
            forget.call().arg((long) index).invoke();
        }

        // The group of a file closed: the file is unloaded, or its new version declares nothing
        private void close(String file) {
            Integer index = byFile.remove(file);
            if (index != null)
                drop(index);
        }

        private void drop(int index) {
            TweakGroup group = groups.remove(index);
            if (group != null)
                group.close();
            forget(index);
        }

        // The group a version that failed declared goes, the one it replaced is the group of the file again
        private void giveBack(String file, int previous) {
            Integer failed = byFile.put(file, previous);
            TweaksAccess.tweaks().takeBack(groups.get(previous), groups.get(failed));
            drop(failed);
        }

        // Files

        @Override
        public void running(String file) {
            // Its first declaration says what it replaces
        }

        @Override
        public void ran(String file, boolean ok) {
            boolean declared = declaring.remove(file);
            Integer previous = replaced.remove(file);
            if (ok && previous != null)
                drop(previous);
            else if (!ok && previous != null)
                giveBack(file, previous);
            // A new version that declares nothing; a first version that fails after its declaration (no script
            // runs it)
            else if (ok != declared)
                close(file);
        }

        @Override
        public void unloaded(String file) {
            close(file);
        }

        // The groups held, by file (tests)
        int count() {
            return byFile.size();
        }
    }

    /** The number of scripts whose group of tweaks the service holds, 0 without the module (tests). */
    public static int GroupCount(IScriptService service) {
        if (!(service instanceof LuaScriptService))
            return 0;
        State state = ((LuaScriptService) service).attachment(State.class);
        return state == null ? 0 : state.count();
    }
}
