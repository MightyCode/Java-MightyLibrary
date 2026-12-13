package io.github.mightycode.mightylib.scripting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * What a function of Java registered for the scripts takes and returns: named and typed arguments, named and typed
 * results, a description. The arguments are checked against it before the function runs; the documentation of the
 * functions is written from it. Immutable: each method returns a new signature.
 *
 * <pre>{@code
 * ScriptSignature.of("Plays a sound, returns its length in seconds")
 *         .argument("name", EScriptType.SYMBOL)
 *         .optional("volume", EScriptType.NUMBER)
 *         .returns("length", EScriptType.NUMBER);
 * }</pre>
 */
public final class ScriptSignature {
    private static final Pattern NAME = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*");

    /** An argument or a result of a {@link ScriptSignature}. */
    public static final class Parameter {
        private final String name;
        private final EScriptType type;
        private final boolean optional;

        private Parameter(String name, EScriptType type, boolean optional) {
            this.name = name;
            this.type = type;
            this.optional = optional;
        }

        public String name() {
            return name;
        }

        public EScriptType type() {
            return type;
        }

        /** The script may give no value ({@code nil}); for a result, the function may return none. */
        public boolean optional() {
            return optional;
        }

        @Override
        public String toString() {
            return name + (optional ? "?" : "") + ": " + type.label();
        }
    }

    private final String description;
    private final List<Parameter> arguments;
    private final List<Parameter> results;

    private ScriptSignature(String description, List<Parameter> arguments, List<Parameter> results) {
        this.description = description;
        this.arguments = Collections.unmodifiableList(arguments);
        this.results = Collections.unmodifiableList(results);
    }

    /**
     * A function without argument nor result.
     *
     * @param description what the function does, in one sentence: shown in the documentation of the functions
     */
    public static ScriptSignature of(String description) {
        Objects.requireNonNull(description, "description");
        return new ScriptSignature(description, new ArrayList<>(), new ArrayList<>());
    }

    /**
     * With one more argument, required.
     *
     * @throws IllegalArgumentException for a name that is not an identifier or already taken, or after an optional
     *                                  argument
     */
    public ScriptSignature argument(String name, EScriptType type) {
        if (!arguments.isEmpty() && arguments.get(arguments.size() - 1).optional)
            throw new IllegalArgumentException("The argument " + name + " is required after an optional one");
        return new ScriptSignature(description, With(arguments, name, type, false, "argument"), results);
    }

    /**
     * With one more argument the script may leave out: every argument after it is optional too.
     *
     * @throws IllegalArgumentException for a name that is not an identifier or already taken
     */
    public ScriptSignature optional(String name, EScriptType type) {
        return new ScriptSignature(description, With(arguments, name, type, true, "argument"), results);
    }

    /**
     * With one more result ({@code local x, y = f()}).
     *
     * @throws IllegalArgumentException for a name that is not an identifier or already taken
     */
    public ScriptSignature returns(String name, EScriptType type) {
        return new ScriptSignature(description, arguments, With(results, name, type, false, "result"));
    }

    /** With one more result the function may leave out ({@code nil}). */
    public ScriptSignature returnsOptional(String name, EScriptType type) {
        return new ScriptSignature(description, arguments, With(results, name, type, true, "result"));
    }

    private static List<Parameter> With(List<Parameter> parameters, String name, EScriptType type, boolean optional,
                                        String kind) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        if (!NAME.matcher(name).matches())
            throw new IllegalArgumentException("The name of the " + kind + " ->" + name + "<- is not an identifier");
        for (Parameter parameter : parameters) {
            if (parameter.name.equals(name))
                throw new IllegalArgumentException("Two " + kind + "s are named " + name);
        }

        List<Parameter> extended = new ArrayList<>(parameters);
        extended.add(new Parameter(name, type, optional));
        return extended;
    }

    public String description() {
        return description;
    }

    /** In their order; unmodifiable. */
    public List<Parameter> arguments() {
        return arguments;
    }

    /** In their order; unmodifiable. */
    public List<Parameter> results() {
        return results;
    }

    /** {@code (name: string, volume?: number) -> length: number} */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("(");
        Join(text, arguments);
        text.append(')');
        if (!results.isEmpty()) {
            text.append(" -> ");
            Join(text, results);
        }
        return text.toString();
    }

    private static void Join(StringBuilder text, List<Parameter> parameters) {
        for (int index = 0; index < parameters.size(); ++index) {
            if (index > 0)
                text.append(", ");
            text.append(parameters.get(index));
        }
    }
}
