package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.Logger;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A tweakable value: its identifier, type, default (written in the code), description, the place of its declaration
 * and the value changed by the command {@code tweak} or by the code. A global tweak ({@link Tweaks}) is declared once
 * for the process and keeps a value by engine: the engine of the thread reads its own, the default without engine.
 * The handles of each type ({@link FloatTweak}...) read the value without allocation; this class gives what every
 * type shares, the value as text included (the command, the file of the changes, a debug interface). A tweak of a
 * group ({@link TweakGroup}) belongs to one object: its value is the object's, whatever the thread.
 *
 * @param <S> the type of the handle, given back by the methods that chain
 */
public abstract class Tweak<S extends Tweak<S>> implements ITweakEntry {
    private final String id;
    private final String name;
    private final ETweakType type;
    // Changed with the default of a tweak of a group (setDefault)
    private volatile String site;
    // Number of a global tweak in the process: its slot in the values of each engine; -1 in a group
    private final int index;
    // The group of an instance tweak, null for a global
    private final TweakGroup group;
    // The value of an instance tweak, null for the default; changed in place on the thread of its object
    private TweakValue local;
    // Final for a global; a tweak of a group takes a new default from its object (setDefault)
    TweakValue defaultValue;
    // The next default of a tweak of a group, written by setDefault then swapped with the default: a setter of the
    // object called at each frame allocates nothing; null until the first setDefault
    private TweakValue nextDefault;
    private static final Listener[] NO_LISTENER = new Listener[0];
    // Copied when a listener is added or removed: called by index, without allocation
    private volatile Listener[] listeners = NO_LISTENER;
    private volatile String description = "";

    // Closed hierarchy: the handles of this package only
    Tweak(TweakKey key, ETweakType type, TweakValue defaultValue) {
        this.id = key.id;
        this.name = LastPart(key.id);
        this.index = key.index;
        this.group = key.group;
        this.site = key.site;
        this.type = type;
        this.defaultValue = defaultValue;
    }

    // ---- Each type ----

    abstract S self();

    // The value as text, as the command shows it and the file keeps it, read back by parse
    abstract String format(TweakValue value);

    /**
     * The value of the text, checked (bounds, constants of the enum).
     * @throws IllegalArgumentException with a readable message when the text is refused
     */
    abstract TweakValue parse(String text);

    // Words to propose for a value (true and false, constants of an enum), empty when any text goes
    List<String> valueSuggestions() {
        return Collections.emptyList();
    }

    // Bounds and step as text ("0..40 step 0.5", "a|b|c"), empty without
    String constraintsText() {
        return "";
    }

    // ---- Shared ----

    /** The identifier: {@code namespace:path} for a global tweak, {@code group.name} in a group. */
    @Override
    public final String id() {
        return id;
    }

    /** The last part of the identifier ({@code speed} for {@code game:player.speed}). */
    @Override
    public final String name() {
        return name;
    }

    /** {@link ETweakEntryKind#VALUE}. */
    @Override
    public final ETweakEntryKind kind() {
        return ETweakEntryKind.VALUE;
    }

    /** The group of an instance tweak, {@code null} for a global one. */
    @Override
    public final TweakGroup group() {
        return group;
    }

    public final ETweakType type() {
        return type;
    }

    /**
     * Where the tweak is declared, {@code File.java:42 (package.Class)}, for the reports of the changes; {@code null}
     * when unknown.
     */
    @Override
    public final String site() {
        return site;
    }

    /** What the value does, for the command and the debug window; empty by default. */
    @Override
    public final String description() {
        return description;
    }

    /** Sets the description shown by the command {@code tweak} and the debug window. */
    public final S describe(String description) {
        this.description = Objects.requireNonNull(description, "description");
        return self();
    }

    /**
     * Calls the listener after each change of the value (command, code, reset, file), on the thread that changes it
     * (the main thread of its engine), the new value readable by {@code get()}: for a value that asks a rebuild. For a
     * global tweak, the listener belongs to the engine of the thread that adds it: it is called for the changes of
     * that engine only (for every engine when added without engine), so that it never runs on the thread of another
     * engine. A listener that throws is reported and the others are still called. A global tweak keeps its listeners
     * for the whole process: an object that listens removes its listener when it ends ({@link #removeOnChange}).
     */
    public final S onChange(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        Engine engine = group == null ? Engine.currentOrNull() : null;
        Listener added = new Listener(listener, engine == null ? null : new WeakReference<>(engine));
        synchronized (this) {
            Listener[] grown = Arrays.copyOf(listeners, listeners.length + 1);
            grown[grown.length - 1] = added;
            listeners = grown;
        }
        return self();
    }

