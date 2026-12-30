package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.sound.SoundData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Sounds played as one ({@link ISoundService#playTogether}), such as the layers of a music: each one with its volume,
 * all under the same node of the gain tree. Copied at each launch.
 */
public final class SoundGroupSettings {
    private final List<SoundData> sounds = new ArrayList<>();
    private final List<Float> volumes = new ArrayList<>();
    // Null: not given
    private String node;
    private boolean loop;
    private float startAt;
    private boolean acrossScenes;
    private IClock clock;

    /** Adds a sound at its recorded volume, as {@link #sound(SoundData, float)}. */
    public SoundGroupSettings sound(SoundData sound) {
        return sound(sound, 1);
    }

    /**
     * Adds a sound, loaded and decoded while it plays ({@link SoundData#isStreamed}). The first one gives the length and
     * the loop points of all: a shorter one is completed by silence, a longer one is cut.
     *
     * @param volume from 0 (1: as recorded)
     */
    public SoundGroupSettings sound(SoundData sound, float volume) {
        sounds.add(Objects.requireNonNull(sound, "The sound of the group"));
        volumes.add(SoundSettings.CheckVolume(volume));
        return this;
    }

    /** In the order they were added; read-only. */
    public List<SoundData> sounds() { return Collections.unmodifiableList(sounds); }

    /** The one given to the sound at this index. */
    public float volume(int index) { return volumes.get(index); }

    /**
     * The node of the gain tree whose gain multiplies the volumes; not given or {@code null}, the default one of the
     * sounds ({@link SoundSettings#node(String)}).
     */
    public SoundGroupSettings node(String node) {
        this.node = node;
        return this;
    }

    /** {@code null} when it is not given. */
    public String node() { return node; }

    /** They start again together at the end of the loop, until they are stopped. */
    public SoundGroupSettings loop() {
        return loop(true);
    }

    public SoundGroupSettings loop(boolean loop) {
        this.loop = loop;
        return this;
    }

    public boolean isLooping() { return loop; }

    /** Where they start, in seconds from 0; the start by default. */
    public SoundGroupSettings startAt(float seconds) {
        startAt = SoundSettings.CheckPlayedSeconds(seconds);
        return this;
    }

    public float startAt() { return startAt; }

    /**
     * The clock whose pause and speed they follow together, as {@link SoundSettings#clock(IClock)}; changed while they
     * play by {@link ISoundGroup#setClock}. {@code null}, the default: the time of the game.
     */
    public SoundGroupSettings clock(IClock clock) {
        this.clock = clock;
        return this;
    }

    /** {@code null} for the time of the game. */
    public IClock clock() { return clock; }

    /** They go on when the current scene ends, and keep their files loaded: to be stopped by the game. */
    public SoundGroupSettings acrossScenes() {
        acrossScenes = true;
        return this;
    }

    public boolean isAcrossScenes() { return acrossScenes; }
}
