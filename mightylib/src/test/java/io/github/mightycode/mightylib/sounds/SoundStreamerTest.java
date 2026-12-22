package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTThreadLocalContext;
import org.lwjgl.openal.SOFTLoopback;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The queues of the streams step by step, without their thread: a step is a call of fill, and the time is the samples
// asked to OpenAL Soft without output (ALC_SOFT_loopback)
class SoundStreamerTest {
    private static final int RATE = 44100;
    private static final int CHUNK = Math.round(RATE * SoundStreamer.CHUNK_SECONDS);
    // Of the samples heard, 1 for the loudest
    private static final float TOLERANCE = 1e-5f;
    // Samples OpenAL mixes with what the voice played before
    private static final int FADE = 2000;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0)
            problems.add(entry);
    };
    private OpenALSoundDevice device;
    private SoundStreamer streamer;

    @BeforeEach
    void open() {
        device = OpenALSoundDevice.OpenLoopback(RATE, false);
        assumeTrue(device != null, "no ALC_SOFT_loopback");
        streamer = device.streamer;
        streamer.threaded = false;
        device.openVoices(3);
        Logger.AddListener(listener);
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
        if (device == null)
            return;
        device.closeVoices();
        device.terminate();
        assertEquals(0, streamer.openReadings());
        assertEquals(0, streamer.keptSources());
    }

    // The next samples heard, the two sides interleaved
    private static float[] render(int frames) {
        float[] samples = new float[frames * 2];
        SOFTLoopback.alcRenderSamplesSOFT(
                ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext()), samples, frames);
        return samples;
    }

    private float[] renderFilled(int frames) {
        float[] samples = new float[frames * 2];
        // Smaller than a chunk, and never in step with them
        int step = 3001;
        for (int done = 0; done < frames; done += step) {
            streamer.fill();
            float[] some = render(Math.min(step, frames - done));
            System.arraycopy(some, 0, samples, done * 2, some.length);
        }
        return samples;
    }

    private int stream(ToneSource source) {
        int number = device.createStream(source);
        assertTrue(number > 0);
        return number;
    }

    private void play(int number, int frame, boolean loop) {
        assertTrue(device.play(0, number, (float) frame / RATE, loop, 1, 1));
    }

    // OpenAL lowers the last sample in a moment, not at once: nothing of it is heard after
    private void stop(int voice) {
        device.stop(voice);
        render(FADE);
    }

    private int heard() {
        return Math.round(device.playedSeconds(0) * RATE);
    }

    private static void assertSame(float[] expected, float[] heard, String message) {
        assertSameFrom(0, expected, heard, message);
    }

    private static void assertSameFrom(int frame, float[] expected, float[] heard, String message) {
        for (int i = frame * 2; i < expected.length; ++i) {
            if (Math.abs(expected[i] - heard[i]) > TOLERANCE)
                fail(message + ": " + heard[i] + " instead of " + expected[i] + " at " + i / 2);
        }
    }

    // What the source gives from there, played from a buffer
    private float[] fromBuffer(ToneSource source, int frame, int frames, boolean loop) {
        int buffer = device.createBuffer(source.heard(frame, frames, loop));
        assertTrue(device.play(1, buffer, 0, false, 1, 1));
        float[] samples = render(frames);
        stop(1);
        device.deleteBuffer(buffer);
        boolean silent = true;
        for (float sample : samples)
            silent &= Math.abs(sample) < 0.01f;
        assertFalse(silent, "the test hears nothing");
        return samples;
    }

    private void assertHeardAsABuffer(ToneSource source, int from, boolean loop, int frames) {
        int number = stream(source);
        float[] expected = fromBuffer(source, from, frames, loop);
        play(number, from, loop);
        float[] heard = renderFilled(frames);
        stop(0);
        assertSame(expected, heard, source.channels() + " channels, " + source.sampleRate() + " Hz, from " + from
                + (loop ? ", loop from " + source.loopStart() + " to " + source.loopEnd() : ""));
        streamer.fill();
        device.deleteBuffer(number);
        assertEquals(1, source.released.get());
    }

    @Test
    void aStreamIsHeardAsTheSameSoundInABuffer() {
        for (int channels = 1; channels <= 2; ++channels) {
            assertHeardAsABuffer(new ToneSource(channels, RATE, 3 * RATE), 0, false, 2 * RATE);
            assertHeardAsABuffer(new ToneSource(channels, RATE, 3 * RATE), 40001, false, RATE);
            // The loop is the whole sound
            assertHeardAsABuffer(new ToneSource(channels, RATE, 50000), 30000, true, 3 * RATE);
            // Its seams are inside the chunks, or where two of them meet
            assertHeardAsABuffer(new ToneSource(channels, RATE, 3 * RATE, 10000, 60000), 0, true, 4 * RATE);
            assertHeardAsABuffer(new ToneSource(channels, RATE, 3 * RATE, CHUNK, 3 * CHUNK), 0, true, 3 * RATE);
            // Many times in a chunk
            assertHeardAsABuffer(new ToneSource(channels, RATE, RATE, 5000, 5777), 0, true, RATE);
            // Another sample rate: OpenAL computes the samples between those of two chunks
            assertHeardAsABuffer(new ToneSource(channels, 22050, 60000), 0, false, RATE);
        }
        assertEquals(List.of(), problems);
    }

    // A decoder that gives little at a time, and one that never moves back
    @Test
    void theDecodingMovesOnlyForTheLoop() {
        ToneSource source = new ToneSource(1, RATE, 3 * RATE, 10000, 60000);
        source.mostFrames = 97;
        assertHeardAsABuffer(source, 0, true, 100000);
        // Heard from 0 to 60000, from 10000 to 50000, and what is queued after
        assertEquals(2, source.seeks.get(), "one by loop");
        assertEquals(1, source.opened.get());
    }

    @Test
    void thePositionIsTheOneHeard() {
        ToneSource source = new ToneSource(2, RATE, 3 * RATE, 10000, 60000);
        play(stream(source), 5000, true);
        assertTrue(device.isPlaying(0), "before anything is decoded");
        assertEquals(5000, heard());
        int played = 5000;
        for (int i = 0; i < 100; ++i) {
            streamer.fill();
            assertEquals(played < 60000 ? played : 10000 + (played - 10000) % 50000, heard(), 1, "after " + i);
            render(2777);
            played += 2777;
        }
        assertTrue(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    @Test
    void aSoundThatDoesNotLoopGoesToTheEndOfItsFile() {
        ToneSource source = new ToneSource(1, RATE, 70000, 10000, 60000);
        play(stream(source), 55000, false);
        renderFilled(14000);
        assertTrue(device.isPlaying(0));
        assertEquals(69000, heard(), 1);
        renderFilled(3000);
        assertFalse(device.isPlaying(0));
        assertEquals(70000, heard(), 1);
        streamer.fill();
        assertFalse(device.isPlaying(0), "not started again");
        assertEquals(0, streamer.underruns());

        // From its very end, as a buffer
        assertTrue(device.play(0, device.createStream(source), 70000f / RATE, false, 1, 1));
        streamer.fill();
        assertTrue(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    // The jump back to the start of the loop is in the queue already
    @Test
    void aLoopCutBeforeItsEndGoesOnAfterIt() {
        ToneSource source = new ToneSource(1, RATE, 3 * RATE, 10000, 60000);
        play(stream(source), 50000, true);
        renderFilled(3001);
        int position = heard();
        device.setLoop(0, false);
        assertEquals(position, heard(), 1, "at once");
        streamer.fill();
        assertSameFrom(FADE, fromBufferBeside(source, position, 40000), renderFilled(40000),
                "on after the end of the loop");
        assertEquals(position + 40000, heard(), 1);
    }

    // The jump was heard already: nothing to change in the queue
    @Test
    void aLoopCutAfterItsStartIsNotDecodedAgain() {
        ToneSource source = new ToneSource(1, RATE, 3 * RATE, 0, 60000);
        play(stream(source), 58000, true);
        streamer.fill();
        render(4000);
        assertEquals(2000, heard(), 1);
        int seeks = source.seeks.get();
        device.setLoop(0, false);
        streamer.fill();
        assertEquals(seeks, source.seeks.get());
        renderFilled(2 * CHUNK);
        assertEquals(2000 + 2 * CHUNK, heard(), 1);
        // Back to a loop far from its end: the same
        device.setLoop(0, true);
        renderFilled(CHUNK);
        assertEquals(seeks, source.seeks.get());
        assertEquals(List.of(), problems);
    }

    @Test
    void aSoundMadeALoopGoesBackAtTheEndOfTheLoop() {
        ToneSource source = new ToneSource(1, RATE, 3 * RATE, 10000, 60000);
        play(stream(source), 50000, false);
        renderFilled(3001);
        device.setLoop(0, true);
        renderFilled(10000);
        assertEquals(10000 + 3001, heard(), 1);

        // Past it already
        device.stop(0);
        play(stream(source), 70000, false);
        renderFilled(3001);
        device.setLoop(0, true);
        assertEquals(10000 + 13001, heard(), 1);
        renderFilled(100);
        assertEquals(10000 + 13101, heard(), 1);

        // At the end of the file, before anyone saw it
        device.stop(0);
        ToneSource whole = new ToneSource(1, RATE, 20000);
        play(stream(whole), 0, false);
        renderFilled(21000);
        assertFalse(device.isPlaying(0));
        device.setLoop(0, true);
        assertTrue(device.isPlaying(0));
        renderFilled(1000);
        assertEquals(1000, heard(), 1);
        assertEquals(0, streamer.underruns());
        assertEquals(List.of(), problems);
    }

    // On another device: the one of the test goes on after
    private float[] fromBufferBeside(ToneSource source, int frame, int frames) {
        OpenALSoundDevice other = OpenALSoundDevice.OpenLoopback(RATE, false);
        try {
            other.openVoices(1);
            int buffer = other.createBuffer(source.heard(frame, frames, false));
            assertTrue(other.play(0, buffer, 0, false, 1, 1));
            float[] samples = render(frames);
            other.stop(0);
            other.deleteBuffer(buffer);
            other.closeVoices();
            return samples;
        } finally {
            other.terminate();
            SoundAccess.openAL().enter(device);
        }
    }

    @Test
    void aQueueThatRunsDryGoesOnWhereItStopped() {
        ToneSource source = new ToneSource(1, RATE, 5 * RATE);
        play(stream(source), 0, false);
        streamer.fill();
        int queued = SoundStreamer.CHUNKS * CHUNK;
        render(queued + 5000);
        assertTrue(device.isPlaying(0), "it waits for its samples");
        assertEquals(queued, heard(), 1);
        assertEquals(List.of(), problems);

        streamer.fill();
        assertEquals(1, streamer.underruns());
        assertEquals(1, problems.size());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
        assertTrue(problems.get(0).message().contains("tone"));
        render(1000);
        assertEquals(queued + 1000, heard(), 1);

        render(queued);
        streamer.fill();
        assertEquals(2, streamer.underruns());
        assertEquals(1, problems.size(), "told once");
    }

    // The end of the queue is heard while the chunk that follows it is decoded
    private void assertNothingIsSkippedDuringADecoding(int frames) {
        ToneSource source = new ToneSource(1, RATE, frames);
        int queued = SoundStreamer.CHUNKS * CHUNK;
        float[] expected = fromBuffer(source, queued, CHUNK, false);
        play(stream(source), 0, false);
        streamer.fill();
        render(CHUNK + 1000);
        source.meanwhile = () -> render(queued);
        streamer.fill();
        assertNull(source.meanwhile);
        assertTrue(device.isPlaying(0));
        assertEquals(queued, heard(), 1);
        assertSameFrom(FADE, expected, render(CHUNK), "after the silence");
        assertEquals(1, streamer.underruns());
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
    }

    @Test
    void aQueueThatRunsDryDuringADecodingSkipsNothing() {
        assertNothingIsSkippedDuringADecoding(10 * CHUNK);
    }

    @Test
    void theLastChunkIsHeardWhenTheQueueRanDryDuringItsDecoding() {
        assertNothingIsSkippedDuringADecoding(5 * CHUNK);
        streamer.fill();
        assertFalse(device.isPlaying(0), "at its end");
    }

    // OpenAL stops the sources with the output
    private void loseTheOutput() {
        streamer.connected = () -> false;
        for (int name = 1; name < 100; ++name) {
            if (AL10.alIsSource(name))
                AL10.alSourceStop(name);
        }
    }

    @Test
    void aSoundCutInTheMiddleOfItsQueueKeepsThePositionHeard() {
        play(stream(new ToneSource(1, RATE, 60 * RATE)), 0, true);
        streamer.fill();
        render(CHUNK / 2);
        assertEquals(CHUNK / 2, heard(), 1);
        loseTheOutput();
        // Before the thread looks at it
        assertEquals(CHUNK / 2, heard(), 1);
        assertFalse(device.isPlaying(0));
        streamer.fill();
        assertEquals(CHUNK / 2, heard(), 1);
        assertEquals(0, streamer.underruns());
        assertEquals(List.of(), problems);
    }

    @Test
    void anOutputOpenedAgainBeforeTheThreadLooksIsNotAQueueThatRanDry() {
        play(stream(new ToneSource(1, RATE, 60 * RATE)), 0, true);
        streamer.fill();
        render(CHUNK / 2);
        assertEquals(CHUNK / 2, heard(), 1);
        loseTheOutput();
        device.update(0);
        streamer.connected = () -> true;
        streamer.fill();
        assertFalse(device.isPlaying(0), "cut");
        assertEquals(CHUNK / 2, heard(), 1);
        assertEquals(0, streamer.underruns());
        assertEquals(List.of(), problems);
    }

    @Test
    void anOutputLostDuringADecodingCutsTheSound() {
        ToneSource source = new ToneSource(1, RATE, 60 * RATE);
        play(stream(source), 0, true);
        streamer.fill();
        render(CHUNK + 1000);
        assertEquals(CHUNK + 1000, heard(), 1);
        source.meanwhile = this::loseTheOutput;
        streamer.fill();
        assertFalse(device.isPlaying(0));
        assertEquals(CHUNK + 1000, heard(), 1);
        assertEquals(0, streamer.underruns());
        assertEquals(List.of(), problems);
    }

    @Test
    void anErrorOfTheDecodingStopsOnlyItsSound() {
        ToneSource source = new ToneSource(1, RATE, 5 * RATE);
        source.meanwhile = () -> {
            throw new AssertionError("a decoder of the game is wrong");
        };
        play(stream(source), 0, true);
        assertTrue(device.play(1, stream(new ToneSource(1, RATE, 5 * RATE)), 0, true, 1, 1));
        streamer.fill();
        assertFalse(device.isPlaying(0));
        assertTrue(device.isPlaying(1));
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertTrue(problems.get(0).message().contains("tone"), problems.get(0).message());
    }

    @Test
    void anErrorOfOpenALTellsItsSound() {
        ToneSource source = new ToneSource(1, RATE, 5 * RATE);
        // Refused, on the thread that decodes
        source.meanwhile = () -> AL10.alSourcePlay(-1);
        play(stream(source), 0, true);
        streamer.fill();
        assertFalse(device.isPlaying(0));
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("tone"), problems.get(0).message());
    }

    @Test
    void theLossOfTheOutputIsNotAQueueThatRunsDry() {
        ToneSource source = new ToneSource(1, RATE, 60 * RATE);
        play(stream(source), 0, true);
        streamer.fill();
        streamer.connected = () -> false;
        render(5 * CHUNK);
        for (int i = 0; i < 10; ++i)
            streamer.fill();
        assertFalse(device.isPlaying(0), "cut");
        assertEquals(0, streamer.underruns());
        assertTrue(heard() <= 4 * CHUNK, "it did not run ahead: " + heard());

        streamer.connected = () -> true;
        play(device.createStream(new ToneSource(1, RATE, RATE)), 0, true);
        renderFilled(1000);
        assertTrue(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    @Test
    void aDecodingThatFailsStopsTheSoundForGood() {
        ToneSource source = new ToneSource(1, RATE, 5 * RATE);
        source.failsAt = 2 * CHUNK;
        int number = stream(source);
        play(number, 0, true);
        streamer.fill();
        assertFalse(device.isPlaying(0));
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertTrue(problems.get(0).message().contains("tone"), problems.get(0).message());
        assertFalse(device.play(0, number, 0, true, 1, 1));
        streamer.fill();
        assertEquals(1, problems.size(), "told once");
        assertEquals(0, source.open.get());
        device.deleteBuffer(number);
        assertEquals(1, source.released.get());

        // The voice is still good
        play(stream(new ToneSource(1, RATE, RATE)), 0, true);
        renderFilled(1000);
        assertTrue(device.isPlaying(0));
    }

    @Test
    void aFileShorterThanItTellsEndsInSilenceAtItsLength() {
        ToneSource source = new ToneSource(1, RATE, 60000);
        source.endsAt = 20000;
        play(stream(source), 0, false);
        renderFilled(25000);
        float[] silence = renderFilled(20000);
        float loudest = 0;
        for (float sample : silence)
            loudest = Math.max(loudest, Math.abs(sample));
        assertEquals(0, loudest, 1e-3);
        assertEquals(45000, heard(), 1);
        renderFilled(20000);
        assertFalse(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    @Test
    void eachVoiceReadsTheSourceOnItsOwn() {
        ToneSource source = new ToneSource(1, RATE, 5 * RATE);
        int number = stream(source);
        for (int voice = 0; voice < 3; ++voice)
            assertTrue(device.play(voice, number, voice, false, 1, 1));
        renderFilled(10000);
        assertEquals(3, streamer.openReadings());
        for (int voice = 0; voice < 3; ++voice)
            assertEquals(voice + 10000f / RATE, device.playedSeconds(voice), 1e-3);

        // Held by a voice, as a buffer
        device.deleteBuffer(number);
        assertEquals(1, problems.size());
        assertEquals(0, source.released.get());

        for (int voice = 0; voice < 3; ++voice)
            device.stop(voice);
        device.deleteBuffer(number);
        assertEquals(0, source.released.get(), "its readings are still open");
        streamer.fill();
        assertEquals(1, source.released.get());
        assertEquals(0, streamer.openReadings());
        assertEquals(1, problems.size());
    }

    @Test
    void aVoiceGoesFromAStreamToABufferAndBack() {
        ToneSource source = new ToneSource(1, RATE, 2 * RATE);
        int number = stream(source);
        int buffer = device.createBuffer(source.heard(0, RATE, false));
        float[] expected = fromBuffer(source, 0, 20000, false);
        for (int i = 0; i < 2; ++i) {
            play(number, 0, false);
            assertSameFrom(FADE, expected, renderFilled(20000), "stream");
            assertTrue(device.play(0, buffer, 0, false, 1, 1));
            assertSameFrom(FADE, expected, renderFilled(20000), "buffer");
            assertEquals(0, streamer.openReadings());
            assertEquals(20000, heard(), 1);
        }
        device.stop(0);
        device.deleteBuffer(buffer);
        assertEquals(List.of(), problems);
    }

    @Test
    void aSourceThatCannotBePlayedIsRefusedAndReleased() {
        List<ToneSource> wrong = Arrays.asList(new ToneSource(3, RATE, RATE), new ToneSource(1, 0, RATE),
                new ToneSource(1, RATE, 0), new ToneSource(1, RATE, 100, 50, 50), new ToneSource(1, RATE, 100, -1, 50),
                new ToneSource(1, RATE, 100, 0, 101));
        for (ToneSource source : wrong) {
            assertEquals(-1, device.createStream(source));
            assertEquals(-1, new SilentSoundDevice().createStream(source));
            assertEquals(2, source.released.get());
        }
        assertEquals(2 * wrong.size(), problems.size());
    }
}
