package io.github.mightycode.mightylib.options.internal;

import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionType;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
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
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The module {@code options} of the scripts: the options of the player, read only (a menu in Java changes them).
 * Written in Lua by its glue ({@link #GLUE_PATH}): the type of the value depends on the option, which a signature
 * cannot say.
 */
public final class ScriptOptions {
    public static final String MODULE = "options";
    /** The glue in the sources of the engine. */
    public static final String GLUE_PATH = "assets/mightylib/scripting/options.lua";
    private static final String GLUE_FILE = "mightylib/scripting/options.lua";

    // What a script receives, by the values of the option (the integers the glue compares)
    private static final long FLAG = 1;
    private static final long INTEGER = 2;
    private static final long NUMBER = 3;
    private static final long TEXT = 4;

    // An option a script named, and its last number: a decimal of the script (0.35), not the nearest float of Java
    private static final class Named {
        final Option<?> option;
        private Object read;
        private double number;

        Named(Option<?> option) {
            this.option = option;
        }

        double number(Object value) {
            if (value != read) {
                number = Double.parseDouble(value.toString());
                read = value;
            }
            return number;
        }
    }

    private final Supplier<EngineOptions> options;
    // The options the scripts named, at the place the glue keeps: no name read again at each call
    private final List<Named> named = new ArrayList<>();

    private ScriptOptions(Supplier<EngineOptions> options) {
        this.options = Objects.requireNonNull(options, "options");
    }

    /**
     * Registers the module options and its glue.
     *
     * @param options the options the scripts read, asked at each call
     */
    public static void Register(ScriptingSection scripting, Supplier<EngineOptions> options) {
        scripting.module(MODULE)
                .scriptFunction("get", ScriptSignature.of("The value the player gave to the option of this identifier "
                                + "(\"game:subtitles\"), its default until then: a boolean, a number, or the name of the "
                                + "choice. A script reads the options, a menu changes them")
                        .argument("option", EScriptType.STRING).returns("value", EScriptType.VALUE))
                .glue(new ModuleGlue(GLUE_FILE, ScriptOptions::ReadGlue, new ScriptOptions(options).hostFunctions(),
                        (service, glue) -> glue.release()));
    }

    private static byte[] ReadGlue() {
        try (InputStream input = ScriptOptions.class.getResourceAsStream("/" + GLUE_PATH)) {
            if (input == null)
                throw new IllegalStateException("The glue of the module options " + GLUE_PATH + " is not in the engine");
            return input.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("The glue of the module options " + GLUE_PATH + " cannot be read", e);
        }
    }

    private List<HostFunction> hostFunctions() {
        return List.of(
                Host("find", ScriptSignature.of("The place of the option of this identifier, and what its value is")
                        .argument("name", EScriptType.STRING).returns("place", EScriptType.INTEGER)
                        .returns("kind", EScriptType.INTEGER), this::find),
                Host("flag", Value("A boolean", EScriptType.BOOLEAN), call -> call.result((boolean) value(call))),
                Host("integer", Value("An integer", EScriptType.INTEGER),
                        call -> call.result(((Number) value(call)).longValue())),
                Host("number", Value("A number", EScriptType.NUMBER),
                        call -> call.result(named.get(call.intValue(0)).number(value(call)))),
                Host("text", Value("The name of a choice", EScriptType.STRING),
                        call -> call.result(Text(named.get(call.intValue(0)).option, options.get()))));
    }

    private static ScriptSignature Value(String description, EScriptType type) {
        return ScriptSignature.of(description).argument("place", EScriptType.INTEGER).returns("value", type);
    }

    private static HostFunction Host(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("host", name, signature, body, Identifier.ENGINE_NAMESPACE);
    }

    private Object value(IHostCall call) {
        return options.get().get(named.get(call.intValue(0)).option);
    }

    // The text of the file of the player when it is one (the name of a choice), else the one the player reads
    private static <T> String Text(Option<T> option, EngineOptions options) {
        OptionType<T> type = option.type();
        T value = options.get(option);
        Object written = type.write(value);
        return written instanceof String ? (String) written : type.format(value);
    }

    private void find(IHostCall call) {
        String name = call.string(0);
        Identifier identifier;
        try {
            identifier = Identifier.parse(name);
        } catch (IllegalArgumentException e) {
            throw new ScriptException("options.get: the option ->" + name + "<- is not an identifier "
                    + "(\"game:subtitles\")");
        }
        for (Option<?> option : options.get().list()) {
            if (option.identifier().equals(identifier)) {
                call.result((long) named.size());
                call.result(Kind(option.type().valueClass()));
                named.add(new Named(option));
                return;
            }
        }
        throw new ScriptException("options.get: no option " + name + " (the command \"option list\" gives them)");
    }

    private static long Kind(Class<?> values) {
        if (values == Boolean.class)
            return FLAG;
        if (values == Integer.class || values == Long.class)
            return INTEGER;
        return Number.class.isAssignableFrom(values) ? NUMBER : TEXT;
    }
}
