package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SAMPLE_OFFSET;

/**
 * The sounds an OpenAL device decodes while they play. Each voice has a queue of a few chunks, that a thread of the
 * device fills: the main thread only asks (play, stop, loop) and never waits for a decoding. The lock of a voice guards
 * its queue and its position, and is never held during a decoding: a chunk decoded for a voice that was asked something
 * else meanwhile is thrown away.
 */
final class SoundStreamer {
    static final int CHUNKS = 4;
    static final float CHUNK_SECONDS = 0.2f;
    // Between two looks at the queues, in milliseconds: a queue lasts more, up to a pitch of 20
    private static final long PERIOD = 40;
    // How long the end of the engine waits for the decoding of a chunk, in milliseconds
    private static final long END_WAIT = 1000;

    // A source under its number, until its deletion and the end of its last reading
    private static final class Streamed {
        final ISoundStreamSource source;
        // Its decoding failed (an ERROR): never played again
        volatile boolean failed;
        private int readings;
        private boolean deleted;

        Streamed(ISoundStreamSource source) {
            this.source = source;
        }

        // False once deleted
        synchronized boolean startReading() {
            if (deleted)
                return false;
            ++readings;
            return true;
        }

        synchronized void endReading() {
            if (--readings == 0 && deleted)
                source.release();
        }

        synchronized void delete() {
            if (deleted)
                return;
            deleted = true;
            if (readings == 0)
                source.release();
        }
    }

    // A buffer of a queue and the samples it holds: from a place of the sound, with the jumps of its loop
    private static final class Chunk {
        int buffer;
        long start;
        int frames;
        // The last place of the chunk where the loop jumps back to its start, -1 for none
        int lastJump;
    }

    // Guarded by its own lock, except the reading: of the thread that decodes
    private static final class Voice {
        final int source;
        final Chunk[] chunks = new Chunk[CHUNKS];
        // Those queued: from this one, in the order of the array, which is a ring
        int first;
        int queued;

        // Null: nothing to play
        Streamed streamed;
        // Changes when what is decoded meanwhile is no longer wanted
        int launch;
        boolean loop;
        // What the next chunk starts with; the end of the loop, or of the sound, when the last one goes up to it
        long next;
        // Some of it was given to OpenAL since its launch, or since its queue ran dry
        boolean begun;
        // Stopped by the loss of the output
        boolean cut;
        // The last position read while it played: where it goes on once cut
        long heard;

        Streamed read;
        ISoundStream reading;
        // -1: unknown
        long readingPosition;

        Voice(int source) {
            this.source = source;
            for (int i = 0; i < CHUNKS; ++i)
                chunks[i] = new Chunk();
        }

        // Its last sample is in the queue
        boolean isAllQueued() {
            return !loop && next >= streamed.source.frames();
        }
    }

    // What a chunk was decoded for
    private static final class Order {
        Streamed streamed;
        int launch;
        boolean loop;
        long next;
    }

    private final OpenALSoundDevice device;
    // Of the output; changed by the tests
    BooleanSupplier connected;
    // By number; filled by the workers too
    private final Map<Integer, Streamed> sources = new ConcurrentHashMap<>();
    private volatile Voice[] voices = {};

    // Tests: false, they decode by calls of fill
    boolean threaded = true;
    private Thread thread;
    private final Object signal = new Object();
    private boolean asked;
    private volatile boolean ended;

    // Of the thread that decodes: the chunk between its decoding and its queue
    private final Order order = new Order();
    private final Chunk decoded = new Chunk();
    private ShortBuffer samples;

    private final AtomicInteger openReadings = new AtomicInteger();
    private volatile long underruns;

    SoundStreamer(OpenALSoundDevice device, BooleanSupplier connected) {
        this.device = device;
        this.connected = connected;
    }

    // ---- The sources ----

    void add(int number, ISoundStreamSource source) {
        sources.put(number, new Streamed(source));
    }

    ISoundStreamSource source(int number) {
        Streamed streamed = sources.get(number);
        return streamed == null ? null : streamed.source;
    }

    /**
     * Released now, or by the thread that closes its last reading. False if a voice holds it: nothing is done, as
     * OpenAL does for a buffer.
     */
    boolean delete(int number) {
        Streamed streamed = sources.get(number);
        for (Voice voice : voices) {
            synchronized (voice) {
                if (voice.streamed == streamed)
                    return false;
            }
        }
        sources.remove(number);
        streamed.delete();
        return true;
    }

    int openReadings() { return openReadings.get(); }

    int keptSources() { return sources.size(); }

    long underruns() { return underruns; }

    // ---- The voices, on the main thread ----

