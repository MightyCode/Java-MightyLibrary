package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.lwjgl.openal.AL10.*;
import static org.lwjgl.openal.AL11.AL_SAMPLE_OFFSET;

/**
 * The sounds an OpenAL device decodes while they play. Each voice has a queue of a few chunks, that a thread of the
 * device fills: the main thread only asks (play, stop, loop) and never waits for a decoding. A lock guards the queues and
 * their positions, and is never held during a decoding: a chunk decoded for a voice that was asked something else
 * meanwhile is thrown away.
 * Sounds played together share the queue of their first voice, each on its own source: their chunks have the same places
 * and lengths, and all the sources start and stop at once, so that they stay together to the sample.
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

    // A place of a queue and the samples it holds: from a place of the sound, with the jumps of its loop
    private static final class Chunk {
        long start;
        int frames;
        // The last place of the chunk where the loop jumps back to its start, -1 for none
        int lastJump;
        // What the chunk after it starts with
        long next;
    }

    // What the source of a voice plays: a sound alone, or one of those of a queue
    private static final class Track {
        final int source;
        // Those of the chunks of the queue, made for its first stream
        final int[] buffers = new int[CHUNKS];
        // Null: nothing to play
        Streamed streamed;

        // Of the thread that decodes, without the lock
        Streamed read;
        ISoundStream reading;
        // -1: unknown
        long readingPosition;

        Track(int source) {
            this.source = source;
        }
    }

    // Guarded by the lock
    private static final class Voice {
        private static final Track[] NOTHING = {};
        private static final int[] NO_SOURCE = {};

        final Track own;
        private final Track[] alone;
        private final int[] itsSource;
        final Chunk[] chunks = new Chunk[CHUNKS];
        // Those queued: from this one, in the order of the array, which is a ring
        int first;
        int queued;

        // What its queue plays: nothing, its own track, or those of the voices played together, whose first one gives
        // the length and the loop. Never changed, replaced
        Track[] tracks = NOTHING;
        int[] sources = NO_SOURCE;
        // The voice whose queue plays its track: the first one of those played together
        Voice leader = this;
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

        Voice(int source) {
            own = new Track(source);
            alone = new Track[]{own};
            itsSource = new int[]{source};
            for (int i = 0; i < CHUNKS; ++i)
                chunks[i] = new Chunk();
        }

        void playAlone() {
            tracks = alone;
            sources = itsSource;
        }

        void playTogether(Voice[] voices) {
            tracks = new Track[voices.length];
            sources = new int[voices.length];
            for (int i = 0; i < voices.length; ++i) {
                voices[i].leader = this;
                tracks[i] = voices[i].own;
                sources[i] = tracks[i].source;
            }
        }

        boolean isIdle() {
            return tracks.length == 0;
        }

        // The sound whose length and loop are those of the queue
        ISoundStreamSource source() {
            return tracks[0].streamed.source;
        }

        // Its last sample is in the queue
        boolean isAllQueued() {
            return !loop && next >= source().frames();
        }
    }

    // What a chunk was decoded for
    private static final class Order {
        Track[] tracks;
        // What each track plays, and the first one, whose length and loop are those of the order
        Streamed[] streamed = {};
        ISoundStreamSource source;
        // What the track of the voice plays, in its queue or in the one of another; set without order too
        Streamed own;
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
    // Of the voices, their queues and their tracks: one for all, as a track goes from a queue to another
    private final Object lock = new Object();

    // Tests: false, they decode by calls of fill
    boolean threaded = true;
    // Tests: run between the queues of two sources played together, null for none
    Runnable betweenSources;
    private Thread thread;
    private final Object signal = new Object();
    private boolean asked;
    private volatile boolean ended;

    // Of the thread that decodes: the chunk between its decoding and its queue
    private final Order order = new Order();
    private final Chunk decoded = new Chunk();
    // Of each track of the order
    private ShortBuffer[] samples = {};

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
        synchronized (lock) {
            for (Voice voice : voices) {
                if (voice.own.streamed == streamed)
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
        synchronized (lock) {
            give(voice.own, streamed);
            voice.playAlone();
            launch(voice, seconds, loop);
        }
        start();
        ask();
        return true;
    }

    /**
     * The sounds of these numbers, each on its voice, as one: the first one gives the length and the loop, a shorter one
     * ends in silence, a longer one is cut. The sources are stopped, without buffer. A sound whose decoding fails is
     * silent; false if all of them did before.
     */
    boolean playTogether(int[] indices, int[] numbers, float seconds, boolean loop) {
        boolean plays = false;
        for (int number : numbers)
            plays |= !sources.get(number).failed;
        if (!plays)
            return false;
        Voice[] played = new Voice[indices.length];
        for (int i = 0; i < indices.length; ++i)
            played[i] = voices[indices[i]];
        synchronized (lock) {
            for (int i = 0; i < played.length; ++i)
                give(played[i].own, sources.get(numbers[i]));
            played[0].playTogether(played);
            launch(played[0], seconds, loop);
        }
        start();
        ask();
        return true;
    }

    private static void give(Track track, Streamed streamed) {
        if (track.buffers[0] == 0) {
            for (int i = 0; i < CHUNKS; ++i)
                track.buffers[i] = alGenBuffers();
        }
        track.streamed = streamed;
    }

    private static void launch(Voice voice, float seconds, boolean loop) {
        voice.loop = loop;
        ISoundStreamSource source = voice.source();
        // As in a buffer: the last sample for a position that a rounding put at the end
        startAt(voice, Math.min(Math.round((double) seconds * source.sampleRate()), source.frames() - 1));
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
        alSourceStopv(voice.sources);
        for (int source : voice.sources)
            alSourcei(source, AL_BUFFER, 0);
        voice.first = 0;
        voice.queued = 0;
    }

    /** With those it plays together with. */
    void stop(int index) {
        synchronized (lock) {
            Voice voice = voices[index].leader;
            if (voice.isIdle())
                return;
            empty(voice);
            ++voice.launch;
            for (Track track : voice.tracks)
                track.streamed = null;
            voice.tracks = Voice.NOTHING;
            voice.sources = Voice.NO_SOURCE;
            for (Voice other : voices) {
                if (other.leader == voice)
                    other.leader = other;
            }
        }
        // Its reading is closed
        ask();
    }

    /** What is queued may no longer be what follows: it is made again from the position heard. */
    void setLoop(int index, boolean loop) {
        synchronized (lock) {
            Voice voice = voices[index].leader;
            if (voice.isIdle() || voice.loop == loop)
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
        long loopEnd = voice.source().loopEnd();
        if (voice.queued == 0)
            return false;
        int offset = alGetSourcei(voice.sources[0], AL_SAMPLE_OFFSET);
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
        synchronized (lock) {
            Voice voice = voices[index].leader;
            if (voice.isIdle() || haveFailed(voice.tracks) || isCut(voice))
                return false;
            return !voice.isAllQueued() || (voice.queued > 0 && !hasStopped(voice));
        }
    }

    // Each of them: nothing is heard any more
    private static boolean haveFailed(Track[] tracks) {
        for (Track track : tracks) {
            if (!track.streamed.failed)
                return false;
        }
        return true;
    }

    // All that was queued is played: the output is lost, or nothing came after. One of the sources is enough: the others
    // are about to stop, or are no longer with it
    private static boolean hasStopped(Voice voice) {
        if (!voice.begun)
            return false;
        for (int source : voice.sources) {
            if (alGetSourcei(source, AL_SOURCE_STATE) == AL_STOPPED)
                return true;
        }
        return false;
    }

    // The output was lost before its last sample was queued: what its queue held is not heard
    private boolean isCut(Voice voice) {
        if (!voice.cut && hasStopped(voice) && !voice.isAllQueued() && !connected.getAsBoolean())
            voice.cut = true;
        return voice.cut;
    }

    /** Before the output is opened again: after it, a voice cut by the loss would look like one that ran dry. */
    void followOutput() {
        synchronized (lock) {
            for (Voice voice : voices) {
                if (!voice.isIdle())
                    isCut(voice);
            }
        }
    }

    /** The position heard in the sound, in seconds. */
    float playedSeconds(int index) {
        synchronized (lock) {
            Voice voice = voices[index].leader;
            return voice.isIdle() ? 0 : (float) ((double) position(voice) / voice.source().sampleRate());
        }
    }

    private long position(Voice voice) {
        ISoundStreamSource source = voice.source();
        if (voice.queued > 0 && !hasStopped(voice)) {
            // From the start of the queue, the chunks played and still in it included
            int offset = alGetSourcei(voice.sources[0], AL_SAMPLE_OFFSET);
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
            synchronized (lock) {
                int[] buffers = voices[index].own.buffers;
                for (int i = 0; i < CHUNKS; ++i) {
                    if (buffers[i] != 0)
                        alDeleteBuffers(buffers[i]);
                    buffers[i] = 0;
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
                plays |= voice.own.read != null;
            }
        }
        return plays;
    }

    // True if a chunk was decoded, wanted or not
    private boolean fillOne(Voice voice) {
        boolean ordered = order(voice);
        // Stopped, or it plays another sound, maybe with another voice
        if (voice.own.read != null && voice.own.read != order.own)
            closeReading(voice.own);
        if (!ordered)
            return false;

        for (int i = 0; i < order.tracks.length; ++i) {
            Streamed streamed = order.streamed[i];
            try {
                // Stopped and deleted meanwhile
                if (!decode(order.tracks[i], streamed, i))
                    return false;
            } catch (RuntimeException | Error e) {
                // Whatever it is (no memory left): the thread goes on for the other sounds
                boolean alone = order.tracks.length == 1;
                Logger.Error(Logger.CATEGORY_SOUND, "The decoding of the sound " + streamed.source + " failed: it "
                        + (alone ? "stops" : "is silent, those played with it go on"), e);
                // Its silence could not be made either
                if (streamed.failed)
                    failOrdered();
                streamed.failed = true;
                // This chunk again, with its silence
                return !alone;
            }
        }
        queue(voice);
        // The errors of OpenAL are those of each thread
        if (device.reportError("al stream", order.source)) {
            failOrdered();
            return false;
        }
        return true;
    }

    private void failOrdered() {
        for (int i = 0; i < order.tracks.length; ++i)
            order.streamed[i].failed = true;
    }

    // What the voice needs now, in order. False if it is nothing
    private boolean order(Voice voice) {
        synchronized (lock) {
            order.own = voice.own.streamed;
            if (voice.isIdle() || haveFailed(voice.tracks) || isCut(voice))
                return false;
            if (hasStopped(voice) && !voice.isAllQueued())
                runDry(voice);
            takePlayed(voice);
            if (voice.queued == CHUNKS || voice.isAllQueued())
                return false;
            order.tracks = voice.tracks;
            if (order.streamed.length < voice.tracks.length)
                order.streamed = new Streamed[voice.tracks.length];
            for (int i = 0; i < voice.tracks.length; ++i)
                order.streamed[i] = voice.tracks[i].streamed;
            order.source = voice.source();
            order.launch = voice.launch;
            order.loop = voice.loop;
            order.next = voice.next;
            return true;
        }
    }

    // It goes on where it stopped: nothing is skipped. All its sources stop, to start again together
    private void runDry(Voice voice) {
        alSourceStopv(voice.sources);
        voice.begun = false;
        //noinspection NonAtomicOperationOnVolatileField: only on the thread that decodes
        if (++underruns == 1)
            Logger.Warn(Logger.CATEGORY_SOUND, "The sound " + voice.source() + " waited for its samples: a "
                    + "short silence (a computer too busy?)");
    }

    // Those played by every source: the last ones may be one behind the first
    private static void takePlayed(Voice voice) {
        int played = CHUNKS;
        for (int source : voice.sources)
            played = Math.min(played, alGetSourcei(source, AL_BUFFERS_PROCESSED));
        take(voice, played);
    }

    private static void take(Voice voice, int chunks) {
        for (int i = 0; i < chunks; ++i) {
            for (int source : voice.sources)
                alSourceUnqueueBuffers(source);
            voice.first = (voice.first + 1) % CHUNKS;
            --voice.queued;
        }
    }

    private boolean openReading(Track track, Streamed streamed) {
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
        track.read = streamed;
        track.reading = reading;
        track.readingPosition = 0;
        return true;
    }

    private void closeReading(Track track) {
        if (track.read == null)
            return;
        Streamed streamed = track.read;
        track.read = null;
        openReadings.decrementAndGet();
        try {
            track.reading.close();
        } catch (RuntimeException | Error e) {
            Logger.LogException("The reading of the sound " + streamed.source + " can't be closed", e);
        }
        track.reading = null;
        streamed.endReading();
    }

    // The next chunk of a track: the places are those of the first one of the order, the samples its own. False once
    // its sound is deleted
    private boolean decode(Track track, Streamed streamed, int index) {
        ISoundStreamSource source = order.source;
        int channels = streamed.source.channels();
        int frames = Math.max(1, Math.round(source.sampleRate() * CHUNK_SECONDS));
        ShortBuffer samples = room(index, frames * channels);
        if (!streamed.failed && track.read != streamed) {
            closeReading(track);
            if (!openReading(track, streamed))
                return false;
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
            int read = streamed.failed ? silence(samples, done * channels, wanted, channels)
                    : read(track, samples, at, done * channels, wanted, channels);
            at += read;
            done += read;
        }
        decoded.frames = done;
        decoded.next = at;
        samples.limit(done * channels).position(0);
        return true;
    }

    // Its samples, emptied
    private ShortBuffer room(int index, int size) {
        if (samples.length <= index)
            samples = Arrays.copyOf(samples, index + 1);
        if (samples[index] == null || samples[index].capacity() < size) {
            MemoryUtil.memFree(samples[index]);
            samples[index] = null;
            samples[index] = MemoryUtil.memAllocShort(size);
        }
        samples[index].clear();
        return samples[index];
    }

    private static int read(Track track, ShortBuffer samples, long at, int offset, int wanted, int channels) {
        // Shorter than the first one of those it plays with
        long left = track.read.source.frames() - at;
        if (left <= 0)
            return silence(samples, offset, wanted, channels);
        if (track.readingPosition != at) {
            track.readingPosition = -1;
            track.reading.seek(at);
        }
        int most = (int) Math.min(wanted, left);
        samples.limit(offset + most * channels).position(offset);
        int read = Math.min(track.reading.read(samples), most);
        if (read > 0) {
            track.readingPosition = at + read;
            return read;
        }
        // The file is shorter than it tells (truncated): silence, so that its positions stay right
        track.readingPosition = -1;
        return silence(samples, offset, most, channels);
    }

    private static int silence(ShortBuffer samples, int offset, int frames, int channels) {
        samples.limit(offset + frames * channels);
        for (int i = 0; i < frames * channels; ++i)
            samples.put(offset + i, (short) 0);
        return frames;
    }

    private void queue(Voice voice) {
        synchronized (lock) {
            if (voice.launch != order.launch || voice.loop != order.loop)
                return;
            int place = (voice.first + voice.queued) % CHUNKS;
            Chunk chunk = voice.chunks[place];
            chunk.start = decoded.start;
            chunk.frames = decoded.frames;
            chunk.lastJump = decoded.lastJump;
            for (int i = 0; i < voice.tracks.length; ++i) {
                ISoundStreamSource source = voice.tracks[i].streamed.source;
                alBufferData(voice.tracks[i].buffers[place],
                        source.channels() == 1 ? AL_FORMAT_MONO16 : AL_FORMAT_STEREO16, samples[i], source.sampleRate());
            }
            for (int i = 0; i < voice.tracks.length; ++i) {
                if (i > 0 && betweenSources != null)
                    betweenSources.run();
                alSourceQueueBuffers(voice.sources[i], voice.tracks[i].buffers[place]);
            }
            // The queue ran dry during the decoding: OpenAL counts this chunk as played, unheard. Looked at after it
            // is queued, for a source may stop until then, alone if it is between the queues of two of them
            if (hasStopped(voice)) {
                if (isCut(voice))
                    return;
                runDry(voice);
                take(voice, voice.queued);
            }
            ++voice.queued;
            voice.next = decoded.next;
            if (!voice.begun) {
                alSourcePlayv(voice.sources);
                voice.begun = true;
            }
        }
    }

    private void closeReadings() {
        for (Voice voice : voices)
            closeReading(voice.own);
        for (ShortBuffer some : samples)
            MemoryUtil.memFree(some);
        samples = new ShortBuffer[0];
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
