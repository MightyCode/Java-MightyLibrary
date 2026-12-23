package io.github.mightycode.mightylib.sounds;

import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.Objects;

/**
 * The decoded samples of a sound, until they are sent to the sound device.
 */
public final class SoundLoadInfo {
    // Samples (all channels) decoded between two checks of the cancellation
    private static final int CHUNK_SAMPLES = 64 * 1024;

    private final int channels;
    private final int sampleRate;
    private ShortBuffer buffer;
    // Buffer allocated by MemoryUtil (decoded files): freed by release; a BufferUtils buffer is left to the GC
    private boolean nativeBuffer;

    public SoundLoadInfo(int channels, int sampleRate, ShortBuffer buffer, boolean nativeBuffer) {
        this.channels = channels;
        this.sampleRate = sampleRate;
        this.buffer = Objects.requireNonNull(buffer, "buffer");
        this.nativeBuffer = nativeBuffer;
    }

    /**
     * Decodes a whole sound at once, for a short one. The source stays the caller's; the samples are in native memory,
     * freed by {@link #release()}.
     *
     * @param checkCancelled called between two chunks, throws to stop
     * @throws IllegalArgumentException for a sound without end ({@link ISoundStreamSource#ENDLESS})
     */
    public static SoundLoadInfo Read(ISoundStreamSource source, Runnable checkCancelled) {
        if (source.frames() == ISoundStreamSource.ENDLESS)
            throw new IllegalArgumentException("The sound " + source + " has no end: it can't be decoded whole");
        checkCancelled.run();
        int channels = source.channels();
        ShortBuffer samples = MemoryUtil.memAllocShort(Math.toIntExact(source.frames() * channels));
        boolean done = false;
        try (ISoundStream stream = source.open()) {
            int decoded = 0;
            while (decoded < samples.capacity()) {
                checkCancelled.run();
                samples.limit(Math.min(samples.capacity(), decoded + CHUNK_SAMPLES)).position(decoded);
                int read = stream.read(samples);
                if (read == 0)
                    break;
                decoded += read * channels;
            }
            samples.limit(decoded).position(0);
            done = true;
            return new SoundLoadInfo(channels, source.sampleRate(), samples, true);
        } finally {
            if (!done)
                MemoryUtil.memFree(samples);
        }
    }

    public int getChannels() {
        return channels;
    }

    public int getSampleRate() {
        return sampleRate;
    }

    // The samples; null once released
    public ShortBuffer getBuffer() {
        return buffer;
    }

    /** The duration of the samples, in seconds; 0 once released. */
    public float duration() {
        return buffer == null ? 0 : (float) ((double) (buffer.remaining() / channels) / sampleRate);
    }

    public boolean isNativeBuffer() {
        return nativeBuffer;
    }

    // The decoded samples are no longer needed (sent to OpenAL, or loading abandoned)
    public void release() {
        if (nativeBuffer && buffer != null)
            MemoryUtil.memFree(buffer);

        buffer = null;
        nativeBuffer = false;
    }
}
