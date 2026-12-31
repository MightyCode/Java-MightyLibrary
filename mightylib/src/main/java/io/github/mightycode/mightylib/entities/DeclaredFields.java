package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.ScriptFields;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The fields a script wrote in one declaration of its {@code components}, checked against their
 * {@link ScriptFields}: what an {@link IDeclarationReader} reads. A field the script did not write has no value; the
 * readers give the value by default then. Asking a field that is not declared, or as another type, is a bug of the
 * reader ({@link IllegalArgumentException}).
 */
public final class DeclaredFields {
    private final String name;
    private final ScriptFields declaration;
    private final Map<String, Object> values = new HashMap<>();

    DeclaredFields(String name, ScriptFields declaration) {
        this.name = Objects.requireNonNull(name, "name");
        this.declaration = Objects.requireNonNull(declaration, "declaration");
    }

    /** The name of the declaration in {@code components} ({@code "body"}). */
    public String name() {
        return name;
    }

    /** Whether the script wrote the field. */
    public boolean has(String field) {
        declared(field);
        return values.containsKey(field);
    }

    /** A field {@link EScriptFieldType#NUMBER}, or the value by default. */
    public double number(String field, double fallback) {
        Object value = value(field, EScriptFieldType.NUMBER);
        return value == null ? fallback : ((Number) value).doubleValue();
    }

    /** A field {@link EScriptFieldType#INTEGER}, or the value by default. */
    public long integer(String field, long fallback) {
        Object value = value(field, EScriptFieldType.INTEGER);
        return value == null ? fallback : ((Number) value).longValue();
    }

    /** A field {@link EScriptFieldType#BOOLEAN}, or the value by default. */
    public boolean bool(String field, boolean fallback) {
        Object value = value(field, EScriptFieldType.BOOLEAN);
        return value == null ? fallback : (Boolean) value;
    }

    /** A field {@link EScriptFieldType#STRING}, or the value by default. */
    public String string(String field, String fallback) {
        Object value = value(field, EScriptFieldType.STRING);
        return value == null ? fallback : (String) value;
    }

    /** A field {@link EScriptFieldType#STRINGS} in its order, unmodifiable; {@code null} when not written. */
    public List<String> strings(String field) {
        Object value = value(field, EScriptFieldType.STRINGS);
        if (value == null)
            return null;
        List<String> strings = new ArrayList<>();
        for (Object item : (List<?>) value)
            strings.add((String) item);
        return Collections.unmodifiableList(strings);
    }

    /** A field {@link EScriptFieldType#NUMBERS} in its order, a new array; {@code null} when not written. */
    public double[] numbers(String field) {
        Object value = value(field, EScriptFieldType.NUMBERS);
        if (value == null)
            return null;
        List<?> items = (List<?>) value;
        double[] numbers = new double[items.size()];
        for (int i = 0; i < numbers.length; ++i)
            numbers[i] = ((Number) items.get(i)).doubleValue();
        return numbers;
    }

    /**
     * Whether these fields are written the same in the other declaration (the same values, or not written in both):
     * for {@link IDeclaredState}, a value the new version does not change.
     */
    public boolean isSame(DeclaredFields other, String... fields) {
        for (String field : fields) {
            declared(field);
            if (!Objects.equals(values.get(field), other.values.get(field)))
                return false;
        }
        return true;
    }

    // Filled by the scripts of the entities, field by field: a value, or the start of a list then its items

    void set(String field, Object value) {
        values.put(field, value);
    }

    void startList(String field) {
        values.put(field, new ArrayList<>());
    }

    @SuppressWarnings("unchecked")
    void addItem(String field, Object item) {
        ((List<Object>) values.get(field)).add(item);
    }

    private ScriptFields.Field declared(String field) {
        ScriptFields.Field found = declaration.find(field);
        if (found == null)
            throw new IllegalArgumentException("The declaration " + name + " has no field " + field + " (fields: "
                    + declaration + ")");
        return found;
    }

    private Object value(String field, EScriptFieldType type) {
        ScriptFields.Field found = declared(field);
        if (found.type() != type)
            throw new IllegalArgumentException("The field " + name + "." + field + " is " + found.type().label()
                    + ", not " + type.label());
        return values.get(field);
    }

    @Override
    public String toString() {
        return name + " " + values;
    }
}
