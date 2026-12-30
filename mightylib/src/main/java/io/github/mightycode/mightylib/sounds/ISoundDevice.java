package io.github.mightycode.mightylib.sounds;

/**
 * What plays the sounds of a {@link SoundService}: a fixed number of voices, each playing one buffer at a time, the
 * buffers of the sounds. A stream is one of them for every call: the device decodes it while it plays, and a voice that
 * loops it goes back to the start of its loop points. No rule here: which sound has a voice, its volume and its side are
 * computed by the service.
 * Main thread of the engine, except the buffers, made by the workers too.
 */
public interface ISoundDevice extends ISoundBuffers {
    /**
     * Makes the voices, once.
     *
     * @return the voices made, designated by their index from 0: fewer than wanted when the device refuses more
     */
    int openVoices(int wanted);

    /** The time since the previous call, in seconds: once per tick, before the voices are read. */
    void update(float seconds);

    /**
     * False while the output is lost (headphones unplugged, nothing to replace them): the service gives no voice, the
     * time of the sounds goes on.
     */
    boolean isConnected();

    /**
     * The side the voice is heard from, kept until the next call; before {@link #play} or {@link #playTogether} for a
     * new sound. The distance is already in the volume.
     *
     * @param placed false: the sound is heard as recorded, both sides of a stereo file included; true: as one point
     * @param pan    from -1 (left) to 1 (right), 0 for a sound heard as recorded
     */
    void setPan(int voice, boolean placed, float pan);

    /**
     * Plays a buffer from a position in seconds, below its duration; the voice leaves what it played.
     *
     * @return false if the device refuses this buffer (an ERROR line): the voice stays silent
     */
    boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch);

    /**
     * Plays several streams of the same sample rate as one, together to the sample until they stop: at their start,
     * after each loop and after a decoding too slow. The first one gives the length and the loop points; a shorter one
     * is completed by silence, a longer one is cut. They are heard at their own pitch until {@link #setPitchTogether},
     * each voice as its last {@link #setPan} says. A stream whose decoding fails is silent, the others go on.
     * The voices leave what they played, and are stopped together: once one is, all of them are silent, each still to be
     * stopped.
     *
     * @param voices  one per stream, each once
     * @param volumes one per stream, then changed by {@link #setVolume}
     * @return false if the device refuses them (an ERROR line): the voices stay silent
     */
    boolean playTogether(int[] voices, int[] streams, float seconds, boolean loop, float[] volumes);

    void setVolume(int voice, float volume);

    void setPitch(int voice, float pitch);

    /**
     * Changes the pitch of the voices of a {@link #playTogether}, all at the same moment: they stay together to the
     * sample. By default one after the other, for a device whose voices do not move between two calls.
     */
    default void setPitchTogether(int[] voices, float pitch) {
        for (int voice : voices)
            setPitch(voice, pitch);
    }

    void setLoop(int voice, boolean loop);

    /** The voice is silent and holds its buffer no more. */
    void stop(int voice);

    /** False once the buffer is played to its end, the voice stopped, or cut by the loss of the output. */
    boolean isPlaying(int voice);

    /** The position in the buffer of a voice that plays, in seconds. */
    float playedSeconds(int voice);

    /** Nothing is heard: no output. */
    boolean isSilent();

    /** The streams made and not deleted. */
    default int keptStreams() { return 0; }

    /** The streams being decoded, one per voice. */
    default int openStreams() { return 0; }

    /** How many times, since the start, a voice was silent for want of decoded samples. */
    default long streamUnderruns() { return 0; }

    /** The voices are deleted, before the buffers. */
    void closeVoices();

    /** Closes the output, after the buffers. */
    void terminate();
}
