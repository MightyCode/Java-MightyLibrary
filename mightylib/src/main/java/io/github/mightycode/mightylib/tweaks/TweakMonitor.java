package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2fc;
import org.joml.Vector4fc;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * A value of the game observed by the debug tools, read only: a speed, a count, a position. Declared in the group of
 * its object ({@link TweakGroup#watchFloat}...), from a function or an object the monitor reads. It is read only when
 * a debug tool shows it (the debug window at its refresh, the command {@code tweak get}), on the main thread of the
 * engine of its group: it costs nothing to the game otherwise, and is never written nor kept in the file of the
 * changes. Its text has the format of a tweak of the same type ({@link #type()}).
 */
public final class TweakMonitor implements ITweakEntry {
    private final String id;
    private final String name;
    private final TweakGroup group;
    private final String site;
    private final ETweakType type;
    private final Reader reader;
    private volatile String description = "";
    // An exception of the reader is reported once, until a read succeeds again
    private boolean failing;

    TweakMonitor(String id, TweakGroup group, String site, ETweakType type, Reader reader) {
        this.id = id;
        this.name = Tweak.LastPart(id);
        this.group = group;
        this.site = site;
        this.type = type;
        this.reader = reader;
    }

    /** The identifier, {@code group.name}. */
    @Override
    public String id() {
        return id;
    }

    @Override
    public String name() {
        return name;
    }

    /** {@link ETweakEntryKind#MONITOR}. */
    @Override
    public ETweakEntryKind kind() {
        return ETweakEntryKind.MONITOR;
    }

    @Override
    public TweakGroup group() {
        return group;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public String site() {
        return site;
    }

    /** The type of the value observed: its text has the format of a tweak of this type. */
    public ETweakType type() {
        return type;
    }

    /** Sets the description shown by the command {@code tweak} and the debug window. */
    public TweakMonitor describe(String description) {
        this.description = Objects.requireNonNull(description, "description");
        return this;
    }

    /**
     * Reads the value observed, as text ({@code 1.5}, {@code 12}, {@code true}, {@code x y}, {@code r g b a}, a text):
     * on the thread of its object, the main thread of the engine of its group. A function that throws gives
     * {@code error: message}, reported once as an ERROR until a read succeeds again.
     */
    public String text() {
        try {
            String text = reader.read();
            failing = false;
            return text == null ? "null" : text;
        } catch (RuntimeException e) {
            if (!failing) {
                failing = true;
                Logger.Error(Logger.CATEGORY_TWEAKS, "The monitor " + id + " can't be read", e);
            }
            return "error: " + e.getMessage();
        }
    }

    @Override
    public String toString() {
        return id + " -> " + text();
    }

    // The text of the value observed
    interface Reader {
        String read();
    }

    static Reader OfFloat(DoubleSupplier value) {
        Objects.requireNonNull(value, "value");
        return () -> TweakFormat.Float((float) value.getAsDouble());
    }

    static Reader OfInt(IntSupplier value) {
        Objects.requireNonNull(value, "value");
        return () -> Integer.toString(value.getAsInt());
    }

    static Reader OfBool(BooleanSupplier value) {
        Objects.requireNonNull(value, "value");
        return () -> value.getAsBoolean() ? "true" : "false";
    }

    static Reader OfVector2(Vector2fc value) {
        Objects.requireNonNull(value, "value");
        return () -> TweakFormat.Float(value.x()) + " " + TweakFormat.Float(value.y());
    }

    static Reader OfColor(Vector4fc value) {
        Objects.requireNonNull(value, "value");
        return () -> TweakFormat.Float(value.x()) + " " + TweakFormat.Float(value.y()) + " "
                + TweakFormat.Float(value.z()) + " " + TweakFormat.Float(value.w());
    }

    static Reader OfText(Supplier<String> value) {
        Objects.requireNonNull(value, "value");
        return value::get;
    }
}
