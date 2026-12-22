package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;

/**
 * The sound of the engine (service mightylib:sound, Engine.sound): the sounds, the listener and the gain tree. A game
 * launches as many sounds as it wants; the most important ones are heard, through a fixed number of voices
 * ({@link io.github.mightycode.mightylib.main.EngineConfig#setSoundVoices}). Main thread, except the buffers.
 * Phases: lateUpdate starts, moves and ends the sounds, unload stops them, terminate closes the output.
 */
public interface ISoundService extends IEngineService, ISoundBuffers {
    /** The sounds heard at once at most, unless the configuration of the engine gives another number. */
    int DEFAULT_VOICES = 32;

    /**
     * Launches a sound, to follow, change or play again: nothing to release. It starts at the end of the tick, once its
     * delay is over and its file loaded (it waits in silence meanwhile); an unknown name or a file that failed plays a
     * beep. It stops with the current scene, unless its settings say {@link SoundSettings#acrossScenes()}.
     *
     * @param settings copied: a later change of them does not touch this sound
     */
    ISound play(SoundSettings settings);

    /** Launches a sound with the default settings ({@link SoundSettings}): as recorded, once, at the origin. */
    default ISound play(String name) {
        return play(new SoundSettings(name));
    }

    /**
     * Plays a sound once and forgets it: nothing to follow, nothing allocated. Heard at the listener, whatever its place;
     * stops with the current scene. A file that failed plays a beep. Not played: a sound not loaded yet, or no longer (a
     * DEBUG line), a volume of zero, or every voice taken by more important sounds.
     *
     * @param gainNode the node of the gain tree whose gain multiplies the volume, {@code null} for none
     * @param volume   from 0 (1: as recorded)
     */
    void playOnce(SoundData sound, String gainNode, float volume);

    /** Where the sounds are heard from. */
    ISoundListener getListener();

    /**
     * The sounds launched by {@link #play(SoundSettings)} and not ended, from the oldest; one that ends stays, ended,
     * until the next tick. Read-only.
     */
    List<ISound> getSounds();

    /**
     * Stops the sounds launched while this scene was the current one, paused and waiting ones included, except those that
     * go on across the scenes. Called by the engine when a scene ends.
     */
    void stopSoundsOf(Object owner);

    /** No output: nothing is heard, the sounds still last their time. */
    boolean isSilent();

    /** The sounds heard at once at most. */
    int getVoices();

    /** The voices that play a sound now. */
    int getUsedVoices();

    /** The sounds whose time runs without voice ({@link ISound#isVirtual}). */
    int getVirtualSounds();

    /** The short sounds not heard to their end since the start, for lack of a voice. */
    long getDroppedSounds();

    List<KeyTreeNode<String, Float>> getGainNodes();

    /** The gain of the node times those of its ancestors; 1 for an unknown node. */
    float getNodeGain(String name);

    /**
     * Gives a node its own gain, kept from 0 to 1 (NaN is refused); its sounds and those of its descendants follow.
     *
     * @return false if the node is unknown or keeps its gain
     */
    boolean changeGain(String name, float value);

    /**
     * Makes the sounds under this node of the gain tree (its descendants included) follow the pause of the time of the
     * game ({@code GameTime.game()}): they stop at their position when it pauses and go on when it resumes, the delay of
     * those waiting for it too; a freeze changes nothing; a sound launched during the pause plays. For the sounds of the
     * world, not the music nor the menus.
     *
     * @return false for an unknown node
     */
    boolean setNodeFollowsGameTime(String name, boolean follows);

    /** Whether the sounds of this node follow the pause of the time of the game (the node or one of its ancestors). */
    boolean nodeFollowsGameTime(String name);

    /** Writes the gain tree in the log. */
    void printGainTree();
}
