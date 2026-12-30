package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;

/**
 * The sound of the engine (service mightylib:sound, Engine.sound): the sounds, the listeners and the gain tree. A game
 * launches as many sounds as it wants, placed in the world or heard everywhere; the most important ones are heard,
 * through a fixed number of voices ({@link io.github.mightycode.mightylib.main.EngineConfig#setSoundVoices}). Main
 * thread, except the buffers.
 * Phases: lateUpdate starts, moves and ends the sounds, unload stops them, terminate closes the output.
 */
public interface ISoundService extends IEngineService, ISoundBuffers {
    /** The sounds heard at once at most, unless the configuration of the engine gives another number. */
    int DEFAULT_VOICES = 32;

    /** The strength of the pan unless the player sets another one ({@link #setPanStrength}). */
    float DEFAULT_PAN_STRENGTH = 0.8f;

    /**
     * Launches a sound, to follow, change or play again: nothing to release. It starts at the end of the tick, once its
     * delay is over and its file loaded (it waits in silence meanwhile); an unknown name or a file that failed plays a
     * beep. It stops with the current scene, unless its settings say {@link SoundSettings#acrossScenes()}. It ends when
     * it should start if its description finds it too soon after another, unless it loops
     * ({@link io.github.mightycode.mightylib.resources.sound.SoundDescription#minInterval}).
     *
     * @param settings copied: a later change of them does not touch this sound
     */
    ISound play(SoundSettings settings);

    /** Launches a sound with the default settings ({@link SoundSettings}): as recorded, once, everywhere. */
    default ISound play(String name) {
        return play(new SoundSettings(name));
    }

    /**
     * Plays a sound once and forgets it: nothing to follow, nothing allocated. Heard everywhere, at its volume;
     * stops with the current scene. A file that failed plays a beep. Not played: a sound not loaded yet, or no longer
     * (a DEBUG line), a volume of zero, every voice taken by more important sounds, or the limits of its description
     * ({@link io.github.mightycode.mightylib.resources.sound.SoundDescription#maxVoices maxVoices},
     * {@link io.github.mightycode.mightylib.resources.sound.SoundDescription#minInterval minInterval}).
     *
     * @param gainNode the node of the gain tree whose gain multiplies the volume, {@code null} for the default one
     *                 ({@link SoundSettings#node(String)})
     * @param volume   from 0 (1: as recorded)
     * @param pitch    the speed of the sound, above 0 (1: as recorded)
     */
    void playOnce(SoundData sound, String gainNode, float volume, float pitch);

    /** As {@link #playOnce(SoundData, String, float, float)}, at the pitch the sound was recorded with. */
    default void playOnce(SoundData sound, String gainNode, float volume) {
        playOnce(sound, gainNode, volume, 1);
    }

    /**
     * As {@link #playOnce(SoundData, String, float, float)}, as recorded or as its description says, under its default
     * node.
     */
    default void playOnce(SoundData sound) {
        playOnce(sound, null, 1, 1);
    }

