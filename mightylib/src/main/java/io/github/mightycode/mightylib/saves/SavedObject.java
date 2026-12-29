package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.registry.Identifier;
import org.json.JSONObject;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * An object of the game that a save keeps (an inventory, a quest log): a typed constant, without value
 * ({@code SavedObject.of("mygame:inventory", Inventory::new, Inventory::FromJson, Inventory::toJson)}). A plugin
 * declares it (EngineRegistry.saves); its value belongs to each save ({@link GameSave#get}). One constant by
 * identifier: another one with the same identifier is refused, even if it is written the same way.
 */
public final class SavedObject<T> {
    private final Identifier identifier;
    private final Supplier<? extends T> creation;
    private final Function<JSONObject, ? extends T> reading;
    private final Function<? super T, JSONObject> writing;

    private SavedObject(Identifier identifier, Supplier<? extends T> creation,
                        Function<JSONObject, ? extends T> reading, Function<? super T, JSONObject> writing) {
        this.identifier = identifier;
        this.creation = creation;
        this.reading = reading;
        this.writing = writing;
    }

    /**
     * None of the three functions gives {@code null}, nor uses OpenGL.
     *
     * @param identifier "namespace:name", the namespace of the plugin that declares it
     * @param creation   makes the object of a save that has none yet
     * @param reading    makes the object from what the writing gave; called on the thread that reads the save, which may
     *                   be a worker. An exception refuses the save, whose file stays as it is
     * @param writing    gives all that the reading needs, on the thread of the save; called before each write. An
     *                   exception refuses the write, the file keeps its last version
     * @throws IllegalArgumentException for an invalid identifier
     */
    public static <T> SavedObject<T> of(String identifier, Supplier<? extends T> creation,
                                        Function<JSONObject, ? extends T> reading,
                                        Function<? super T, JSONObject> writing) {
        return new SavedObject<>(Identifier.parse(identifier), Objects.requireNonNull(creation, "creation"),
                Objects.requireNonNull(reading, "reading"), Objects.requireNonNull(writing, "writing"));
    }

    public Identifier identifier() {
        return identifier;
    }

    // Each failure names the object: the exception of the game alone would not say which one

    T create() {
        try {
            return given(creation.get(), "creation");
        } catch (RuntimeException e) {
            throw new IllegalStateException("The object " + identifier + " of a save can't be made: " + e, e);
        }
    }

    T read(JSONObject json) {
        try {
            return given(reading.apply(json), "reading");
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            throw new IllegalStateException("The object " + identifier + " of a save can't be read: " + e, e);
        }
    }

    JSONObject write(T value) {
        try {
            return given(writing.apply(value), "writing");
        } catch (RuntimeException e) {
            throw new IllegalStateException("The object " + identifier + " of a save can't be written: " + e, e);
        }
    }

    private <V> V given(V value, String function) {
        if (value == null)
            throw new IllegalStateException("The " + function + " of the object " + identifier + " gave null");
        return value;
    }

    @Override
    public String toString() {
        return identifier.toString();
    }
}
