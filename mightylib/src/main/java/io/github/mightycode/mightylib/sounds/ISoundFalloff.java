package io.github.mightycode.mightylib.sounds;

/**
 * How the volume of a placed sound falls with the distance to the listener ({@link SoundSettings#falloff}), between the
 * edge of its full volume radius and its range. A sound is never heard at its range nor beyond, whatever the falloff.
 */
@FunctionalInterface
public interface ISoundFalloff {
    /** The same loss for each unit of distance: the default one. */
    ISoundFalloff LINEAR = distance -> 1 - distance;

    /** Falls fast near the sound, then slowly to its range. */
    ISoundFalloff QUADRATIC = distance -> (1 - distance) * (1 - distance);

    /**
     * Called at each tick for each placed sound, without allocation; main thread of the engine.
     *
     * @param distance from 0, the edge of the full volume radius, to 1, the range
     * @return the part of the volume heard, kept from 0 to 1 ({@code NaN}: 0)
     */
    float volume(float distance);
}
