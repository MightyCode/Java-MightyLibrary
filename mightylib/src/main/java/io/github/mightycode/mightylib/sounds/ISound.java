package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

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

    /** What is heard: its volume times the gain of its node and, once placed, times {@link #distanceVolume}. */
    float finalVolume();

    /** The speed of the sound, above 0: 2 is twice as fast and one octave higher. */
    ISound setPitch(float pitch);

    float pitch();

    /** A looping sound made no loop ends at the end of its current pass. */
    ISound setLoop(boolean loop);

    boolean isLooping();

    /**
     * Places the sound in the world, or moves it, in units and from the next tick on: heard from the listener of its
     * scene ({@link ISoundService#getListener}), or of the current one if its own ended. It follows no target any more.
     */
    ISound setPosition(float x, float y);

    /**
     * Places the sound on a target, read at each tick, even while the time of the game is paused, until
     * {@link #setPosition} or the end of its scene. A sound that ended before its scene keeps its target, to follow it
     * again when it is played again.
     */
    ISound follow(ITarget2D target);

    /** What it follows, {@code null} for none. */
    ITarget2D target();

    /** It has a place in the world; otherwise it is heard everywhere, at its volume. */
    boolean isPlaced();

    /**
     * Writes its position in the world, in units, into out and returns it: the one of its target at the last tick if it
     * follows one; (0, 0) until the sound is placed.
     */
    Vector2f position(Vector2f out);

    /** The distance to the listener, in units and above 0, from which the placed sound is no longer heard. */
    ISound setRange(float distance);

    /**
     * In units; without one given, the width of the view of its scene at the last tick (0 until the sound is placed).
     */
    float range();

    /** The distance to the listener, in units, up to which the placed sound keeps its whole volume. */
    ISound setFullVolumeRadius(float distance);

    float fullVolumeRadius();

    /**
     * The horizontal gap to the listener, in units and above 0, from which the placed sound is the most on its side.
     */
    ISound setPanWidth(float distance);

    /** How the volume of the placed sound falls from its full volume radius to its range. */
    ISound setFalloff(ISoundFalloff falloff);

    /** To the listener at the last tick, in units; 0 for a sound that is not placed. */
    float distance();

    /**
     * The part of its volume left by the distance at the last tick: 1 for a sound that is not placed, 0 out of range.
     */
    float distanceVolume();

    /** Its side at the last tick, from -1 (left) to 1 (right); 0 for a sound that is not placed. */
    float pan();

    ESoundPriority priority();

    /** It goes on when the scene that launched it ends ({@link SoundSettings#acrossScenes()}). */
    boolean isAcrossScenes();
}
