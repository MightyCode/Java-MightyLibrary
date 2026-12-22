package io.github.mightycode.mightylib.sounds;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * A sound launched by {@link ISoundService#play(SoundSettings)}, to follow, change and play again. Nothing to release:
 * every method is valid at any time, even before the sound starts and after its end. Main thread.
 */
public interface ISound {
    String name();

    /** The node of the gain tree that multiplies its volume, {@code null} for none. */
    String node();

    ESoundState state();

    /**
     * Its time runs without being heard: its volume is zero, or other sounds have the voices of the device. It comes
     * back at its position, unless it is a short sound left without voice ({@link SoundSettings#resumable}).
     */
    boolean isVirtual();

    /** The position in the sound at the last tick, in seconds of the file; kept by a pause and at the end. */
    float playedSeconds();

    /** The beep of the sounds that failed is played instead: unknown name or file that can't be read. */
    boolean playsFallback();

    /** Resumes a paused sound at its position, starts an ended one again; nothing on a sound that plays or waits. */
    void play();

    /** From the start and at once, whatever the state of the sound (without its delay). */
    void restart();

    /** The sound keeps its position until {@link #play}, whatever the pause of the time of the game. */
    void pause();

    void stop();

    /** From 0 (1: as recorded), multiplied by the gain of its node. */
    ISound setVolume(float volume);

    float volume();

    /** Its volume times the gain of its node, without the distance to the listener. */
    float finalVolume();

    /** The speed of the sound, above 0: 2 is twice as fast and one octave higher. */
    ISound setPitch(float pitch);

    float pitch();

    /** A looping sound made no loop ends at the end of its current pass. */
    ISound setLoop(boolean loop);

    boolean isLooping();

    /** Whether its position is relative to the listener. */
    ISound setRelative(boolean relative);

    boolean isRelative();

    ISound setPosition(Vector3fc position);

    /** A copy. */
    Vector3f position();

    /** In units of the space of the listener per second: it changes the pitch heard, not the position. */
    ISound setSpeed(Vector3fc speed);

    /** The distance to the listener, above 0, up to which the sound keeps its full volume. */
    ISound setReferenceDistance(float distance);

    ESoundPriority priority();

    /** It goes on when the scene that launched it ends ({@link SoundSettings#acrossScenes()}). */
    boolean isAcrossScenes();
}
