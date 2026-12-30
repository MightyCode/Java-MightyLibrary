package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.sound.SoundData;

import java.util.List;

/**
 * Sounds that play as one, together to the sample ({@link ISoundService#playTogether}). Each one takes a voice, all or
 * none; a silent one keeps its own, to come back at its place. Their loop does not change while they play.
 * Nothing to release: every method is valid at any time. Main thread.
 */
public interface ISoundGroup {
    /** In the order of the settings; read-only. */
    List<SoundData> sounds();

    /** {@link ESoundState#WAITING} until the next tick, and while the file of one of them is not loaded. */
    ESoundState state();

    /** Its time runs without being heard: too few voices are free, or the output is lost. */
    boolean isVirtual();

    /** The position in the first sound at the last tick, or the one of {@link #seek} since, in seconds of the file. */
    float playedSeconds();

    /**
     * Gives a sound its volume from the next tick on, from 0 (1: as recorded).
     *
     * @param index in {@link #sounds()}
     */
    ISoundGroup setVolume(int index, float volume);

    /** The one given to the sound at this index. */
    float volume(int index);

    /** What is heard of the sound at this index: its volume times the gain of the node. */
    float finalVolume(int index);

    /**
     * The clock whose pause and speed they follow from the next tick, under a node that follows those of the game
     * ({@link ISoundService#setNodeFollowsGameTime}, {@link ISoundService#setNodePitchFollowsGameTime}); {@code null}
     * for the time of the game. Does nothing for a service of the game that does not know it.
     */
    default void setClock(IClock clock) {}

    /**
     * The speed they play at: the one of the time of the game, or of their clock, at the last tick, under a node whose
     * pitch follows it ({@link ISoundService#setNodePitchFollowsGameTime}), 1 (as recorded) otherwise.
     */
    default float pitch() { return 1; }

    /** The node of the gain tree that multiplies the volumes; {@code null} only for a project without gain tree. */
    String node();

    boolean isLooping();

    /** They go on when the scene that launched them ends ({@link SoundGroupSettings#acrossScenes()}). */
    boolean isAcrossScenes();

    /** They give their voices and keep their position until {@link #play}. */
    void pause();

    /** Resumes them once paused, starts them again from the start once ended. */
    void play();

    /**
     * Goes to a position in the first sound, all together. Past the end, a loop goes on in its loop, the others end.
     * Nothing once ended.
     *
     * @param seconds of the file, from 0
     */
    ISoundGroup seek(float seconds);

    /** At once; a fade is made with the volumes. */
    void stop();
}
