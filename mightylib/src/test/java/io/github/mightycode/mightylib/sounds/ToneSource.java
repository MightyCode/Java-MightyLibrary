package io.github.mightycode.mightylib.sounds;

import org.lwjgl.BufferUtils;

import java.nio.ShortBuffer;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// A stream made by the code of the tests: samples that tell their place, with a decoding that fails, waits or gives
// little at a time when the test says so. Counts its readings and its release
final class ToneSource implements ISoundStreamSource {
    private final int channels;
    private final int rate;
    private final int frames;
    private final int loopStart;
    private final int loopEnd;

    final AtomicInteger open = new AtomicInteger();
    final AtomicInteger opened = new AtomicInteger();
    final AtomicInteger seeks = new AtomicInteger();
    final AtomicInteger released = new AtomicInteger();
    // A decoding at this place or after fails; nothing is left at this place or after
    volatile int failsAt = Integer.MAX_VALUE;
    volatile int endsAt = Integer.MAX_VALUE;
    volatile int mostFrames = Integer.MAX_VALUE;
    // Its size can't be told
    volatile boolean sizeFails;
    // Without end, whatever its number of samples
    volatile boolean endless;
    // Heard with the same tone, it leaves nothing
    volatile boolean opposite;
    // Each decoding waits for it, and tells it waits
    volatile CountDownLatch held;
    final CountDownLatch waits = new CountDownLatch(1);
    // Runs once, during the next decoding
    volatile Runnable meanwhile;

    ToneSource(int channels, int rate, int frames, int loopStart, int loopEnd) {
        this.channels = channels;
        this.rate = rate;
        this.frames = frames;
        this.loopStart = loopStart;
        this.loopEnd = loopEnd;
    }

    ToneSource(int channels, int rate, int frames) {
        this(channels, rate, frames, 0, frames);
    }

    // Two tones whose periods never meet again in the length of a test
    short sample(int frame, int channel) {
        double time = (double) frame / rate;
        short sample = (short) (8000 * Math.sin(2 * Math.PI * (channel == 0 ? 440 : 610) * time)
                + 6000 * Math.sin(2 * Math.PI * 3.7 * time));
        return opposite ? (short) -sample : sample;
    }

    ToneSource opposite() {
        opposite = true;
        return this;
    }

    ToneSource endless() {
        endless = true;
        return this;
    }

    // The samples heard by the one who loops it or not from there, for a buffer
    SoundLoadInfo heard(int from, int count, boolean loop) {
        ShortBuffer samples = BufferUtils.createShortBuffer(count * channels);
        int at = from;
        for (int i = 0; i < count; ++i) {
            if (loop && at == loopEnd)
                at = loopStart;
            for (int channel = 0; channel < channels; ++channel)
                samples.put(at < frames ? sample(at, channel) : 0);
            ++at;
        }
        return new SoundLoadInfo(channels, rate, samples.flip(), false);
    }

    @Override
    public int channels() { return channels; }

    @Override
    public int sampleRate() { return rate; }

    @Override
    public long frames() { return endless ? ENDLESS : frames; }

    @Override
    public long loopStart() { return loopStart; }

    @Override
    public long loopEnd() { return endless && loopEnd == frames ? ENDLESS : loopEnd; }

    @Override
    public long bytes() {
        if (sizeFails)
            throw new IllegalStateException("a source of the game is wrong");
        return 1000;
    }

    @Override
    public ISoundStream open() {
        if (released.get() > 0)
            throw new AssertionError("Opened once released");
        open.incrementAndGet();
        opened.incrementAndGet();
        return new Reading();
    }

    @Override
    public void release() {
        if (open.get() != 0)
            throw new AssertionError("Released with " + open.get() + " readings");
        released.incrementAndGet();
    }

    @Override
    public String toString() { return "tone"; }

    private final class Reading implements ISoundStream {
        private int at;
        private boolean closed;

        @Override
        public int read(ShortBuffer samples) {
            if (closed)
                throw new AssertionError("Read once closed");
            CountDownLatch latch = held;
            if (latch != null) {
                waits.countDown();
                try {
                    if (!latch.await(10, TimeUnit.SECONDS))
                        throw new AssertionError("Held too long");
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
            }
            Runnable task = meanwhile;
            if (task != null) {
                meanwhile = null;
                task.run();
            }
            if (at >= failsAt)
                throw new IllegalStateException("fails at " + at);
            int count = Math.min(Math.min(mostFrames, samples.remaining() / channels),
                    Math.min(endless ? Integer.MAX_VALUE : frames, endsAt) - at);
            for (int i = 0; i < count; ++i, ++at) {
                for (int channel = 0; channel < channels; ++channel)
                    samples.put(sample(at, channel));
            }
            return Math.max(0, count);
        }

        @Override
        public void seek(long frame) {
            if (frame < 0 || frame > frames())
                throw new AssertionError("Moved to " + frame + " of " + frames());
            seeks.incrementAndGet();
            at = (int) frame;
        }

        @Override
        public void close() {
            if (closed)
                throw new AssertionError("Closed twice");
            closed = true;
            open.decrementAndGet();
        }
    }
}