    void openVoices(int[] sources) {
        Voice[] made = new Voice[sources.length];
        for (int voice = 0; voice < sources.length; ++voice)
            made[voice] = new Voice(sources[voice]);
        voices = made;
    }

    /** The source of the voice is stopped, without buffer. False if its decoding failed before. */
    boolean play(int index, int number, float seconds, boolean loop) {
        Streamed streamed = sources.get(number);
        if (streamed.failed)
            return false;
        Voice voice = voices[index];
        synchronized (voice) {
            if (voice.chunks[0].buffer == 0) {
                for (Chunk chunk : voice.chunks)
                    chunk.buffer = alGenBuffers();
            }
            voice.streamed = streamed;
            voice.loop = loop;
            // As in a buffer: the last sample for a position that a rounding put at the end
            startAt(voice, Math.min(Math.round((double) seconds * streamed.source.sampleRate()),
                    streamed.source.frames() - 1));
        }
        start();
        ask();
        return true;
    }

    // The queue is empty, or is emptied: what plays starts again from there
    private static void startAt(Voice voice, long frame) {
        empty(voice);
        ++voice.launch;
        voice.next = frame;
        voice.heard = frame;
        voice.begun = false;
        voice.cut = false;
    }

    private static void empty(Voice voice) {
        alSourceStop(voice.source);
        alSourcei(voice.source, AL_BUFFER, 0);
        voice.first = 0;
        voice.queued = 0;
    }

    void stop(int index) {
        Voice voice = voices[index];
        synchronized (voice) {
            if (voice.streamed == null)
                return;
            empty(voice);
            ++voice.launch;
            voice.streamed = null;
        }
        // Its reading is closed
        ask();
    }

    /** What is queued may no longer be what follows: it is made again from the position heard. */
    void setLoop(int index, boolean loop) {
        Voice voice = voices[index];
        synchronized (voice) {
            if (voice.streamed == null || voice.loop == loop)
                return;
            if (hasStopped(voice)) {
                // At its end, not for want of samples: it goes on
                if (voice.isAllQueued()) {
                    takePlayed(voice);
                    voice.begun = false;
                }
                voice.loop = loop;
            } else {
                boolean wrong = contradicts(voice, loop);
                long heard = position(voice);
                voice.loop = loop;
                if (wrong)
                    startAt(voice, heard);
            }
        }
        ask();
    }

    // A jump of the loop still to be heard, or a chunk past the end of the loop
    private static boolean contradicts(Voice voice, boolean loop) {
        long loopEnd = voice.streamed.source.loopEnd();
        if (voice.queued == 0)
            return false;
        int offset = alGetSourcei(voice.source, AL_SAMPLE_OFFSET);
        for (int i = 0; i < voice.queued; ++i) {
            Chunk chunk = voice.chunks[(voice.first + i) % CHUNKS];
            // Negative for a chunk still to be heard
            if (offset < chunk.frames && (loop ? chunk.lastJump < 0 && chunk.start + chunk.frames > loopEnd
                    : chunk.lastJump >= 0 && chunk.lastJump > offset))
                return true;
            offset -= chunk.frames;
        }
        return false;
    }

    /** False at its last sample, or once cut by the loss of the output or by a failure. */
    boolean isPlaying(int index) {
        Voice voice = voices[index];
        synchronized (voice) {
            if (voice.streamed == null || voice.streamed.failed || isCut(voice))
                return false;
            return !voice.isAllQueued() || (voice.queued > 0 && !hasStopped(voice));
        }
    }

    // All that was queued is played: the output is lost, or nothing came after
    private static boolean hasStopped(Voice voice) {
        return voice.begun && alGetSourcei(voice.source, AL_SOURCE_STATE) == AL_STOPPED;
    }

    // The output was lost before its last sample was queued: what its queue held is not heard
    private boolean isCut(Voice voice) {
        if (!voice.cut && hasStopped(voice) && !voice.isAllQueued() && !connected.getAsBoolean())
            voice.cut = true;
        return voice.cut;
    }

    /** Before the output is opened again: after it, a voice cut by the loss would look like one that ran dry. */
    void followOutput() {
        for (Voice voice : voices) {
            synchronized (voice) {
                if (voice.streamed != null)
                    isCut(voice);
            }
        }
    }

    /** The position heard in the sound, in seconds. */
    float playedSeconds(int index) {
        Voice voice = voices[index];
        synchronized (voice) {
            return voice.streamed == null ? 0
                    : (float) ((double) position(voice) / voice.streamed.source.sampleRate());
        }
    }

