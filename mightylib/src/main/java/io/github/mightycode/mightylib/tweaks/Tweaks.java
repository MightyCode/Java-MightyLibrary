package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.tweaks.internal.TweaksAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Declares the global tweakable values of a game, in one line each, as static fields:
 * {@code static final FloatTweak SPEED = Tweaks.floatValue("game:player.speed", 15f).range(0f, 40f).describe("...");}
 * then {@code SPEED.get()} where the value is used. The default stays in the code; the command {@code tweak} (debug
 * mode) or the code ({@code set}) changes the value of one engine, the others and the code without engine keep the
 * default. The identifier is {@code namespace:path} ({@link Identifier}), in the namespace of the game; it is declared
 * once in the process. An object alive declares its own values in a group ({@link #group}). Any thread.
 */
public final class Tweaks {
    static {
        TweaksAccess.setTweaks(new Access());
    }

    private Tweaks() {}

    /**
     * Declares a switch.
     * @throws IllegalArgumentException for an invalid identifier
     * @throws IllegalStateException for an identifier already declared
     */
    public static BoolTweak boolValue(String id, boolean defaultValue) {
        return TweakRegistry.Declare(checkId(id), key -> new BoolTweak(key, defaultValue));
    }

    /**
     * Declares an integer ({@link IntTweak#range}, {@link IntTweak#step} after it).
     * @throws IllegalArgumentException for an invalid identifier
     * @throws IllegalStateException for an identifier already declared
     */
    public static IntTweak intValue(String id, int defaultValue) {
        return TweakRegistry.Declare(checkId(id), key -> new IntTweak(key, defaultValue));
    }

    /**
     * Declares a decimal ({@link FloatTweak#range}, {@link FloatTweak#step} after it).
     * @throws IllegalArgumentException for an invalid identifier or a default not finite
     * @throws IllegalStateException for an identifier already declared
     */
    public static FloatTweak floatValue(String id, float defaultValue) {
        return TweakRegistry.Declare(checkId(id), key -> new FloatTweak(key, defaultValue));
    }

    /**
     * Declares a constant of an enum (the enum of the default).
     * @throws IllegalArgumentException for an invalid identifier
     * @throws IllegalStateException for an identifier already declared
     */
    public static <E extends Enum<E>> EnumTweak<E> enumValue(String id, E defaultValue) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        return TweakRegistry.Declare(checkId(id), key -> new EnumTweak<>(key, defaultValue));
    }

    /**
     * Declares a 2D vector.
     * @throws IllegalArgumentException for an invalid identifier or a default not finite
     * @throws IllegalStateException for an identifier already declared
     */
    public static Vector2Tweak vector2Value(String id, float x, float y) {
        return TweakRegistry.Declare(checkId(id), key -> new Vector2Tweak(key, x, y));
    }

    /**
     * Declares an RGBA color (1 = full).
     * @throws IllegalArgumentException for an invalid identifier or a default not finite
     * @throws IllegalStateException for an identifier already declared
     */
    public static ColorTweak colorValue(String id, float r, float g, float b, float a) {
        return TweakRegistry.Declare(checkId(id), key -> new ColorTweak(key, r, g, b, a));
    }

    /**
     * Declares a text.
     * @throws IllegalArgumentException for an invalid identifier
     * @throws IllegalStateException for an identifier already declared
     */
    public static StringTweak stringValue(String id, String defaultValue) {
        Objects.requireNonNull(defaultValue, "defaultValue");
        return TweakRegistry.Declare(checkId(id), key -> new StringTweak(key, defaultValue));
    }

    /** The global tweaks declared in the process, in their order of declaration. */
    public static List<Tweak<?>> globals() {
        return TweakRegistry.Globals();
    }

    /**
     * Creates a group for the tweakable values of an object alive, listed by the engine when created on its main
     * thread under a unique name: the name asked, then {@code name#2}... while the first is alive.
     * @param name {@code a-z 0-9 _ -}
     * @throws IllegalArgumentException for an invalid name
     */
    public static TweakGroup group(String name) {
        return new TweakGroup(name);
    }

    /** The groups listed by the engine of the thread, in their order of creation; empty without engine. */
    public static List<TweakGroup> groups() {
        Engine engine = Engine.currentOrNull();
        return engine == null ? Collections.emptyList() : EngineTweaks.of(engine).groups();
    }

    /**
     * Every tweak the engine of the thread can change: the globals, then the tweaks of its groups (in the order of
     * the groups).
     */
    public static List<Tweak<?>> all() {
        List<Tweak<?>> all = new ArrayList<>(globals());
        for (TweakGroup group : groups())
            all.addAll(group.tweaks());
        return all;
    }

    /**
     * Every entry the engine of the thread shows to its debug tools: the global values, then the values, monitors and
     * buttons of its groups (in the order of the groups, then of their declaration).
     */
    public static List<ITweakEntry> entries() {
        List<ITweakEntry> all = new ArrayList<>(globals());
        for (TweakGroup group : groups())
            all.addAll(group.entries());
        return all;
    }

    /**
     * The tweak of this identifier: a global one ({@code namespace:path}), or one of a group listed by the engine of
     * the thread ({@code group.name}); {@code null} when none.
     */
    public static Tweak<?> find(String id) {
        ITweakEntry entry = findEntry(id);
        return entry instanceof Tweak ? (Tweak<?>) entry : null;
    }

    /**
     * The value, monitor or button of this identifier: a global value ({@code namespace:path}), or an entry of a group
     * listed by the engine of the thread ({@code group.name}, the longest name of a group first:
     * {@code entities.player#2.speed}); {@code null} when none.
     */
    public static ITweakEntry findEntry(String id) {
        if (id.indexOf(':') >= 0)
            return TweakRegistry.Find(id);

        Engine engine = Engine.currentOrNull();
        if (engine == null)
            return null;
        TweakGroup group = EngineTweaks.of(engine).groupOf(id);
        return group == null ? null : group.findEntry(id.substring(group.name().length() + 1));
    }

    // The engine reaches the file of the changes through TweaksAccess
    private static final class Access implements TweaksAccess.ITweaksAccess {
        @Override
        public void openFile(Engine engine, PlayerData playerData) {
            TweakFile.Open(engine, playerData);
        }

        @Override
        public void closeFile(Engine engine) {
            TweakFile file = EngineTweaks.of(engine).file();
            if (file != null)
                file.close();
        }

        @Override
        public String fileText(Engine engine) {
            TweakFile file = EngineTweaks.of(engine).file();
            return file == null ? null : file.text();
        }

        @Override
        public String filePath(Engine engine) {
            TweakFile file = EngineTweaks.of(engine).file();
            return file == null ? null : file.path();
        }

        @Override
        public String openWindow(Engine engine) {
            return TweakWindowView.Open(engine);
        }

        @Override
        public TweaksAccess.ITweakTree tree(Engine engine, String search) {
            // Made for the command, never kept: a tree holds its entries, a group never closed must stay collectable
            TweakTree tree = new TweakTree(engine);
            tree.update();
            tree.countChanges();
            if (search != null && !search.isBlank())
                tree.search(search);
            return tree;
        }

        @Override
        public void takeBack(TweakGroup replaced, TweakGroup next) {
            replaced.takeBack(next);
        }
    }

    private static String checkId(String id) {
        return Identifier.parse(id).toString();
    }
}
