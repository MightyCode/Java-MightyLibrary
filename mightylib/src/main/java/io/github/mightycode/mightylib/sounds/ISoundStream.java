package io.github.mightycode.mightylib.sounds;

import java.nio.ShortBuffer;

/**
 * One reading of an {@link ISoundStreamSource}, from its start: gives the samples chunk after chunk. It knows nothing
 * of the loop, made by its caller. Used by one thread at a time, not always the same one.
 */
public interface ISoundStream extends AutoCloseable {
    /**
     * Decodes the next samples into a direct buffer, from its position, which moves after them: 16 bits, the channels
     * interleaved. May give fewer than there is room for; an exception stops the sound (an ERROR line).
     *
     * @return the samples per channel given, 0 only at the end
     */
    int read(ShortBuffer samples);

    /**
     * The next {@link #read} starts exactly at this sample.
     *
     * @param frame in samples per channel, from 0 to {@link ISoundStreamSource#frames}
     */
    void seek(long frame);

    @Override
    void close();
}
