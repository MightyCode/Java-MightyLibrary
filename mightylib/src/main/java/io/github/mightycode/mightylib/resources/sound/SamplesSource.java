package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;

import java.nio.ShortBuffer;

/** The samples of a sound decoded whole, given as a stream: a layer of a music in a format that has no stream. */
final class SamplesSource implements ISoundStreamSource {
    private final SoundLoadInfo samples;
    private final long frames;
    private final String name;

    /** The samples belong to this source, which releases them. */
    SamplesSource(SoundLoadInfo samples, String name) {
        this.samples = samples;
        this.name = name;
        frames = samples.getBuffer().remaining() / samples.getChannels();
    }

    @Override
    public int channels() { return samples.getChannels(); }

    @Override
    public int sampleRate() { return samples.getSampleRate(); }

    @Override
    public long frames() { return frames; }

    @Override
    public long bytes() { return frames * channels() * Short.BYTES; }

    @Override
    public ISoundStream open() { return new Reading(samples.getBuffer().slice(), channels()); }

    @Override
    public void release() { samples.release(); }

    @Override
    public String toString() { return name; }

    private static final class Reading implements ISoundStream {
        private final ShortBuffer left;
        private final int channels;
        private final int end;

        Reading(ShortBuffer samples, int channels) {
            left = samples;
            this.channels = channels;
            end = samples.limit();
        }

        @Override
        public int read(ShortBuffer samples) {
            int count = Math.min(samples.remaining() / channels, (end - left.position()) / channels);
            left.limit(left.position() + count * channels);
            samples.put(left);
            left.limit(end);
            return count;
        }

        @Override
        public void seek(long frame) { left.position(Math.toIntExact(frame * channels)); }

        // The samples belong to the source
        @Override
        public void close() {}
    }
}
