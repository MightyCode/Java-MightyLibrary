package io.github.mightycode.mightylib.sounds;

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

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// Several streams played as one: a tone and its opposite leave nothing while they are together to the sample. Step by
// step, as in SoundStreamerTest
class SoundsTogetherTest {
    private static final int RATE = 44100;
    private static final int CHUNK = Math.round(RATE * SoundStreamer.CHUNK_SECONDS);
    private static final int QUEUE = SoundStreamer.CHUNKS * CHUNK;
    // The roundings of a tone and its opposite; one sample apart, they give a thousand times more
    private static final float SILENT = 1e-6f;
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
        device.openVoices(4);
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

    // The loudest of the next samples
    private static float render(int frames) {
        float[] samples = new float[frames * 2];
        SOFTLoopback.alcRenderSamplesSOFT(
                ALC10.alcGetContextsDevice(EXTThreadLocalContext.alcGetThreadContext()), samples, frames);
        float loudest = 0;
        for (float sample : samples)
            loudest = Math.max(loudest, Math.abs(sample));
        return loudest;
    }

    private float renderFilled(int frames) {
        float loudest = 0;
        // Smaller than a chunk, and never in step with them
        int step = 3001;
        for (int done = 0; done < frames; done += step) {
            streamer.fill();
            loudest = Math.max(loudest, render(Math.min(step, frames - done)));
        }
        return loudest;
    }

    private void assertSilence(int frames, String message) {
        assertEquals(0, renderFilled(frames), SILENT, message);
    }

    private void assertHeard(int frames, String message) {
        assertTrue(renderFilled(frames) > 0.1f, message);
    }

    // On the voices 2, 0, 3...
    private boolean play(int frame, boolean loop, ToneSource... sources) {
        int[] order = {2, 0, 3};
        int[] voices = new int[sources.length];
        int[] streams = new int[sources.length];
        float[] volumes = new float[sources.length];
        for (int i = 0; i < sources.length; ++i) {
            voices[i] = order[i];
            streams[i] = device.createStream(sources[i]);
            assertTrue(streams[i] > 0);
            volumes[i] = 1;
        }
        return device.playTogether(voices, streams, (float) frame / RATE, loop, volumes);
    }

    private int heardAt(int voice) {
        return Math.round(device.playedSeconds(voice) * RATE);
    }

    private void stop() {
        for (int voice = 0; voice < 4; ++voice)
            device.stop(voice);
        render(FADE);
        streamer.fill();
    }

    private static ToneSource tone(int frames, int loopStart, int loopEnd) {
        return new ToneSource(1, RATE, frames, loopStart, loopEnd);
    }

    private static ToneSource tone(int frames) {
        return new ToneSource(1, RATE, frames);
    }

    @Test
    void theyStayTogetherFromTheirStartAndAfterTheirLoops() {
        for (int channels = 1; channels <= 2; ++channels) {
            assertTrue(play(0, true, new ToneSource(channels, RATE, 3 * RATE, 10000, 60000),
                    new ToneSource(channels, RATE, 3 * RATE, 0, 3 * RATE).opposite()));
            assertSilence(6 * RATE, "their start and their loops, " + channels + " channels");
            // Each one is heard: the test listens to something
            device.setVolume(0, 0);
            assertHeard(CHUNK, "the first one alone");
            device.setVolume(0, 1);
            renderFilled(FADE);
            assertSilence(RATE, "after a change of volume");
            stop();
            // Launched again elsewhere, as a seek does
            assertTrue(play(41234, true, tone(3 * RATE, 10000, 60000), tone(3 * RATE).opposite()));
            assertSilence(2 * RATE, "from a position");
            stop();
        }
        // Another sample rate than the output
        assertTrue(play(0, true, new ToneSource(1, 22050, 30000), new ToneSource(1, 22050, 30000).opposite()));
        assertSilence(4 * RATE, "resampled");
        assertEquals(List.of(), problems);
    }

    // Slowed down then sped up while they play, loops included: a voice that changed a mixing before the other would be
    // heard from then on
    @Test
    void aChangeOfPitchLeavesThemTogether() {
        assertTrue(play(0, true, tone(3 * RATE, 10000, 60000), tone(3 * RATE).opposite()));
        assertSilence(CHUNK, "at their pitch");
        for (float pitch : new float[]{0.5f, 0.83f, 0.05f, 1.7f, 1}) {
            device.setPitchTogether(new int[]{2, 0}, pitch);
            assertSilence(RATE, "at a pitch of " + pitch);
            int from = heardAt(0);
            renderFilled(3001);
            int moved = heardAt(0) - from;
            // Not over a loop
            if (moved > 0)
                assertEquals(3001 * pitch, moved, 2);
            assertEquals(heardAt(2), heardAt(0));
        }
        assertEquals(List.of(), problems);
    }

