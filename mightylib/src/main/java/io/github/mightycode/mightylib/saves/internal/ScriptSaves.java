package io.github.mightycode.mightylib.saves.internal;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.IHostFunction;
import io.github.mightycode.mightylib.scripting.ModuleGlue;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptSignature;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The module {@code save} of the scripts: the values of the save played ({@link GameSave#section}), by their full
 * identifier. Written in Lua by its glue ({@link #GLUE_PATH}): the type of a value is the one it was written with, which
 * a signature cannot say.
 */
public final class ScriptSaves {
    public static final String MODULE = "save";
    /** The glue in the sources of the engine. */
    public static final String GLUE_PATH = "assets/mightylib/scripting/save.lua";
    private static final String GLUE_FILE = "mightylib/scripting/save.lua";

    // A value a script named: its section, its key in it, and the values of the section in the save last seen
    private static final class Named {
        final String namespace;
        final String key;
        // What precedes the key in the errors of a writing
        final String setting;
        SavedValues values;
        int saveNumber;

        Named(String namespace, String key) {
            this.namespace = namespace;
            this.key = key;
            setting = "save.set: " + namespace + ":";
        }
    }

    private final Supplier<GameSaves> saves;
    private final Supplier<? extends Collection<String>> namespaces;
    // The values the scripts named, at the place the glue keeps: no name read again at each call
    private final List<Named> named = new ArrayList<>();
    // The save last seen and its number: another one played has its own sections
    private GameSave seen;
    private int saveNumber;

    private ScriptSaves(Supplier<GameSaves> saves, Supplier<? extends Collection<String>> namespaces) {
        this.saves = Objects.requireNonNull(saves, "saves");
        this.namespaces = Objects.requireNonNull(namespaces, "namespaces");
    }

    /**
     * Registers the module save and its glue.
     *
     * @param saves      the saves whose current one the scripts read, asked at each call
     * @param namespaces those of the plugins, the only sections a script reaches: a wrong name makes no section
     */
    public static void Register(ScriptingSection scripting, Supplier<GameSaves> saves,
                                Supplier<? extends Collection<String>> namespaces) {
        scripting.module(MODULE)
                .scriptFunction("get", ScriptSignature.of("The value kept in the save under this identifier "
                                + "(\"game:gems\", the namespace of the game or of a mod, then any name), nil for none; an "
                                + "error without save played")
                        .argument("name", EScriptType.STRING).returns("value", EScriptType.VALUE))
                .scriptFunction("set", ScriptSignature.of("Keeps a value in the save played (a boolean, a number, a "
                                + "text), nil takes it out; it is on the disk at the next writing of the save")
                        .argument("name", EScriptType.STRING).argument("value", EScriptType.VALUE))
                .scriptFunction("exists", ScriptSignature.of("Whether a save is played (none in a menu, in a scene "
                        + "started alone)").returns("exists", EScriptType.BOOLEAN))
                .glue(new ModuleGlue(GLUE_FILE, ScriptSaves::ReadGlue, new ScriptSaves(saves, namespaces)
                        .hostFunctions(), (service, glue) -> glue.release()));
    }

    private static byte[] ReadGlue() {
        try (InputStream input = ScriptSaves.class.getResourceAsStream("/" + GLUE_PATH)) {
            if (input == null)
                throw new IllegalStateException("The glue of the module save " + GLUE_PATH + " is not in the engine");
            return input.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("The glue of the module save " + GLUE_PATH + " cannot be read", e);
        }
    }

    private List<HostFunction> hostFunctions() {
        return List.of(
                Host("find", ScriptSignature.of("The place of the value of this identifier")
                        .argument("name", EScriptType.STRING).argument("set", EScriptType.BOOLEAN)
                        .returns("place", EScriptType.INTEGER), this::find),
                Host("get", ScriptSignature.of("The value: its kind, its integer, its number or its text")
                                .argument("place", EScriptType.INTEGER).returns("kind", EScriptType.INTEGER)
                                .returns("integer", EScriptType.INTEGER).returns("number", EScriptType.NUMBER)
                                .returnsOptional("text", EScriptType.STRING),
                        call -> {
                            Named one = named.get(call.intValue(0));
                            ScriptValues.Give(call, values(one, "save.get").get(one.key));
                        }),
                Host("set", ScriptSignature.of("Writes the value").argument("place", EScriptType.INTEGER)
                                .argument("kind", EScriptType.INTEGER).argument("integer", EScriptType.INTEGER)
                                .argument("number", EScriptType.NUMBER).optional("text", EScriptType.STRING),
                        call -> {
                            Named one = named.get(call.intValue(0));
                            ScriptValues.Take(call, 1, values(one, "save.set"), one.key, one.setting);
                        }),
                Host("exists", ScriptSignature.of("Whether a save is played").returns("exists", EScriptType.BOOLEAN),
                        call -> call.result(saves.get().hasCurrent())));
    }

    private static HostFunction Host(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("host", name, signature, body, Identifier.ENGINE_NAMESPACE);
    }

    // The values of the section in the save played
    private SavedValues values(Named one, String function) {
        GameSaves slots = saves.get();
        if (!slots.hasCurrent())
            throw new ScriptException(function + ": no save is played (save.exists() tells it)");

        GameSave save = slots.current();
        if (save != seen) {
            seen = save;
            ++saveNumber;
        }
        if (one.saveNumber != saveNumber) {
            one.values = save.section(one.namespace).values();
            one.saveNumber = saveNumber;
        }
        return one.values;
    }

    private void find(IHostCall call) {
        String name = call.string(0), function = call.bool(1) ? "save.set" : "save.get";
        int separator = name.indexOf(':');
        if (separator <= 0 || separator == name.length() - 1)
            throw new ScriptException(function + ": ->" + name + "<- is not an identifier (\"game:gems\")");
        String namespace = name.substring(0, separator);
        Collection<String> known = namespaces.get();
        if (!known.contains(namespace))
            throw new ScriptException(function + ": no plugin has the namespace of " + name + " (" + String.join(", ",
                    known) + ")");

        call.result(named.size());
        named.add(new Named(namespace, name.substring(separator + 1)));
    }
}