    /** Removes a listener added by {@link #onChange}; nothing for another. */
    public final synchronized void removeOnChange(Runnable listener) {
        Listener[] current = listeners;
        for (int i = 0; i < current.length; ++i) {
            if (current[i].run == listener) {
                Listener[] shorter = new Listener[current.length - 1];
                System.arraycopy(current, 0, shorter, 0, i);
                System.arraycopy(current, i + 1, shorter, i, current.length - i - 1);
                listeners = shorter;
                return;
            }
        }
    }

    /**
     * True when the value read (the engine of the thread for a global, the object for a tweak of a group) differs from
     * the default of the code.
     */
    public final boolean isChanged() {
        return current() != defaultValue;
    }

    /** The value read, as text (the format of the command {@code tweak set}). */
    public final String text() {
        return format(current());
    }

    /** The default of the code, as text. */
    public final String defaultText() {
        return format(defaultValue);
    }

    /**
     * Sets the value from its text, in the format of {@link #text()}: for a global, the value of the engine of the
     * thread.
     * @throws IllegalArgumentException when the text is refused (out of the bounds, unknown constant), with the reason
     * @throws IllegalStateException for a global tweak without engine on the thread
     */
    public final void setText(String text) {
        Objects.requireNonNull(text, "text");
        // A text keeps its spaces; the other types read their words
        assign(parse(type == ETweakType.STRING ? text : text.trim()));
    }

    /**
     * Gives back the default of the code (for a global, to the engine of the thread; nothing without engine). Its
     * listeners are called when the value changes.
     */
    public final void reset() {
        if (group != null) {
            if (local == null)
                return;
            local = null;
            changed(group.engine());
            return;
        }

        Engine engine = Engine.currentOrNull();
        if (engine == null)
            return;

        EngineTweaks state = EngineTweaks.of(engine);
        if (state.slot(index) == null)
            return;
        state.dropSlot(index);
        changed(engine);
    }

    /** The words proposed for a value: true and false, the constants of an enum; empty when any text goes. */
    public final List<String> suggestions() {
        return valueSuggestions();
    }

    /** The bounds and the step as text ({@code 0..40 step 0.5}), empty when none. */
    public final String constraints() {
        return constraintsText();
    }

    @Override
    public final String toString() {
        return id + " = " + text();
    }

    // ---- Values ----

    // The value read: the slot of the engine of the thread, else the default. Allocates nothing
    final TweakValue current() {
        if (group != null) {
            TweakValue value = local;
            return value != null ? value : defaultValue;
        }
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            return defaultValue;
        TweakValue slot = EngineTweaks.of(engine).slot(index);
        return slot != null ? slot : defaultValue;
    }

    // The value of that engine (a global) or of the object, whatever the engine of the thread. Allocates nothing
    final TweakValue currentFor(Engine engine) {
        if (group != null || engine == null)
            return current();
        TweakValue slot = EngineTweaks.of(engine).slot(index);
        return slot != null ? slot : defaultValue;
    }

    // The value of that engine as text, and whether it differs from the default (events of the HTTP debug server)
    final String textFor(Engine engine) {
        return format(currentFor(engine));
    }

    final boolean isChangedFor(Engine engine) {
        return currentFor(engine) != defaultValue;
    }

    // The slot to change in place, made from the default at the first change; written must follow
    final TweakValue writable() {
        if (group != null) {
            if (local == null)
                local = defaultValue.copy();
            return local;
        }
        return EngineTweaks.of(requireEngine()).writableSlot(index, defaultValue);
    }

    // After a change of the slot given by writable: a slot back to the default is dropped, the listeners are called
    final void written(TweakValue slot) {
        if (group != null) {
            if (slot.sameAs(defaultValue))
                local = null;
            changed(group.engine());
            return;
        }
        Engine engine = requireEngine();
        if (slot.sameAs(defaultValue))
            EngineTweaks.of(engine).dropSlot(index);
        changed(engine);
    }

    // Sets a value already checked; nothing when it is the value read
    final void assign(TweakValue value) {
        if (current().sameAs(value))
            return;
        TweakValue slot = writable();
        slot.setFrom(value);
        written(slot);
    }