    @Test
    void theyHaveOnePosition() {
        assertTrue(play(5000, true, tone(3 * RATE, 10000, 60000), tone(3 * RATE), tone(3 * RATE)));
        renderFilled(20000);
        for (int voice : new int[]{2, 0, 3}) {
            assertTrue(device.isPlaying(voice));
            assertEquals(25000, heardAt(voice), 1);
        }
        renderFilled(40000);
        assertEquals(15000, heardAt(0), 1);
        assertEquals(3, streamer.openReadings());
        assertFalse(device.isPlaying(1));
    }

    @Test
    void aQueueThatRunsDryStartsThemAgainTogether() {
        assertTrue(play(0, false, tone(5 * RATE), tone(5 * RATE).opposite()));
        streamer.fill();
        assertEquals(0, render(QUEUE + 5000));
        assertEquals(QUEUE, heardAt(0), 1);
        assertSilence(RATE, "after the silence");
        assertEquals(QUEUE + RATE, heardAt(2), 1, "nothing is skipped");
        assertEquals(1, streamer.underruns(), "one silence for all");
        assertEquals(1, problems.size());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
    }

    // OpenAL stops the sources with the output
    @Test
    void anOutputLostCutsThemAtOnePosition() {
        ToneSource[] sources = {tone(20 * RATE), tone(20 * RATE).opposite()};
        assertTrue(play(0, false, sources));
        streamer.fill();
        assertEquals(0, render(CHUNK / 2), SILENT);
        // As the service does at each tick: the last position heard is kept
        assertEquals(CHUNK / 2, heardAt(2), 1);
        streamer.connected = () -> false;
        for (int name = 1; name < 100; ++name) {
            if (AL10.alIsSource(name))
                AL10.alSourceStop(name);
        }
        for (int i = 0; i < 3; ++i) {
            for (int voice : new int[]{2, 0}) {
                assertFalse(device.isPlaying(voice));
                assertEquals(CHUNK / 2, heardAt(voice), 1);
            }
            streamer.fill();
        }
        streamer.connected = () -> true;
        stop();
        assertTrue(play(CHUNK / 2, false, tone(20 * RATE), tone(20 * RATE).opposite()));
        assertSilence(RATE, "together again");
        assertEquals(CHUNK / 2 + RATE, heardAt(0), 1);
        assertEquals(0, streamer.underruns());
        assertEquals(List.of(), problems);
    }

    // OpenAL mixes while the chunk is in the queue of one source and not yet in the one of the other
    @Test
    void aMixBetweenTheirQueuesLeavesThemTogether() {
        assertTrue(play(0, false, tone(20 * RATE), tone(20 * RATE).opposite()));
        float[] loudest = {0};
        streamer.betweenSources = () -> loudest[0] = Math.max(loudest[0], render(500));
        assertSilence(3 * RATE, "far from the end of the queue");
        assertEquals(0, loudest[0]);
        assertEquals(0, streamer.underruns());

        // The end of the queue is in this mix: the first source goes on alone in the new chunk, the other one stops
        streamer.betweenSources = null;
        streamer.fill();
        int start = heardAt(0);
        assertEquals(0, render(QUEUE - 2 * CHUNK));
        int left = left(start);
        streamer.betweenSources = () -> {
            streamer.betweenSources = null;
            loudest[0] = render(left + 3000);
        };
        streamer.fill();
        assertTrue(loudest[0] > 0.1f, "the case happened: one was heard alone");
        assertEquals(1, streamer.underruns());
        renderFilled(FADE);
        assertSilence(3 * RATE, "together again");
        assertEquals(1, streamer.underruns());
        assertEquals(heardAt(2), heardAt(0));
    }

    // What is still queued once the test has rendered all but two chunks of it from there
    private int left(int start) {
        int queuedTo = (start / CHUNK + SoundStreamer.CHUNKS) * CHUNK;
        return queuedTo - heardAt(0);
    }

    @Test
    void theFirstOneGivesTheLengthAndTheLoop() {
        // Shorter: silent after its end, back with the loop
        assertTrue(play(0, true, tone(60000), tone(40000).opposite()));
        assertSilence(39000, "both");
        renderFilled(1001);
        assertHeard(19000, "the longer one alone");
        renderFilled(1000);
        assertSilence(38000, "both in the next loop");
        stop();

        // The loop starts after its end
        assertTrue(play(0, true, tone(60000, 50000, 60000), tone(40000).opposite()));
        assertSilence(39000, "both");
        assertHeard(60000, "the first one alone");
        stop();

        // Longer: cut
        assertTrue(play(0, false, tone(40000), tone(60000).opposite()));
        assertSilence(39000, "both");
        assertTrue(device.isPlaying(0));
        assertSilence(20000, "nothing after the end of the first one");
        assertFalse(device.isPlaying(0));
        assertFalse(device.isPlaying(2));
        assertEquals(List.of(), problems);
    }

