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
    SYMBOL("string");

    private final String label;

    EScriptType(String label) {
        this.label = label;
    }

    /** The name of the type in the messages of the scripts. */
    public String label() {
        return label;
    }
}
