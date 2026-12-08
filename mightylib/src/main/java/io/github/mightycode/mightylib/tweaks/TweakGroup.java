package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * The tweakable values of one object alive (a world, a component), under a name unique among the groups of its engine:
 * {@code world}, then {@code world#2}... ({@link Tweaks#group}). Its values are those of the object, whatever the
 * thread that reads them; the identifier of each is {@code group.name} ({@code world#2.gravity}). Created on the main
 * thread of an engine, the group is listed by the command {@code tweak} of that engine, weakly (nothing to free),
 * until {@link #close()} (in the {@code unload} of the scene: the scene visited again finds the same name) or its
 * garbage collection; created elsewhere (without engine, another thread), it works but is not listed. Its values are
 * read and changed on the thread of its object.
 */
public final class TweakGroup {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]+");
    private static final Pattern LOCAL_NAME = Pattern.compile("[a-z0-9_-]+(\\.[a-z0-9_-]+)*");

    private final String name;
    // The engine listing the group, null when not listed
    private volatile Engine engine;
    private final List<Tweak<?>> tweaks = new ArrayList<>();

    TweakGroup(String name) {
        if (name == null || !NAME.matcher(name).matches())
            throw new IllegalArgumentException("Invalid name of a group of tweaks ->" + name + "<- (allowed: a-z 0-9 _ -)");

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
     * Declares a switch of the group.
     * @throws IllegalArgumentException for an invalid name ({@code a-z 0-9 _ -}, parts separated by dots)
     * @throws IllegalStateException for a name already declared in the group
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

    /** The values of the group, in their order of declaration. */
    public synchronized List<Tweak<?>> tweaks() {
        return Collections.unmodifiableList(new ArrayList<>(tweaks));
    }

    /** The value of the group of this name (without the name of the group), {@code null} when none. */
    public synchronized Tweak<?> find(String name) {
        String id = this.name + "." + name;
        for (Tweak<?> tweak : tweaks) {
            if (tweak.id().equals(id))
                return tweak;
        }
        return null;
    }

    // The engine listing the group, null when not listed
    Engine engine() {
        return engine;
    }

    private <T extends Tweak<?>> T declare(String name, Function<TweakKey, T> create) {
        if (name == null || !LOCAL_NAME.matcher(name).matches())
            throw new IllegalArgumentException("Invalid name of a tweak ->" + name
                    + "<- (allowed: a-z 0-9 _ -, parts separated by dots)");

        String site = TweakKey.CaptureSite();
        synchronized (this) {
            if (find(name) != null)
                throw new IllegalStateException("The group " + this.name + " already has a tweak " + name);
            T tweak = create.apply(new TweakKey(this.name + "." + name, this, site));
            tweaks.add(tweak);
            // The value kept by the file of the changes of the engine (a previous object of the same name, a run before)
            Engine listing = engine;
            TweakFile file = listing != null ? EngineTweaks.of(listing).file() : null;
            if (file != null)
                file.apply(tweak, true);
            return tweak;
        }
    }

    @Override
    public String toString() {
        return "TweakGroup " + name;
    }
}
