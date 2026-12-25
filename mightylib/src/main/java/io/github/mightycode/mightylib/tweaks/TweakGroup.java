package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import org.joml.Vector2fc;
import org.joml.Vector4fc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * The tweakable values of one object alive (a world, a component), under a name unique among the groups of its engine:
 * {@code world}, then {@code world#2}... ({@link Tweaks#group}). Its values are those of the object, whatever the
 * thread that reads them; the identifier of each is {@code group.name} ({@code world#2.gravity}). Created on the main
 * thread of an engine, the group is listed by the command {@code tweak} of that engine, weakly (nothing to free),
 * until {@link #close()} (in the {@code unload} of the scene: the scene visited again finds the same name) or its
 * garbage collection; created elsewhere (without engine, another thread), it works but is not listed. Its values are
 * read and changed on the thread of its object. Besides its values, the group shows monitors (values of the object
 * observed, {@link #watchFloat}...) and buttons (actions of the object, {@link #button}) to the debug tools: they
 * belong to the object and end with it. A dotted name ({@code entities.player}) places the group in the tree of the
 * debug tools ({@code entities} › {@code player#2}).
 */
public final class TweakGroup {
    // Parts separated by dots, for the name of a group and of an entry
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]+(\\.[a-z0-9_-]+)*");

    private final String name;
    // The name asked (name without its #2...): the group that replaces this one asks it again
    private final String asked;
    // The engine listing the group, null when not listed
    private volatile Engine engine;
    // The place of the next declarations given by the caller (declaringAt), null for the line of the Java code
    private volatile String site;
    // The values changed on the group this one replaces (replace), by name: taken by the value of the same name and
    // type declared here
    private Map<String, Carried> carried = Map.of();

    private static final class Carried {
        final ETweakType type;
        final String text;

        Carried(ETweakType type, String text) {
            this.type = type;
            this.text = text;
        }
    }
    private final List<Tweak<?>> tweaks = new ArrayList<>();
    // The values, monitors and buttons, in their order of declaration
    private final List<ITweakEntry> entries = new ArrayList<>();

    TweakGroup(String name) {
        if (name == null || !NAME.matcher(name).matches())
            throw new IllegalArgumentException("Invalid name of a group of tweaks ->" + name
                    + "<- (allowed: a-z 0-9 _ -, parts separated by dots)");

        asked = name;
        Engine current = Engine.currentOrNull();
        if (current != null && current.mainThread().isCurrent()) {
            this.name = EngineTweaks.of(current).register(this, name);
            this.engine = current;
        } else {
            this.name = name;
        }
    }

    /** The name, unique among the groups listed by the engine when the group was created ({@code world#2}). */
    public String name() {
        return name;
    }

    /** True while the command {@code tweak} of an engine lists the group (until {@link #close()}). */
    public boolean isListed() {
        return engine != null;
    }

    /**
     * Takes the group out of the list of its engine, its name free again for a new group: call it when the object
     * ends. Its values still work. Nothing for a group not listed.
     */
    public void close() {
        Engine listing = engine;
        if (listing != null) {
            EngineTweaks.of(listing).unregister(this);
            engine = null;
        }
    }

    /**
     * Closes this group and makes the one that takes its place, under the same name: a new version of the object
     * (a script reloaded) declares its values again on it. A value changed on this group (by hand, by the file of the
     * changes) is kept by the value of the same name and type declared on the new one, the new default given by its
     * declaration; a name not declared again is gone, a value whose type changed starts from its default. Created on
     * the main thread of the engine, as {@link Tweaks#group}.
     */
    public TweakGroup replace() {
        Map<String, Carried> values = new HashMap<>();
        synchronized (this) {
            for (Tweak<?> tweak : tweaks) {
                if (tweak.isChanged())
                    values.put(tweak.name(), new Carried(tweak.type(), tweak.format(tweak.current())));
            }
        }
        close();
        TweakGroup next = new TweakGroup(asked);
        next.site = site;
        next.carried = values;
        return next;
    }

    // Undoes replace, on the main thread right after it: the group made in place of this one is closed (what it
    // declared is gone), this one is listed again under its name, its values as they were
    void takeBack(TweakGroup next) {
        Engine listing = next.engine;
        next.close();
        if (listing == null)
            return;
        EngineTweaks state = EngineTweaks.of(listing);
        state.relist(this);
        engine = listing;
        // The declarations of the other group may have moved or refused the lines of the file of the changes
        for (Tweak<?> tweak : tweaks()) {
            if (tweak.isChanged())
                state.changed(tweak);
        }
    }

    /**
     * Gives the place shown for the values, monitors and buttons declared on this group from now on (and for a value
     * given a new default), in place of the line of the Java code that declares them: the file and line of a script ({@code scripts/player.lua:3}), for
     * the debug tools and the file of the changes. Null to go back to the line of the code.
     *
     * @return this group
     */
    public TweakGroup declaringAt(String site) {
        this.site = site;
        return this;
    }

    // The place of a declaration: the one given, else the line of the code
    String siteOfDeclaration() {
        String given = site;
        return given != null ? given : TweakKey.CaptureSite();
    }

    // A value carried from the group replaced, for the value declared: applied when its type is the same and its
    // text is accepted (the default stays otherwise)
    private void applyCarried(Tweak<?> tweak) {
        Carried kept = carried.get(tweak.name());
        if (kept == null || kept.type != tweak.type())
            return;
        try {
            tweak.applyFor(engine, tweak.parse(kept.text));
        } catch (IllegalArgumentException e) {
            tweak.applyFor(engine, tweak.defaultValue);
        }
    }

    // New bounds of a value (range, after its declaration): its value carried is checked again, while it is still
    // the one carried (not a value set since)
    void recheckCarried(Tweak<?> tweak) {
        synchronized (this) {
            Carried kept = carried.get(tweak.name());
            if (kept != null && tweak.isChanged() && kept.text.equals(tweak.format(tweak.current())))
                applyCarried(tweak);
        }
    }

    /**
     * Declares a switch of the group.
     * @throws IllegalArgumentException for an invalid name ({@code a-z 0-9 _ -}, parts separated by dots)
     * @throws IllegalStateException for a name already declared in the group (value, monitor or button)
     */
    public BoolTweak boolValue(String name, boolean defaultValue) {
        return declare(name, key -> new BoolTweak(key, defaultValue));
    }

    /** Declares an integer of the group (see {@link #boolValue} for the name). */
    public IntTweak intValue(String name, int defaultValue) {
        return declare(name, key -> new IntTweak(key, defaultValue));
    }

    /** Declares a decimal of the group (see {@link #boolValue} for the name). */
    public FloatTweak floatValue(String name, float defaultValue) {
        return declare(name, key -> new FloatTweak(key, defaultValue));
    }

    /** Declares a constant of an enum (the enum of the default) of the group (see {@link #boolValue} for the name). */
    public <E extends Enum<E>> EnumTweak<E> enumValue(String name, E defaultValue) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        return declare(name, key -> new EnumTweak<>(key, defaultValue));
    }

    /** Declares a 2D vector of the group (see {@link #boolValue} for the name). */
    public Vector2Tweak vector2Value(String name, float x, float y) {
        return declare(name, key -> new Vector2Tweak(key, x, y));
    }

    /** Declares an RGBA color of the group (see {@link #boolValue} for the name). */
    public ColorTweak colorValue(String name, float r, float g, float b, float a) {
        return declare(name, key -> new ColorTweak(key, r, g, b, a));
    }

    /** Declares a text of the group (see {@link #boolValue} for the name). */
    public StringTweak stringValue(String name, String defaultValue) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        return declare(name, key -> new StringTweak(key, defaultValue));
    }

    /**
     * Declares a monitor of a decimal of the object, read by the function when a debug tool shows it (see
     * {@link TweakMonitor}; {@link #boolValue} for the name).
     */
    public TweakMonitor watchFloat(String name, DoubleSupplier value) {
        return declareMonitor(name, ETweakType.FLOAT, TweakMonitor.OfFloat(value));
    }

    /** Declares a monitor of an integer of the object (see {@link #watchFloat}). */
    public TweakMonitor watchInt(String name, IntSupplier value) {
        return declareMonitor(name, ETweakType.INT, TweakMonitor.OfInt(value));
    }

    /** Declares a monitor of a switch of the object (see {@link #watchFloat}). */
    public TweakMonitor watchBool(String name, BooleanSupplier value) {
        return declareMonitor(name, ETweakType.BOOL, TweakMonitor.OfBool(value));
    }

    /**
     * Declares a monitor of a vector of the object, read in the vector given (the position of the object, kept by it)
     * when a debug tool shows it (see {@link #watchFloat}).
     */
    public TweakMonitor watchVector2(String name, Vector2fc value) {
        return declareMonitor(name, ETweakType.VECTOR2, TweakMonitor.OfVector2(value));
    }

    /**
     * Declares a monitor of an RGBA color of the object, read in the vector given (a
     * {@link io.github.mightycode.mightylib.utils.math.color.Color4f} works) when a debug tool shows it (see
     * {@link #watchFloat}).
     */
    public TweakMonitor watchColor(String name, Vector4fc value) {
        return declareMonitor(name, ETweakType.COLOR, TweakMonitor.OfColor(value));
    }

    /** Declares a monitor of a text of the object (see {@link #watchFloat}). */
    public TweakMonitor watchText(String name, Supplier<String> value) {
        return declareMonitor(name, ETweakType.STRING, TweakMonitor.OfText(value));
    }

    /**
     * Declares a button that runs an action of the object on demand, on the main thread of the engine of the group
     * (see {@link TweakButton}; {@link #boolValue} for the name).
     */
    public TweakButton button(String name, Runnable action) {
        Objects.requireNonNull(action, "action");
        String declaredAt = siteOfDeclaration();
        return declareEntry(name, id -> new TweakButton(id, this, declaredAt, action));
    }

    /** The values of the group, in their order of declaration. */
    public synchronized List<Tweak<?>> tweaks() {
        return Collections.unmodifiableList(new ArrayList<>(tweaks));
    }

    /** The values, monitors and buttons of the group, in their common order of declaration. */
    public synchronized List<ITweakEntry> entries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    /** The value of the group of this name (without the name of the group), {@code null} when none. */
    public synchronized Tweak<?> find(String name) {
        ITweakEntry entry = findEntry(name);
        return entry instanceof Tweak ? (Tweak<?>) entry : null;
    }

    /**
     * The value, monitor or button of the group of this name (without the name of the group), {@code null} when none.
     */
    public synchronized ITweakEntry findEntry(String name) {
        String id = this.name + "." + name;
        for (ITweakEntry entry : entries) {
            if (entry.id().equals(id))
                return entry;
        }
        return null;
    }

    // The engine listing the group, null when not listed
    Engine engine() {
        return engine;
    }

    private <T extends Tweak<?>> T declare(String name, Function<TweakKey, T> create) {
        checkName(name);
        String declaredAt = siteOfDeclaration();
        synchronized (this) {
            checkFree(name);
            T tweak = create.apply(new TweakKey(this.name + "." + name, this, declaredAt));
            tweaks.add(tweak);
            added(tweak);
            // The value kept by the file of the changes of the engine (a previous object of the same name, a run before)
            Engine listing = engine;
            TweakFile file = listing != null ? EngineTweaks.of(listing).file() : null;
            if (file != null)
                file.apply(tweak, true);
            // The value changed on the group this one replaces
            applyCarried(tweak);
            return tweak;
        }
    }

    private TweakMonitor declareMonitor(String name, ETweakType type, TweakMonitor.Reader reader) {
        String declaredAt = siteOfDeclaration();
        return declareEntry(name, id -> new TweakMonitor(id, this, declaredAt, type, reader));
    }

    // A monitor or a button: made by create from its identifier
    private <T extends ITweakEntry> T declareEntry(String name, Function<String, T> create) {
        checkName(name);
        synchronized (this) {
            checkFree(name);
            T entry = create.apply(this.name + "." + name);
            added(entry);
            return entry;
        }
    }

    private static void checkName(String name) {
        if (name == null || !NAME.matcher(name).matches())
            throw new IllegalArgumentException("Invalid name of a tweak ->" + name
                    + "<- (allowed: a-z 0-9 _ -, parts separated by dots)");
    }

    private void checkFree(String name) {
        ITweakEntry declared = findEntry(name);
        if (declared != null)
            throw new IllegalStateException("The group " + this.name + " already has a "
                    + declared.kind().name().toLowerCase(Locale.ROOT) + " " + name);
    }

    // The entries of the engine changed: its debug tools build their tree again
    private void added(ITweakEntry entry) {
        entries.add(entry);
        Engine listing = engine;
        if (listing != null)
            EngineTweaks.of(listing).touch();
    }

    @Override
    public String toString() {
        return "TweakGroup " + name;
    }
}
