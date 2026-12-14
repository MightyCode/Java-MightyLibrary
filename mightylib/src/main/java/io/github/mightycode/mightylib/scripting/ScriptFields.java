package io.github.mightycode.mightylib.scripting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The fields of a table a script declares (the {@code body} of {@code components}), each optional: named, typed,
 * described. The values are checked against it before Java reads them; the documentation of the scripts is written
 * from it. Immutable: each method returns new fields.
 *
 * <pre>{@code
 * ScriptFields.of("A body of the arcade physics")
 *         .field("gravity", EScriptFieldType.NUMBER, "The scale of the gravity, 1 by default")
 *         .field("categories", EScriptFieldType.STRINGS, "The categories of collision of the body");
 * }</pre>
 */
public final class ScriptFields {
    private static final Pattern NAME = Pattern.compile("[a-z][a-zA-Z0-9_]*");

    /** A field of a {@link ScriptFields}. */
    public static final class Field {
        private final String name;
        private final EScriptFieldType type;
        private final String description;

        private Field(String name, EScriptFieldType type, String description) {
            this.name = name;
            this.type = type;
            this.description = description;
        }

        public String name() {
            return name;
        }

        public EScriptFieldType type() {
            return type;
        }

        /** What the field sets, with its unit and its value by default. */
        public String description() {
            return description;
        }

        @Override
        public String toString() {
            return name + "?: " + type.label();
        }
    }

    private final String description;
    private final List<Field> fields;

    private ScriptFields(String description, List<Field> fields) {
        this.description = description;
        this.fields = Collections.unmodifiableList(fields);
    }

    /**
     * No field yet.
     *
     * @param description what the table declares, in one sentence: shown in the documentation of the scripts
     */
    public static ScriptFields of(String description) {
        Objects.requireNonNull(description, "description");
        return new ScriptFields(description, new ArrayList<>());
    }

    /**
     * With one more field.
     *
     * @param name a lower case letter, then letters, digits and '_'
     * @throws IllegalArgumentException for a name that is refused, or already a field
     */
    public ScriptFields field(String name, EScriptFieldType type, String description) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(description, "description");
        if (!NAME.matcher(name).matches())
            throw new IllegalArgumentException("The name of the field ->" + name + "<- is refused: a lower case "
                    + "letter, then letters, digits and '_'");
        if (find(name) != null)
            throw new IllegalArgumentException("The field " + name + " is declared twice");
        List<Field> next = new ArrayList<>(fields);
        next.add(new Field(name, type, description));
        return new ScriptFields(description(), next);
    }

    public String description() {
        return description;
    }

    /** The fields, in their order of declaration; unmodifiable. */
    public List<Field> fields() {
        return fields;
    }

    /** The field of this name, {@code null} for none. */
    public Field find(String name) {
        for (Field field : fields) {
            if (field.name.equals(name))
                return field;
        }
        return null;
    }

    @Override
    public String toString() {
        return fields.toString();
    }
}