    private Engine requireEngine() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            throw new IllegalStateException("The tweak " + id + " keeps a value by engine: change it on the thread "
                    + "of an engine (its main thread, in a scene or a command); without engine it reads its default");
        return engine;
    }

    /**
     * The value that the setter of a tweak of a group fills with the new default before {@link #redefineDefault}: the
     * former default, whose fields the type does not use are still 0 or null. On the thread of the object.
     * @throws IllegalStateException for a global tweak, whose default is the one of its declaration
     */
    final TweakValue nextDefault() {
        if (group == null)
            throw new IllegalStateException("The default of the global tweak " + id + " is the one of its declaration: "
                    + "change it in the code");
        TweakValue next = nextDefault;
        if (next == null) {
            next = defaultValue.copy();
            nextDefault = next;
        }
        return next;
    }

    /**
     * A new default for a tweak of a group, given by its object (a setter of the object called by the game), written
     * in {@link #nextDefault()}: the value read follows it unless the value was tweaked (the tweaked value wins until
     * reset; equal to the new default, it is the default again). Allocates nothing when the group is not listed by an
     * engine in debug mode; there, the place reported becomes the caller outside of the engine.
     */
    final void redefineDefault(TweakValue next) {
        if (next.sameAs(defaultValue))
            return;

        Engine listing = group.engine();
        if (listing != null && listing.config().getMode() == EEngineMode.DEBUG)
            site = group.siteOfDeclaration();
        TweakValue before = current();
        nextDefault = defaultValue;
        defaultValue = next;
        if (local != null && local.sameAs(next))
            local = null;
        // Compared before a listener may write the next default (which can be before)
        boolean moved = !current().sameAs(before);
        if (moved)
            callListeners(null);
        // The line of the file of the changes shows the new default, or goes
        if (listing != null)
            EngineTweaks.of(listing).changed(this);
    }

    // Sets the value of the engine (a global) or of the object (a tweak of a group), from any thread: the file of the
    // changes of the engine, at the start or at the declaration. Neither the listeners nor the file: the caller holds
    // locks, it calls the listeners once they are released (callListeners)
    final void applyFor(Engine engine, TweakValue value) {
        if (group != null)
            local = value.sameAs(defaultValue) ? null : value.copy();
        else
            EngineTweaks.of(engine).putSlot(index, value.sameAs(defaultValue) ? null : value.copy());
    }

    // After new bounds (range, in the chain of the declaration): a value the file of the changes applied at the
    // declaration, before the bounds were known, is checked again
    final void boundsChanged() {
        if (group == null) {
            TweakRegistry.Recheck(this);
            return;
        }
        Engine listing = group.engine();
        TweakFile file = listing != null ? EngineTweaks.of(listing).file() : null;
        if (file != null)
            file.recheck(this);
        group.recheckCarried(this);
    }

    // engine: the engine whose values changed, null for a group not listed
    private void changed(Engine engine) {
        callListeners(engine);
        if (engine != null)
            EngineTweaks.of(engine).changed(this);
    }

    /**
     * Calls the listeners after a change of the value of an engine: for a global, those of that engine and those
     * added without engine; every listener of a tweak of a group (one object). Allocates nothing.
     * @param engine the engine whose value changed, null for a tweak of a group
     */
    final void callListeners(Engine engine) {
        Listener[] current = listeners;
        for (int i = 0; i < current.length; ++i) {
            Listener listener = current[i];
            if (group == null && listener.engine != null && listener.engine.get() != engine)
                continue;
            try {
                listener.run.run();
            } catch (RuntimeException e) {
                Logger.LogException("A listener of the tweak " + id + " failed", e);
            }
        }
    }

    // A listener and the engine it belongs to, weakly (a listener never removed keeps no engine alive); null: every
    // engine, or a tweak of a group
    private static final class Listener {
        final Runnable run;
        final WeakReference<Engine> engine;

        Listener(Runnable run, WeakReference<Engine> engine) {
            this.run = run;
            this.engine = engine;
        }
    }

    final int index() {
        return index;
    }

    // The last part of an identifier: after the last dot, else after the namespace
    static String LastPart(String id) {
        return id.substring(Math.max(id.lastIndexOf('.'), id.lastIndexOf(':')) + 1);
    }
}
