package io.github.mightycode.mightylib.scripting;

/**
 * The types of the values a script and a function of Java exchange ({@link ScriptSignature}). A value of another type
 * is refused before the function of Java runs, with a message that names the function, the argument, the type
 * expected and the one received.
 */
public enum EScriptType {
    /** A number, read as a {@code double}; an integer is accepted. */
    NUMBER("number"),
    /**
     * An integer, read as a {@code long}; a number without fractional part is accepted ({@code 3.0}), another one
     * refused ({@code 2.5}).
     */
    INTEGER("integer"),
    /** {@code true} or {@code false} only: no other value counts as one of them. */
    BOOLEAN("boolean"),
    /** A free text, read as a {@link String}: each read allocates one. */
    STRING("string"),
    /**
     * A name among a small set (a clip, a sound, a signal): a string in the script, an {@code int} in Java
     * ({@link IScriptService#symbol}), the same for the same name. Passing it allocates nothing.
     */
    SYMBOL("string"),
    /**
     * An entity of a world: its table in the script, an integer handle in Java ({@link IHostCall#handle},
     * {@link IHostCall#resultHandle}), the same for the same entity while it is in its world. The system of the
     * entities converts it and reads the entity of a handle; {@code nil} is accepted for an optional argument only.
     */
    ENTITY("entity"),
    /**
     * Entities, a result only: a sequence of tables of entities in the script, in the order Java gives them
     * ({@link IHostCall#resultHandles}). A function that returns them takes one more argument, optional and last,
     * {@code out}: a table the script keeps, emptied then filled, so that a call at each tick makes no table.
     */
    ENTITIES("entities"),
    /**
     * A flat table of names to values, an argument only ({@link IHostCall#table}): each value a number, a string, a
     * boolean or an entity; a nested table, a function or a key that is not a name is refused at the line of the
     * script. Each call reads it into new objects: for a function that is not called at each tick.
     */
    TABLE("table"),
    /**
     * Any value a signal carries ({@code nil}, a boolean, a number, a string or an entity): declared by the arguments
     * of a callback and by what a glue of the engine makes itself, for the documentation; a function of Java does
     * not take it (refused at its registration).
     */
    VALUE("any"),
    /**
     * A function of the script ({@code tweaks.watch("speed", function() ... end)}): declared by the functions of a
     * module written in Lua ({@link ModuleGlue}), for the documentation; a function of Java neither takes nor returns
     * it (refused at its registration).
     */
    FUNCTION("function");

    private final String label;

    EScriptType(String label) {
        this.label = label;
    }

    /** The name of the type in the messages of the scripts. */
    public String label() {
        return label;
    }
}
