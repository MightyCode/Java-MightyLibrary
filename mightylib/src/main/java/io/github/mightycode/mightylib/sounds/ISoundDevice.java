package io.github.mightycode.mightylib.sounds;

import org.joml.Vector3fc;

/**
 * What plays the sounds of a {@link SoundService}: a fixed number of voices, each playing one buffer at a time, the
 * buffers of the sounds and the listener. No rule here: which sound has a voice is the choice of the service. Main thread
 * of the engine, except the buffers, made by the workers too.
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
     * Where the voice is heard, kept until the next call; before {@link #play} for a new sound.
     *
     * @param relative          the position is relative to the listener
     * @param referenceDistance the distance up to which the sound keeps its volume
     */
    void setSpace(int voice, boolean relative, Vector3fc position, Vector3fc speed, float referenceDistance);

    /**
     * Plays a buffer from a position in seconds, below its duration; the voice leaves what it played.
     *
     * @return false if the device refuses this buffer (an ERROR line): the voice stays silent
     */
    boolean play(int voice, int buffer, float seconds, boolean loop, float volume, float pitch);

    void setVolume(int voice, float volume);

    void setPitch(int voice, float pitch);

    void setLoop(int voice, boolean loop);

    /** The voice is silent and holds its buffer no more. */
    void stop(int voice);

    /** False once the buffer is played to its end, the voice stopped, or cut by the loss of the output. */
    boolean isPlaying(int voice);

    /** The position in the buffer of a voice that plays, in seconds. */
    float playedSeconds(int voice);

    ISoundListener getListener();

    /** Nothing is heard: no output. */
    boolean isSilent();

    /** The voices are deleted, before the buffers. */
    void closeVoices();

    /** Closes the output, after the buffers. */
    void terminate();
}
