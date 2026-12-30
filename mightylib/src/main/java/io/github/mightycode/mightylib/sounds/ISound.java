package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

/**
 * A sound launched by {@link ISoundService#play(SoundSettings)}, to follow, change and play again. Nothing to release:
 * every method is valid at any time, even before the sound starts and after its end. Main thread.
 */
public interface ISound {
    String name();

    /**
     * The name of the sound it plays, drawn from its description at each launch, once this one is loaded
     * ({@link io.github.mightycode.mightylib.resources.sound.SoundDescription}); {@code null} before, and for a sound
     * of a single file.
     */
    String variant();

    /**
     * The node of the gain tree that multiplies its volume: the one of its settings, or the default one
     * ({@link SoundSettings#node(String)}); {@code null} only for a project without gain tree.
     */
    String node();

    ESoundState state();

    /**
     * Its time runs without being heard: its volume is zero, or other sounds have the voices of the device. It comes
     * back at its position, unless it is a short sound left without voice ({@link SoundSettings#resumable}).
     */
    boolean isVirtual();

    /**
     * The position in the sound at the last tick, or the one of {@link #seek} since, in seconds of the file; kept by a
     * pause and at the end.
     */
    float playedSeconds();

    /**
     * Goes to a position in the sound: at once if it plays, when it goes on if it is paused, at its start if it still
     * waits (its delay, its file). Past the end, a loop goes on in its loop, another sound ends. A fade out goes on.
     * Nothing on an ended sound.
     *
     * @param seconds of the file, from 0
     */
    ISound seek(float seconds);

    /** The beep of the sounds that failed is played instead: unknown name or file that can't be read. */
    boolean playsFallback();

    /**
     * Resumes a paused sound at its position, cancels a fade out ({@link #stop(float)}), starts an ended sound again;
     * nothing on a sound that plays or waits.
     */
    void play();

    /**
     * From the start and at once, whatever the state of the sound: without its delay nor
     * {@link SoundSettings#startAt}.
     */
    void restart();

    /** The sound keeps its position until {@link #play}, whatever the pause of the time of the game. */
    void pause();

    void stop();

    /**
     * Fades the sound out, linearly, then ends it. It plays meanwhile ({@link ESoundState#PLAYING}), with the volume of
     * distance and the side it had: neither its place nor the listener changes them any more. {@link #play} and
     * {@link #restart} cancel the fade. A sound not heard yet, or held by a pause, ends at once, as does a sound paused,
     * or whose file is unloaded, while it fades; a sound that already fades keeps the shorter of the two fades.
     *
     * @param seconds of real time, from 0 (at once)
     */
    void stop(float seconds);

    /** From 0 (1: as recorded), multiplied by the gain of its node and by the volume drawn from its description. */
    ISound setVolume(float volume);

    /** The one it was given, without what multiplies it. */
    float volume();

    /**
     * What is heard: its volume times the one drawn from its description, times the gain of its node, times
     * {@link #distanceVolume} once placed, times what is left of a fade out.
     */
    float finalVolume();

    /**
     * The speed of the sound, above 0: 2 is twice as fast and one octave higher; multiplied by the pitch drawn from its
     * description.
     */
    ISound setPitch(float pitch);

    /** The one it was given, without what multiplies it. */
    float pitch();

    /**
     * The speed of the time of what makes the sound, 0 or more, over the one of its clock
     * ({@link SoundSettings#clock}); 1 by default. Heard in its pitch under a node whose pitch follows the time of the
     * game ({@link ISoundService#setNodePitchFollowsGameTime}); at 0, it is held as by a pause under a node that follows
     * this time ({@link ISoundService#setNodeFollowsGameTime}). Set by {@code SoundComponent} from its entity.
     */
    ISound setTimeScale(float scale);

    float timeScale();

    /** A looping sound made no loop ends at the end of its current pass. */
    ISound setLoop(boolean loop);

    boolean isLooping();

    /**
     * Places the sound in the world, or moves it, in units and from the next tick on: heard from the listener of its
     * scene ({@link ISoundService#getListener}), or of the current one if its own ended. It follows no target any more,
     * and loses the side given by {@link #setPan}.
     */
    ISound setPosition(float x, float y);

    /**
     * Places the sound on a target, read at each tick, even while the time of the game is paused, until
     * {@link #setPosition}, {@link #setPan} or the end of its scene. A sound that ended before its scene keeps its
     * target, to follow it again when it is played again.
     */
    ISound follow(ITarget2D target);

    /**
     * Gives the sound its side, from -1 (left) to 1 (right) and from the next tick on, instead of a place in the world:
     * heard at its volume, whatever the listener ({@link SoundSettings#pan(float)}).
     */
    ISound setPan(float pan);

    /** What it follows, {@code null} for none. */
    ITarget2D target();

    /** It has a place in the world; otherwise it is heard everywhere, at its volume, on the side given to it if any. */
    boolean isPlaced();

    /**
     * Writes its position in the world, in units, into out and returns it: the one of its target at the last tick if it
     * follows one; (0, 0) until the sound is placed.
     */
    Vector2f position(Vector2f out);

    /**
     * Gives the placed sound an extent, a box centered on its position, in units from 0 (0 and 0: a point): its distance
     * and its side are those of the point of the box nearest to the listener.
     */
    ISound setSize(float width, float height);

    /** Of its box, in units; 0 for a point. */
    float width();

    /** Of its box, in units; 0 for a point. */
    float height();

    /** The distance to the listener, in units and above 0, from which the placed sound is no longer heard. */
    ISound setRange(float distance);

    /**
     * In units; without one given, the one of its description, else the width of the view of its scene at the last tick
     * (0 until the sound is placed).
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

    /** To the listener at the last tick, in units; 0 inside its box, or for a sound that is not placed. */
    float distance();

    /**
     * The part of its volume left by the distance at the last tick: 1 for a sound that is not placed, 0 out of range.
     */
    float distanceVolume();

    /**
     * The side it was heard on at the last tick, from -1 (left) to 1 (right), after {@link ISoundService#setPanStrength}:
     * the one of its place, or the one given to it; 0 without either. {@link ISoundService#setMono} does not change it:
     * a caption still shows the side.
     */
    float pan();

    /** The one of its settings, else of its description, else {@link ESoundPriority#NORMAL}. */
    ESoundPriority priority();

    /** It goes on when the scene that launched it ends ({@link SoundSettings#acrossScenes()}). */
    boolean isAcrossScenes();
}
