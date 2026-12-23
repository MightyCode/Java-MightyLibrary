package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// The streams with their thread, on the null output of OpenAL Soft, whose time is the real one: what the main thread
// asks while something is decoded
class SoundStreamerThreadTest {
    private static final int RATE = 22050;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0
                && (Logger.CATEGORY_SOUND.equals(entry.category()) || Logger.CATEGORY_ENGINE.equals(entry.category())))
            problems.add(entry);
    };
    private OpenALSoundDevice device;

    @BeforeEach
    void open() {
        Logger.AddListener(listener);
        device = OpenALSoundDevice.Open();
        device.openVoices(2);
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
        device.closeVoices();
        device.terminate();
    }

    private static ToneSource minute() {
        return new ToneSource(1, RATE, 60 * RATE);
    }

    private int play(int voice, ToneSource source, float seconds) {
        int number = device.createStream(source);
        assertTrue(device.play(voice, number, seconds, true, 1, 1));
        return number;
    }

    private static void waitFor(BooleanSupplier condition, String message) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end)
                fail(message);
            Thread.sleep(2);
        }
    }

    private void waitForPosition(int voice, float seconds) throws InterruptedException {
        waitFor(() -> device.playedSeconds(voice) >= seconds, "not at " + seconds);
    }

    // Its first decoding waits for the test
    private static ToneSource held() {
        ToneSource source = minute();
        source.held = new CountDownLatch(1);
        return source;
    }

    private static void waitsForItsDecoding(ToneSource source) throws InterruptedException {
        assertTrue(source.waits.await(10, TimeUnit.SECONDS));
    }

    @Test
    void theThreadStartsWithTheFirstStreamAndPlaysIt() throws InterruptedException {
        ToneSource source = minute();
        play(0, source, 30);
        assertTrue(device.isPlaying(0));
        assertEquals(30, device.playedSeconds(0), 0.5);
        // More than its queue holds
        waitForPosition(0, 31);
        device.stop(0);
        assertFalse(device.isPlaying(0));
        waitFor(() -> source.open.get() == 0, "its reading is still open");
        assertEquals(List.of(), problems);
    }

    @Test
    void aSoundStoppedDuringItsDecodingIsNotHeard() throws InterruptedException {
        ToneSource source = held();
        int number = play(0, source, 0);
        waitsForItsDecoding(source);
        device.stop(0);
        ToneSource next = minute();
        play(0, next, 10);
        assertEquals(10, device.playedSeconds(0), 0.001);

        // Released once its decoding is over, without waiting for it
        device.deleteBuffer(number);
        assertEquals(0, source.released.get());
        source.held.countDown();
        waitFor(() -> source.released.get() == 1, "not released");
        waitForPosition(0, 10.5f);
        assertTrue(device.playedSeconds(0) < 20);
        assertEquals(1, next.open.get());
        assertEquals(List.of(), problems);
    }

    @Test
    void aSlowDecodingLeavesASilenceThenGoesOn() throws InterruptedException {
        ToneSource source = minute();
        play(0, source, 0);
        waitForPosition(0, 0.1f);
        source.held = new CountDownLatch(1);
        // Longer than its queue
        waitsForItsDecoding(source);
        Thread.sleep(1100);
        assertTrue(device.isPlaying(0));
        float stopped = device.playedSeconds(0);
        Thread.sleep(100);
        assertEquals(stopped, device.playedSeconds(0), "nothing is skipped");
        CountDownLatch held = source.held;
        source.held = null;
        held.countDown();
        waitForPosition(0, stopped + 0.1f);
        assertEquals(1, device.streamer.underruns());
        assertEquals(1, problems.size());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
    }

    @Test
    void theOutputOpenedAgainKeepsTheStreams() throws InterruptedException {
        assumeTrue(device.outputEvents != null, "no ALC_SOFT_system_events");
        play(0, minute(), 10);
        waitForPosition(0, 10.1f);
        device.outputEvents.changed(true);
        device.update(0.1f);
        assumeTrue(problems.stream().noneMatch(entry -> entry.message().contains("can't be opened")), "refused");
        assertTrue(device.isPlaying(0));
        waitForPosition(0, 11.2f);
        assertTrue(device.isPlaying(0));
        assertEquals(0, device.streamer.underruns());
        assertEquals(List.of(), problems);
    }

    @Test
    void soundsPlayedTogetherAreStoppedDuringADecoding() throws InterruptedException {
        ToneSource first = minute();
        ToneSource second = held();
        int[] streams = {device.createStream(first), device.createStream(second)};
        assertTrue(device.playTogether(new int[]{0, 1}, streams, 5, true, new float[]{1, 1}));
        waitsForItsDecoding(second);
        device.stop(0);
        device.stop(1);
        // Not waited for
        assertEquals(1, second.open.get());
        play(1, minute(), 10);
        device.deleteBuffer(streams[0]);
        device.deleteBuffer(streams[1]);
        second.held.countDown();
        waitFor(() -> first.released.get() == 1 && second.released.get() == 1, "not released");
        waitForPosition(1, 10.5f);
        assertFalse(device.isPlaying(0));
        assertEquals(List.of(), problems);
    }

    @Test
    void soundsPlayedTogetherPlayOnTheThread() throws InterruptedException {
        int[] streams = {device.createStream(minute()), device.createStream(minute())};
        assertTrue(device.playTogether(new int[]{1, 0}, streams, 5, true, new float[]{1, 1}));
        // More than their queue holds
        waitForPosition(0, 6.2f);
        assertEquals(device.playedSeconds(1), device.playedSeconds(0), 0.1f);
        assertEquals(2, device.openStreams());
        assertEquals(List.of(), problems);
    }

    // The end of the engine while a sound plays: its voices, its sounds, its device
    @Test
    void theDeviceIsClosedWhileItPlays() throws InterruptedException {
        ToneSource first = minute();
        ToneSource second = held();
        int number = play(0, first, 0);
        int other = play(1, second, 0);
        waitsForItsDecoding(second);
        device.closeVoices();
        device.deleteBuffer(number);
        device.deleteBuffer(other);
        second.held.countDown();
        device.terminate();
        assertEquals(1, first.released.get());
        assertEquals(1, second.released.get());
        assertEquals(0, device.streamer.openReadings());
        assertEquals(List.of(), problems);
    }

    @Test
    void aDecodingThatDoesNotEndDoesNotHoldTheEngine() throws InterruptedException {
        ToneSource source = held();
        play(0, source, 0);
        waitsForItsDecoding(source);
        device.closeVoices();
        device.terminate();
        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertEquals(0, source.released.get(), "it is still read");
        source.held.countDown();
        waitFor(() -> source.released.get() == 1, "not released at its end");
    }

    @Test
    void twoDevicesPlayAtOnce() throws InterruptedException {
        ToneSource source = minute();
        play(0, source, 0);
        OpenALSoundDevice other = OpenALSoundDevice.Open();
        ToneSource second = minute();
        try {
            other.openVoices(1);
            assertTrue(other.play(0, other.createStream(second), 20, true, 1, 1));
            waitFor(() -> other.playedSeconds(0) >= 21, "the second does not play");
            other.closeVoices();
        } finally {
            other.terminate();
            SoundAccess.openAL().enter(device);
        }
        assertEquals(1, second.released.get());
        float played = device.playedSeconds(0);
        assertTrue(played > 0.9f && played < 10, played + " s");
        waitForPosition(0, played + 1);
        assertEquals(List.of(), problems);
    }
}