    private long position(Voice voice) {
        ISoundStreamSource source = voice.streamed.source;
        if (voice.queued > 0 && !hasStopped(voice)) {
            // From the start of the queue, the chunks played and still in it included
            int offset = alGetSourcei(voice.source, AL_SAMPLE_OFFSET);
            for (int i = 0; i < voice.queued; ++i) {
                Chunk chunk = voice.chunks[(voice.first + i) % CHUNKS];
                if (offset < chunk.frames) {
                    long position = chunk.start + offset;
                    voice.heard = chunk.lastJump > 0 ? inLoop(source, position) : position;
                    return voice.heard;
                }
                offset -= chunk.frames;
            }
        }
        if (isCut(voice))
            return voice.heard;
        return voice.loop ? inLoop(source, voice.next) : Math.min(voice.next, source.frames());
    }

    private static long inLoop(ISoundStreamSource source, long frame) {
        return (long) SoundLoop.Inside(frame, source.loopStart(), source.loopEnd());
    }

    /** Before the sources of the voices are deleted. */
    void closeVoices() {
        for (int index = 0; index < voices.length; ++index) {
            stop(index);
            Voice voice = voices[index];
            synchronized (voice) {
                for (Chunk chunk : voice.chunks) {
                    if (chunk.buffer != 0)
                        alDeleteBuffers(chunk.buffer);
                    chunk.buffer = 0;
                }
            }
        }
    }

    // ---- The thread ----

    private void start() {
        if (!threaded || thread != null)
            return;
        thread = EngineThreads.daemon(this::run, "MightyLibrary-Sound");
        thread.start();
    }

    // There is something to do: looked at without waiting
    private void ask() {
        synchronized (signal) {
            asked = true;
            signal.notifyAll();
        }
    }

