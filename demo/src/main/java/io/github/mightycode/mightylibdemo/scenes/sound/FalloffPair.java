package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundFalloff;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;

/**
 * The zone curve of SoundMap2D, without GL: the same fire twice, with the same range, one that falls as the engine does
 * by default (ISoundFalloff.LINEAR), the other with a falloff written by the demo.
 */
public final class FalloffPair {
    /** Whole over most of the range, then falls fast: a place that is heard as a room. */
    static final ISoundFalloff PLATEAU = distance -> distance < 0.6f ? 1 : (1 - distance) / 0.4f;

    static final int SOUNDS = 2;
    private static final float RANGE = 210;
    private static final float FADE = 0.3f;

    private final ISound linear;
    private final ISound plateau;

    FalloffPair(ISoundService sounds) {
        linear = sounds.play(settings(0.25f).falloff(ISoundFalloff.LINEAR));
        // Not the same wave at the same time
        plateau = sounds.play(settings(0.75f).falloff(PLATEAU).startAt(1));
    }

    private static SoundSettings settings(float across) {
        float[] zone = SoundMapPlaces.CURVE;
        return new SoundSettings("campfire").loop().range(RANGE)
                .position(zone[0] + zone[2] * across, zone[1] + zone[3] / 2);
    }

    public ISound linear() {
        return linear;
    }

    public ISound plateau() {
        return plateau;
    }

    void stop() {
        linear.stop(FADE);
        plateau.stop(FADE);
    }
}
