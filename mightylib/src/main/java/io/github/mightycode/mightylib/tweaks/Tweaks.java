package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.List;
import java.util.Objects;

/**
 * Declares the global tweakable values of a game, in one line each, as static fields:
 * {@code static final FloatTweak SPEED = Tweaks.floatValue("game:player.speed", 15f).range(0f, 40f).describe("...");}
 * then {@code SPEED.get()} where the value is used. The default stays in the code; the command {@code tweak} (debug
 * mode) or the code ({@code set}) changes the value of one engine, the others and the code without engine keep the
 * default. The identifier is {@code namespace:path} ({@link Identifier}), in the namespace of the game; it is declared
 * once in the process. Any thread.
 */
public final class Tweaks {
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

    /** The global tweak of this identifier, {@code null} when none is declared. */
    public static Tweak<?> find(String id) {
        return TweakRegistry.Find(id);
    }

    private static String checkId(String id) {
        return Identifier.parse(id).toString();
    }
}
