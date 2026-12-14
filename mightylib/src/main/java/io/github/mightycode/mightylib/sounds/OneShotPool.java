package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;

/**
 * The voices of the sounds played once and forgotten (ISoundService.playOnce): a fixed number of sources made once,
 * each given back when its sound ends; all busy, the oldest sound is cut. Nothing allocated per sound. The sources
 * themselves are behind IVoices (OpenAL), so that the logic is tested without a device. Main thread of the engine.
 */
final class OneShotPool {
    /** The default number of voices. */
    static final int DEFAULT_VOICES = 16;

    // The sources of the voices, by index
    interface IVoices {
        void play(int voice, int buffer, float gain);

        void setGain(int voice, float gain);

        boolean isPlaying(int voice);

        void stop(int voice);
    }

    private final IVoices voices;
    // Per voice: its buffer (0: free), its gain node, its own volume, when it started (an order, not a time)
    private final int[] buffers;
    private final String[] nodes;
    private final float[] volumes;
    private final long[] starts;
    private long next = 1;
    private int cuts;

    OneShotPool(IVoices voices, int count) {
        if (count < 1)
            throw new IllegalArgumentException("A pool of sounds played once has one voice at least, not " + count);
        this.voices = voices;
        buffers = new int[count];
        nodes = new String[count];
        volumes = new float[count];
        starts = new long[count];
    }

    int size() {
        return buffers.length;
    }

    /** The voices playing. */
    int playing() {
        int count = 0;
        for (int buffer : buffers) {
            if (buffer != 0)
                ++count;
        }
        return count;
    }

    /** The sounds cut since the start because every voice was busy. */
    int cuts() {
        return cuts;
    }

    /**
     * Plays a buffer at a gain (its volume times the gain of its node): a free voice, else the one of the oldest sound,
     * cut (DEBUG). Returns the voice.
     */
    int play(int buffer, String node, float volume, float nodeGain) {
        if (buffer == 0)
            throw new IllegalArgumentException("No buffer 0");
        int voice = -1;
        int oldest = 0;
        for (int index = 0; index < buffers.length; ++index) {
            if (buffers[index] == 0) {
                voice = index;
                break;
            }
            if (starts[index] < starts[oldest])
                oldest = index;
        }
        if (voice < 0) {
            voice = oldest;
            voices.stop(voice);
            ++cuts;
            if (Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_SOUND))
                Logger.Debug(Logger.CATEGORY_SOUND, "The " + buffers.length + " voices of the sounds played once are "
                        + "busy: the oldest one is cut");
        }
        buffers[voice] = buffer;
        nodes[voice] = node;
        volumes[voice] = volume;
        starts[voice] = next++;
        voices.play(voice, buffer, volume * nodeGain);
        return voice;
    }

    /** Gives back the voices whose sound ended. */
    void update() {
        for (int index = 0; index < buffers.length; ++index) {
            if (buffers[index] != 0 && !voices.isPlaying(index))
                free(index);
        }
    }

    /** The node of a playing voice and its volume, for a new gain of the node ({@link #setGain}). */
    String nodeOf(int voice) {
        return buffers[voice] == 0 ? null : nodes[voice];
    }

    /** The gain of the node of a playing voice changed. */
    void setGain(int voice, float nodeGain) {
        if (buffers[voice] != 0)
            voices.setGain(voice, volumes[voice] * nodeGain);
    }

    /** The buffer is deleted: the voices that play it stop. */
    void detach(int buffer) {
        for (int index = 0; index < buffers.length; ++index) {
            if (buffers[index] == buffer) {
                voices.stop(index);
                free(index);
            }
        }
    }

    /** Every voice stops. */
    void stopAll() {
        for (int index = 0; index < buffers.length; ++index) {
            if (buffers[index] != 0) {
                voices.stop(index);
                free(index);
            }
        }
    }

    private void free(int voice) {
        buffers[voice] = 0;
        nodes[voice] = null;
    }
}
