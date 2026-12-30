package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.services.IEngineService;

/**
 * The music of the game: one at a time, asked for by its name, that goes on from a scene to the next until another one is
 * asked for. The name of a music of the resources
 * ({@link io.github.mightycode.mightylib.resources.sound.MusicData}), or of an audio file, which plays as a music of one
 * layer. It holds the files of what it plays. The fades run in real time, and wait while their music is paused.
 * Main thread.
 */
public interface IMusicService extends IEngineService {
    /**
     * Asks for a music, with its first mix: it replaces the current one in a fade of its own duration
     * ({@link io.github.mightycode.mightylib.resources.sound.Music#fade}), at once when nothing plays. The music already
     * playing goes on, whatever its mix, resumed if it was paused. One whose files are not loaded is loaded, the former
     * one goes on meanwhile. An unknown name, or a file that failed: an ERROR line, the former one fades out.
     */
    void play(String name);

    /**
     * As {@link #play(String)}.
     *
     * @param fade in seconds, from 0 (at once); also when nothing plays. The musics that were already leaving end
     *             within it
     */
    void play(String name, float fade);

    /**
     * As {@link #play(String)}, with one of its mixes: the only change when this music plays already.
     *
     * @param mix an unknown one is an ERROR line, the music keeps its mix; {@code null}: as {@link #play(String)}
     */
    void play(String name, String mix);

    /**
     * As {@link #play(String, String)}.
     *
     * @param fade of the music, or of the mix when this music plays already; in seconds, from 0 (at once)
     */
    void play(String name, String mix, float fade);

    /**
     * Brings each layer of the current music to its volume in this mix, in the duration of the music
     * ({@link io.github.mightycode.mightylib.resources.sound.Music#mixFade}). An unknown mix is an ERROR line and
     * changes nothing.
     */
    void mix(String mix);

    /**
     * As {@link #mix(String)}.
     *
     * @param fade in seconds, from 0 (at once)
     */
    void mix(String mix, float fade);

    /**
     * Brings one layer of the current music to a volume, whatever the mix, until the next one. An unknown layer is an
     * ERROR line and changes nothing.
     *
     * @param volume from 0 (1: as recorded)
     * @param fade   in seconds, from 0 (at once)
     */
    void setLayerVolume(String layer, float volume, float fade);

    /** The volume of a layer of the current music now, in its fade; 0 for an unknown one, or before the music starts. */
    float layerVolume(String layer);

    /** Stops at once and keeps the position, until {@link #resume} or the next {@link #play}. */
    void pause();

    void resume();

    boolean isPaused();

    /**
     * The clock whose pause and speed the musics follow, the one that plays included, under a node that follows those
     * of the game ({@link ISoundService#setNodeFollowsGameTime}, {@link ISoundService#setNodePitchFollowsGameTime}): the
     * one of a world paused or slowed down alone. It stays from a scene to the next: {@code null}, the default, gives
     * back the time of the game. Does nothing for a service of the game that does not know it.
     */
    default void setClock(IClock clock) {}

    /** Stops the music in a fade of its own duration. */
    void stop();

    /**
     * Stops the music in a fade; at once when it is not heard: paused by {@link #pause}, or by the pause of the game
     * under a node that follows it.
     *
     * @param fade in seconds, from 0 (at once)
     */
    void stop(float fade);

    /** The name of the music asked for last, {@code null} when it ended, was stopped, is unknown or failed. */
    String current();

    /** The mix asked for last; {@code null} for a music without mix, or whose first one is not known yet. */
    String currentMix();

    /**
     * Where the current music is, in seconds of its files, precise at each tick; back to the start of its loop with it.
     * 0 before it starts.
     */
    double position();

    /**
     * The beat of the current music at {@link #position}, 0 on the first one (12.25: a quarter after the thirteenth);
     * negative before the first one. {@code NaN} before it starts, and for a music that does not give its beats per
     * minute.
     */
    double beat();
}
