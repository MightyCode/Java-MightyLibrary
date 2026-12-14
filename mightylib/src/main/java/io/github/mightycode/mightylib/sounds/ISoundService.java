package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;

/**
 * The sound of the engine (service mightylib:sound, Engine.sound): sources, listener and gain tree. OpenAL by default
 * (OpenALSoundService), silent when no device can be opened or with -Dmightylib.sound=silent (SilentSoundService).
 * Phases: lateUpdate creates the waiting sources and deletes the ended ones, unload deletes the sources, terminate
 * the device.
 */
public interface ISoundService extends IEngineService, ISoundBuffers {
    /** The voices of the sounds played once and forgotten, unless the configuration of the engine gives others. */
    int DEFAULT_ONE_SHOT_VOICES = 16;

    /**
     * A source playing the sound of the info, once its delay ended (ISoundSource.isReady). Not owned: deleted when it
     * stops; owned: deleted once released.
     */
    ISoundSource createSoundSource(SoundSourceCreationInfo creationInfo);

    /**
     * Plays a sound once and forgets it: no source to keep, nothing allocated; a voice of a pool made once
     * ({@link io.github.mightycode.mightylib.main.EngineConfig#setOneShotSoundVoices},
     * {@link #DEFAULT_ONE_SHOT_VOICES} by default), given back when the sound ends; every voice busy, the oldest sound
     * is cut. Not positional. A sound not loaded is not played (a DEBUG line). Main thread.
     *
     * @param gainNode the node of the gain tree whose gain multiplies the volume, {@code null} for none
     * @param volume   from 0 to 1
     */
    void playOnce(SoundData sound, String gainNode, float volume);

    ISoundListener getListener();

    // Read-only, for inspection (command sounds)
    List<? extends ISoundSource> getSources();

    List<KeyTreeNode<String, Float>> getGainNodes();

    // Product of the values of the node and its ancestors (1 for an unknown node)
    float getNodeGain(String name);

    // New value of a node (clamped to [0, 1]), applied to the sources; false if the node is unknown or unchanged
    boolean changeGain(String name, float value);

    /**
     * Makes the sources under this node of the gain tree (its descendants included) follow the pause of the time of
     * the game ({@code GameTime.game()}): the ones playing are paused with it and played on when it resumes, the delay
     * of the ones waiting for it stops meanwhile; a freeze changes nothing; a sound started during the pause plays. For the sounds of the world, not the music nor the
     * menus. Main thread.
     *
     * @return false for an unknown node
     */
    boolean setNodeFollowsGameTime(String name, boolean follows);

    /** Whether the sources of this node follow the pause of the time of the game (the node or one of its ancestors). */
    boolean nodeFollowsGameTime(String name);

    // The gain tree in the program output
    void printGainTree();

    // At a scene change: the sounds still waiting for their delay are forgotten
    void clearAwaitedSong();
}