    @Test
    void theOneThatFailsIsSilentTheOthersGoOn() {
        ToneSource wrong = tone(5 * RATE).opposite();
        wrong.failsAt = 2 * CHUNK;
        assertTrue(play(0, true, tone(5 * RATE), wrong));
        assertSilence(2 * CHUNK - 100, "both");
        assertHeard(CHUNK, "the good one alone");
        assertTrue(device.isPlaying(0));
        assertEquals(3 * CHUNK - 100, heardAt(0), 1);
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertEquals(0, streamer.underruns());
        stop();

        // The first one: its length still counts
        problems.clear();
        ToneSource first = tone(RATE);
        first.failsAt = 0;
        assertTrue(play(0, true, first, tone(3 * RATE), tone(3 * RATE).opposite()));
        assertSilence(2 * RATE, "the two others");
        assertEquals(0, heardAt(2), 10);
        assertEquals(1, problems.size(), problems.toString());
        stop();

        // All of them
        ToneSource last = tone(RATE);
        last.failsAt = CHUNK;
        ToneSource other = tone(RATE);
        other.failsAt = 0;
        assertTrue(play(0, true, last, other));
        streamer.fill();
        assertFalse(device.isPlaying(0));
        assertFalse(device.isPlaying(2));
    }

    @Test
    void aSoundWithoutEndGoesOn() {
        ToneSource source = tone(1000).endless();
        // Asked to loop, there is nothing to go back to
        assertTrue(play(0, true, source, tone(1000).endless().opposite()));
        assertSilence(10 * RATE, "together");
        assertEquals(10 * RATE, heardAt(0), 1);
        assertEquals(0, source.seeks.get());
        stop();
        assertTrue(play(20 * RATE, false, tone(1000).endless(), tone(1000).endless().opposite()));
        assertSilence(RATE, "from a position");
        assertEquals(21 * RATE, heardAt(0), 2);
        assertEquals(List.of(), problems);

        assertEquals(-1, device.createStream(tone(1000, 10, 1000).endless()));
        assertEquals(1, problems.size(), "a loop in a sound without end");
    }

    @Test
    void stoppingOneStopsAllAndTheirVoicesAreGoodForOthers() {
        ToneSource first = tone(5 * RATE);
        ToneSource second = tone(5 * RATE);
        assertTrue(play(0, true, first, second));
        renderFilled(CHUNK);
        device.stop(0);
        assertFalse(device.isPlaying(0));
        assertFalse(device.isPlaying(2));
        render(FADE);
        assertEquals(0, render(CHUNK));

        // The voice of the first one, that led them, and the other one, each with its own sound
        ToneSource alone = tone(5 * RATE);
        assertTrue(device.play(0, device.createStream(alone), 1, true, 1, 1));
        assertTrue(device.play(2, device.createStream(tone(5 * RATE)), 2, true, 1, 1));
        renderFilled(1000);
        assertEquals(RATE + 1000, heardAt(0), 1);
        assertEquals(2 * RATE + 1000, heardAt(2), 1);
        assertEquals(0, first.open.get());
        assertEquals(0, second.open.get());
        device.stop(2);
        assertTrue(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    @Test
    void soundsOfDifferentSampleRatesAreRefused() {
        assertFalse(play(0, true, tone(RATE), new ToneSource(1, 22050, RATE)));
        assertFalse(device.isPlaying(2));
        assertEquals(1, problems.size());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
    }

    // The same rules without output
    @Test
    void theDeviceWithoutOutputPlaysThemAsOne() {
        SilentSoundDevice silent = new SilentSoundDevice();
        silent.openVoices(3);
        int first = silent.createStream(tone(2 * RATE, RATE / 2, RATE));
        int second = silent.createStream(tone(RATE / 4));
        int endless = silent.createStream(tone(1000).endless());
        assertTrue(silent.playTogether(new int[]{1, 0}, new int[]{first, second}, 0.25f, true, new float[]{1, 1}));
        silent.update(0.5f);
        assertTrue(silent.isPlaying(0));
        assertEquals(0.75f, silent.playedSeconds(0), 1e-5f);
        silent.update(0.5f);
        assertEquals(0.75f, silent.playedSeconds(0), 1e-5f, "in the loop of the first one");
        assertEquals(silent.playedSeconds(1), silent.playedSeconds(0));
        silent.stop(1);
        assertFalse(silent.isPlaying(0));
        silent.stop(0);

        assertTrue(silent.play(0, endless, 0, true, 1, 1));
        for (int i = 0; i < 10; ++i)
            silent.update(1000);
        assertTrue(silent.isPlaying(0));
        assertEquals(10000, silent.playedSeconds(0));
        assertFalse(silent.playTogether(new int[]{1, 2},
                new int[]{first, silent.createStream(new ToneSource(1, 8000, 100))}, 0, true, new float[]{1, 1}));
        silent.closeVoices();
        silent.terminate();
    }
}
