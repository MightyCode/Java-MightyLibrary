package io.github.mightycode.mightylib.scenes;

import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The words a registered scene accepts from the command scene, in their order: the required ones first, then the
 * optional ones, each with its name, its type (Arguments: integer, oneOf, suggest...) and its description. The command
 * completes them, refuses a word its type refuses or a missing required word before the scene changes, and gives the
 * words as typed: the scene reads them with args(). Immutable: required and optional give a new list.
 * <pre>{@code
 * SceneArguments.create()
 *         .required("room", Arguments.oneOf(Rooms::names), "The room to enter")
 *         .optional("arrival", Arguments.integer(1, 9), "The arrival point, 1 by default")
 * }</pre>
 * A scene registered without arguments takes any words; one registered with SceneArguments.create() takes none. The
 * code that changes the scene itself (setNewScene, requestSceneChange) is never checked.
 */
public final class SceneArguments {
    /** An argument of a scene: its name, its type, its description, required or not. */
    public static final class Argument {
        private final String name;
        private final ArgumentType<?> type;
        private final String description;
        private final boolean required;

        private Argument(String name, ArgumentType<?> type, String description, boolean required) {
            this.name = name;
            this.type = type;
            this.description = description;
            this.required = required;
        }

        public String name() { return name; }

        // Reads and completes the word; the scene still receives the word as typed
        public ArgumentType<?> type() { return type; }

        public String description() { return description; }

        public boolean isRequired() { return required; }

        // <name> when required, [name] when optional
        public String usage() {
            return required ? "<" + name + ">" : "[" + name + "]";
        }

        @Override
        public String toString() { return usage(); }
    }

    private static final SceneArguments NONE = new SceneArguments(Collections.emptyList());

    private final List<Argument> arguments;

    private SceneArguments(List<Argument> arguments) {
        this.arguments = arguments;
    }

    // No argument: the command refuses any word given to the scene
    public static SceneArguments create() {
        return NONE;
    }

    /**
     * A new list with this required argument at its end.
     * @throws IllegalArgumentException if the name is empty, has a space or is taken, the description is empty, the
     *                                  type takes the rest of the line (Arguments.text), or an optional argument is
     *                                  before it
     */
    public SceneArguments required(String name, ArgumentType<?> type, String description) {
        if (!arguments.isEmpty() && !arguments.get(arguments.size() - 1).required)
            throw new IllegalArgumentException("The required argument " + name
                    + " can't follow an optional one: the required arguments come first");
        return with(name, type, description, true);
    }

    /**
     * A new list with this optional argument at its end: only optional arguments can follow it.
     * @throws IllegalArgumentException if the name is empty, has a space or is taken, the description is empty, or the
     *                                  type takes the rest of the line (Arguments.text)
     */
    public SceneArguments optional(String name, ArgumentType<?> type, String description) {
        return with(name, type, description, false);
    }

    private SceneArguments with(String name, ArgumentType<?> type, String description, boolean required) {
        if (name == null || name.isEmpty() || name.chars().anyMatch(Character::isWhitespace))
            throw new IllegalArgumentException("The name of an argument of a scene is a word, got ->" + name + "<-");
        Objects.requireNonNull(type, "type of the argument " + name);
        if (description == null || description.isEmpty())
            throw new IllegalArgumentException("The argument " + name + " of a scene needs a description");
        if (type.isGreedy())
            throw new IllegalArgumentException("The argument " + name + " of a scene reads one word: its type can't"
                    + " take the rest of the line (" + type.describe() + ")");
        for (Argument argument : arguments) {
            if (argument.name.equals(name))
                throw new IllegalArgumentException("Two arguments of a scene are named " + name);
        }

        List<Argument> list = new ArrayList<>(arguments);
        list.add(new Argument(name, type, description, required));
        return new SceneArguments(Collections.unmodifiableList(list));
    }

    // In their order, the required ones first
    public List<Argument> list() {
        return arguments;
    }

    public int size() {
        return arguments.size();
    }

    // The number of words the command needs at least
    public int requiredCount() {
        int count = 0;
        for (Argument argument : arguments) {
            if (argument.required)
                ++count;
        }
        return count;
    }

    // "<room> [arrival]", empty without argument
    public String usage() {
        StringBuilder usage = new StringBuilder();
        for (Argument argument : arguments) {
            if (usage.length() > 0)
                usage.append(' ');
            usage.append(argument.usage());
        }
        return usage.toString();
    }

    @Override
    public String toString() {
        return usage();
    }
}
