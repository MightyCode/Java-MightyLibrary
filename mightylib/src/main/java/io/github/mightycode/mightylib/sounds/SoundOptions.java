package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.options.IOptionEffect;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.RangeType;

/**
 * The options of the player for the sound: a volume of a node of the gain tree, that only the player changes, beside
 * the gain the game gives it. {@code registry.options().register(MUSIC, SoundOptions.nodeVolume("music"))}, with
 * {@code MUSIC = SoundOptions.volume("game:music_volume").label("Music")}.
 */
public final class SoundOptions {
    /** The page of the volumes. */
    public static final String PAGE = "Sound";

    private static final float STEP = 0.05f;

    private SoundOptions() {}

    /** A volume from 0 to 1 by steps of 0.05, 1 by default, in the page {@link #PAGE}. */
    public static Option<Float> volume(String identifier) {
        return Option.range(identifier, 1f, 0f, 1f, STEP).valueText(RangeType::Percent).page(PAGE);
    }

    /**
     * The effect of a volume on a node of the gain tree: the player's volume of the node
     * ({@link ISoundService#setNodeVolume}) follows the curve of {@link #gainOf}.
     * @throws IllegalArgumentException from the effect, if the gain tree has no such node
     */
    public static IOptionEffect<Float> nodeVolume(String node) {
        return (engine, volume) -> {
            if (!engine.sound().setNodeVolume(node, gainOf(volume)))
                throw new IllegalArgumentException("The gain tree has no node " + node);
        };
    }

    /**
     * What is heard for a volume of the player: its square. Half of a gain still sounds loud, the square makes the
     * middle of a slider sound like the middle.
     */
    public static float gainOf(float volume) { return volume * volume; }
}
