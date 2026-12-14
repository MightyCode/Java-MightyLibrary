package io.github.mightycode.mightylib.scripting;

/**
 * The types of the fields of a table a script declares ({@link ScriptFields}): a value, or a list of values written
 * as a sequence ({@code {"enemy", "solid"}}). A field of another type is refused at the line of the declaration.
 */
public enum EScriptFieldType {
    /** A number; an integer is accepted. */
    NUMBER("number"),
    /** An integer; a number without fractional part is accepted ({@code 3.0}). */
    INTEGER("integer"),
    /** {@code true} or {@code false} only. */
    BOOLEAN("boolean"),
    /** A text. */
    STRING("string"),
    /** A sequence of texts, maybe empty. */
    STRINGS("string[]"),
    /** A sequence of numbers, maybe empty. */
    NUMBERS("number[]");

    private final String label;

    EScriptFieldType(String label) {
        this.label = label;
    }

    /** The name of the type in the messages and the documentation of the scripts. */
    public String label() {
        return label;
    }
}