    private void run() {
        device.runWithContext(() -> {
            try {
                while (!ended) {
                    boolean plays = fill();
                    synchronized (signal) {
                        if (!asked && !ended)
                            signal.wait(plays ? PERIOD : 0);
                        asked = false;
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                closeReadings();
            }
        });
    }

    /**
     * Fills the queues, one chunk of each voice in turn; on the thread that decodes only. False if no voice plays a
     * stream.
     */
    boolean fill() {
        boolean plays = false;
        boolean filled = true;
        while (filled && !ended) {
            filled = false;
            plays = false;
            for (Voice voice : voices) {
                filled |= fillOne(voice);
                plays |= voice.read != null;
            }
        }
        return plays;
    }

    // True if a chunk was decoded, wanted or not
    private boolean fillOne(Voice voice) {
        if (!order(voice)) {
            // Stopped, or it plays another sound
            if (voice.read != null && order.streamed != voice.read)
                closeReading(voice);
            return false;
        }
        Streamed streamed = order.streamed;
        try {
            if (voice.read != streamed) {
                closeReading(voice);
                // Stopped and deleted meanwhile
                if (!openReading(voice, streamed))
                    return false;
            }
            decode(voice, streamed.source);
        } catch (RuntimeException | Error e) {
            // Whatever it is (no memory left): the thread goes on for the other sounds
            streamed.failed = true;
            Logger.Error(Logger.CATEGORY_SOUND, "The decoding of the sound " + streamed.source + " failed: it stops", e);
            return false;
        }
        queue(voice, streamed.source);
        // The errors of OpenAL are those of each thread
        if (device.reportError("al stream", streamed.source)) {
            streamed.failed = true;
            return false;
        }
        return true;
    }

    // What the voice needs now, in order. False if it is nothing
    private boolean order(Voice voice) {
        synchronized (voice) {
            order.streamed = voice.streamed;
            if (voice.streamed == null || voice.streamed.failed || isCut(voice))
                return false;
            if (hasStopped(voice) && !voice.isAllQueued())
                runDry(voice);
            takePlayed(voice);
            if (voice.queued == CHUNKS || voice.isAllQueued())
                return false;
            order.launch = voice.launch;
            order.loop = voice.loop;
            order.next = voice.next;
            return true;
        }
    }

    // It goes on where it stopped: nothing is skipped
    private void runDry(Voice voice) {
        voice.begun = false;
        //noinspection NonAtomicOperationOnVolatileField: only on the thread that decodes
        if (++underruns == 1)
            Logger.Warn(Logger.CATEGORY_SOUND, "The sound " + voice.streamed.source + " waited for its samples: a "
                    + "short silence (a computer too busy?)");
    }

    private static void takePlayed(Voice voice) {
        take(voice, alGetSourcei(voice.source, AL_BUFFERS_PROCESSED));
    }

    private static void take(Voice voice, int chunks) {
        for (int i = 0; i < chunks; ++i) {
            alSourceUnqueueBuffers(voice.source);
            voice.first = (voice.first + 1) % CHUNKS;
            --voice.queued;
        }
    }

    private boolean openReading(Voice voice, Streamed streamed) {
        if (!streamed.startReading())
            return false;
        ISoundStream reading;
        try {
            reading = streamed.source.open();
        } catch (RuntimeException | Error e) {
            streamed.endReading();
            throw e;
        }
        openReadings.incrementAndGet();
        voice.read = streamed;
        voice.reading = reading;
        voice.readingPosition = 0;
        return true;
    }

    private void closeReading(Voice voice) {
        if (voice.read == null)
            return;
        Streamed streamed = voice.read;
        voice.read = null;
        openReadings.decrementAndGet();
        try {
            voice.reading.close();
        } catch (RuntimeException | Error e) {
            Logger.LogException("The reading of the sound " + streamed.source + " can't be closed", e);
        }
        voice.reading = null;
        streamed.endReading();
    }

    private void decode(Voice voice, ISoundStreamSource source) {
        int channels = source.channels();
        int frames = Math.max(1, Math.round(source.sampleRate() * CHUNK_SECONDS));
        if (samples == null || samples.capacity() < frames * channels) {
            MemoryUtil.memFree(samples);
            samples = null;
            samples = MemoryUtil.memAllocShort(frames * channels);
        }

        long end = order.loop ? source.loopEnd() : source.frames();
        long at = order.next;
        decoded.lastJump = -1;
        if (order.loop && at >= end) {
            at = inLoop(source, at);
            decoded.lastJump = 0;
        }
        decoded.start = at;

        int done = 0;
        while (done < frames) {
            if (at >= end) {
                if (!order.loop)
                    break;
                at = source.loopStart();
                decoded.lastJump = done;
            }
            int wanted = (int) Math.min(frames - done, end - at);
            int read = read(voice, at, done * channels, wanted, channels);
            at += read;
            done += read;
        }
        decoded.frames = done;
        order.next = at;
        samples.limit(done * channels).position(0);
    }

    private int read(Voice voice, long at, int offset, int wanted, int channels) {
        if (voice.readingPosition != at) {
            voice.readingPosition = -1;
            voice.reading.seek(at);
        }
        samples.limit(offset + wanted * channels).position(offset);
        int read = Math.min(voice.reading.read(samples), wanted);
        if (read > 0) {
            voice.readingPosition = at + read;
            return read;
        }
        // The file is shorter than it tells (truncated): silence, so that its positions stay right
        voice.readingPosition = -1;
        for (int i = 0; i < wanted * channels; ++i)
            samples.put(offset + i, (short) 0);
        return wanted;
    }

    private void queue(Voice voice, ISoundStreamSource source) {
        synchronized (voice) {
            if (voice.launch != order.launch || voice.loop != order.loop)
                return;
            Chunk chunk = voice.chunks[(voice.first + voice.queued) % CHUNKS];
            chunk.start = decoded.start;
            chunk.frames = decoded.frames;
            chunk.lastJump = decoded.lastJump;
            alBufferData(chunk.buffer, source.channels() == 1 ? AL_FORMAT_MONO16 : AL_FORMAT_STEREO16, samples,
                    source.sampleRate());
            alSourceQueueBuffers(voice.source, chunk.buffer);
            // The queue ran dry during the decoding: OpenAL counts this chunk as played, unheard. Looked at after it
            // is queued, for the source may stop until then
            if (hasStopped(voice)) {
                if (isCut(voice))
                    return;
                runDry(voice);
                take(voice, voice.queued);
            }
            ++voice.queued;
            voice.next = order.next;
            if (!voice.begun) {
                alSourcePlay(voice.source);
                voice.begun = true;
            }
        }
    }

    private void closeReadings() {
        for (Voice voice : voices)
            closeReading(voice);
        MemoryUtil.memFree(samples);
        samples = null;
    }

    /** After the voices, before the context: nothing is decoded any more, the sources left are released. */
    void terminate() {
        ended = true;
        ask();
        boolean stopped = true;
        if (thread != null) {
            stopped = waitForThread();
        } else {
            closeReadings();
        }
        if (!stopped)
            Logger.Error(Logger.CATEGORY_SOUND, "The decoding of a sound does not end: its memory is not freed");
        // A reading that does not end keeps its source
        for (Streamed streamed : sources.values())
            streamed.delete();
        sources.clear();
    }

    private boolean waitForThread() {
        boolean interrupted = false;
        long end = System.nanoTime() + END_WAIT * 1_000_000;
        long left = END_WAIT;
        while (thread.isAlive() && left > 0) {
            try {
                thread.join(left);
            } catch (InterruptedException e) {
                interrupted = true;
            }
            left = (end - System.nanoTime()) / 1_000_000;
        }
        if (interrupted)
            Thread.currentThread().interrupt();
        return !thread.isAlive();
    }
}