    /**
     * As {@link #playOnce(SoundData, String, float, float)}, on a side instead of everywhere, without place nor
     * listener.
     *
     * @param pan from -1 (left) to 1 (right), before {@link #setPanStrength}
     */
    void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan);

    /**
     * Plays a sound once at a point of the world, in units, and forgets it: as {@link #playOnce(SoundData, String,
     * float, float)}, heard from the listener of the current scene with the range of its description, else the default
     * one ({@link SoundSettings#range}). Not played if it is out of range now; the listener may move meanwhile.
     */
    void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y);

    /**
     * As {@link #playOnce(SoundData, String, float, float, float, float)}, as recorded or as its description says,
     * under its default node.
     */
    default void playOnce(SoundData sound, float x, float y) {
        playOnce(sound, null, 1, 1, x, y);
    }

    /**
     * Launches sounds that play as one, together to the sample: the layers of a music. They start at the end of the
     * tick, heard everywhere, and take their voices before the other sounds: all of them or none, never given to
     * another sound. Without enough voices, their time runs in silence until there are. They stop with the current
     * scene, unless their settings say {@link SoundGroupSettings#acrossScenes()}.
     *
     * @param settings copied: a later change of them does not touch these sounds
     * @throws IllegalArgumentException without sound, for a sound that is not loaded or not decoded while it plays
     *                                  ({@link SoundData#isStreamed}), of another sample rate, or without end beside one
     *                                  that has one
     */
    ISoundGroup playTogether(SoundGroupSettings settings);

    /**
     * Those launched by {@link #playTogether}, from the oldest. One that ends stays, ended, until the next tick.
     * Read-only.
     */
    List<ISoundGroup> getGroups();

    /**
     * Where the placed sounds of the current scene are heard from (those of the engine without scene): the center of
     * its 2D camera by default. Each scene has its own, and a sound is heard from the one of the scene it was launched
     * in.
     */
    ISoundListener getListener();

    /**
     * How far on their side the sounds go, placed or given a side, in the whole engine: from 0 (all in the middle, a
     * stereo file without place as recorded: {@link #setMono} mixes it too) to 1 (a sound far on a side is in one ear
     * only); {@link #DEFAULT_PAN_STRENGTH} by default. The option of the player EngineOptionKeys.PAN_STRENGTH sets it
     * at the start and at each change, and is kept: a game changes the option rather than this value.
     *
     * @throws IllegalArgumentException outside 0 to 1, {@code NaN} included
     */
    void setPanStrength(float strength);

    float getPanStrength();

    /**
     * Everything heard the same on both sides, in the whole engine: the two sides of a stereo file (a music) are mixed,
     * the sounds placed or given a side are in the middle; {@link ISound#pan()} still gives their side. Heard from the
     * next tick on, false by default. The option of the player EngineOptionKeys.MONO sets it at the start and at each
     * change, and is kept: a game changes the option rather than this value.
     */
    void setMono(boolean mono);

    boolean isMono();

    /**
     * The sounds launched by {@link #play(SoundSettings)} and not ended, from the oldest; one that ends stays, ended,
     * until the next tick. Read-only.
     */
    List<ISound> getSounds();

    /**
     * Stops the sounds launched while this scene was the current one, paused and waiting ones included, except those
     * that go on across the scenes; its listener is forgotten. Called by the engine when a scene ends.
     */
    void stopSoundsOf(Object owner);

    /** No output: nothing is heard, the sounds still last their time. */
    boolean isSilent();

    /** The sounds heard at once at most. */
    int getVoices();

    /** The voices that play a sound now, those of the groups included. */
    int getUsedVoices();

    /** The sounds whose time runs without voice ({@link ISound#isVirtual}). */
    int getVirtualSounds();

    /**
     * The short sounds not heard to their end since the start, for lack of a voice: many of them, and the device needs
     * more voices. Those left out by the limits of their description are not counted ({@link #getLimitedSounds}).
     */
    long getDroppedSounds();

    /**
     * The sounds left out since the start by the limits of their description: the short ones beyond the number heard at
     * once ({@link io.github.mightycode.mightylib.resources.sound.SoundDescription#maxVoices}), and those launched too
     * soon after another ({@link io.github.mightycode.mightylib.resources.sound.SoundDescription#minInterval}).
     */
    long getLimitedSounds();

    /** The loaded sounds that are decoded while they play, their compressed files kept in memory. */
    int getKeptStreams();

    /** The sounds being decoded now: those that have a voice, and those a moment ago. */
    int getOpenStreams();

    /**
     * How many times, since the start, a sound decoded while it plays waited for its samples: a short silence each time,
     * the computer was too busy. The sound goes on where it stopped.
     */
    long getStreamUnderruns();

    /** The nodes with the gain the game gives to each one: the one it goes to while it fades. */
    List<KeyTreeNode<String, Float>> getGainNodes();

    /**
     * The gain of the node heard now: the one of the game times the volume of the player ({@link #setNodeVolume}), times
     * those of its ancestors; 1 for an unknown node. The master volume is not counted.
     */
    float getNodeGain(String name);

    /**
     * Gives a node its own gain at once, kept from 0 to 1 (NaN is refused); its sounds and those of its descendants
     * follow. It ends the fade of this gain, if any. For the game (a muffled dive); the volume of the player has its
     * own value, multiplied ({@link #setNodeVolume}).
     *
     * @return false if the node is unknown or keeps its gain
     */
    default boolean changeGain(String name, float value) {
        return changeGain(name, value, 0);
    }

    /**
     * As {@link #changeGain(String, float)}, little by little from the gain it has now, in place of the fade under way.
     * In real time, except under a node that follows the time of the game ({@link #setNodeFollowsGameTime}): the fade
     * waits while this one is paused.
     *
     * @param seconds from 0 (at once)
     */
    boolean changeGain(String name, float value, float seconds);

    /**
     * Gives a node the volume the player chose, kept from 0 to 1 (NaN is refused), 1 at the start: multiplied by the gain
     * of the game, which goes on with its changes and fades. Given by an option ({@link SoundOptions#nodeVolume}), never
     * by the game for its own effects.
     *
     * @return false for an unknown node
     */
    boolean setNodeVolume(String name, float volume);

    /** The volume the player gave to this node alone; 1 for an unknown node. */
    float getNodeVolume(String name);

    /**
     * The volume of everything heard, sounds without node included, kept from 0 to 1 (NaN is refused). The option of
     * the player EngineOptionKeys.MASTER_VOLUME sets it at the start and at each change, to its square.
     */
    void setMasterVolume(float volume);

    float getMasterVolume();

    /**
     * Whether nothing is heard while no window of the engine has the focus: the sounds go on in silence and are heard
     * again with the focus. An engine without window always has the focus. The option of the player
     * EngineOptionKeys.MUTED_WITHOUT_FOCUS sets it at the start and at each change.
     */
    void setMutedWithoutFocus(boolean muted);

    boolean isMutedWithoutFocus();

    /**
     * Makes the sounds under this node of the gain tree (its descendants included) follow the pause of the time of the
     * game ({@code GameTime.game()}): they stop at their position when it pauses and go on when it resumes, the delay
     * of those waiting for it too; a freeze changes nothing; a sound launched during the pause plays. For the sounds of
     * the world, not the music nor the menus. A sound, a group or a music that has its own clock ({@link SoundSettings#clock},
     * {@link SoundGroupSettings#clock}, {@link IMusicService#setClock}) follows the pause of this one instead, and a sound
     * is held while its time stands still ({@link ISound#setTimeScale} at 0).
     *
     * @return false for an unknown node
     */
    boolean setNodeFollowsGameTime(String name, boolean follows);

    /** Whether the sounds of this node follow the pause of the time of the game (the node or one of its ancestors). */
    boolean nodeFollowsGameTime(String name);

    /**
     * Makes the sounds under this node of the gain tree (its descendants included) follow the speed of the time of the
     * game ({@code GameTime.game().setScale}), from the next tick: lower and longer in a slow motion, those already
     * launched too. Their own pitch ({@link ISound#pitch()}) stays as given and multiplies it. The groups
     * ({@link ISoundGroup}) and the music under this node too: give it a node without the one of the music to spare it.
     * Those that have their own clock (as for {@link #setNodeFollowsGameTime}) follow the speed of this one instead, and
     * a sound has its {@link ISound#timeScale()} over it. A speed near 0 is heard as a twentieth.
     *
     * @return false for an unknown node
     */
    boolean setNodePitchFollowsGameTime(String name, boolean follows);

    /** Whether the pitch of the sounds of this node follows the speed of the time of the game (it or an ancestor). */
    boolean nodePitchFollowsGameTime(String name);

    /** Whether {@link #debugDraw} draws (off by default; also switched by the command {@code sounds draw}). */
    boolean isDebugDrawEnabled();

    void setDebugDrawEnabled(boolean enabled);

    /**
     * Draws the listener of the current scene (a cross) and the placed sounds it hears, in units of the world, when
     * {@link #isDebugDrawEnabled}: the name (with its variant) and the point of each one (green when it has a voice,
     * grey when it is virtual, paused or waiting), its box if it has an extent, its full volume radius and its range.
     * Called by the scene at each frame or tick; the drawings last one frame. The camera of the view shows the world.
     */
    void debugDraw(DebugDraw2D draw);

    /** Writes the gain tree in the log. */
    void printGainTree();
}
