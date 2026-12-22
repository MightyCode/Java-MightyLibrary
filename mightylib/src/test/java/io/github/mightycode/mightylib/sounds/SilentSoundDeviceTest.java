package io.github.mightycode.mightylib.sounds;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import static org.junit.jupiter.api.Assertions.*;

// The time of the voices of the device without output
class SilentSoundDeviceTest {
    private final SilentSoundDevice device = new SilentSoundDevice();
    // One second
    private int buffer;

    @BeforeEach
    void open() {
        assertEquals(2, device.openVoices(2));
        buffer = device.createBuffer(new SoundLoadInfo(1, 8000, BufferUtils.createShortBuffer(8000), false));
        assertTrue(buffer > 0);
    }

    @Test
    void aSoundEndsAtItsDuration() {
        assertTrue(device.play(0, buffer, 0, false, 1, 1));
        device.update(0.75f);
        assertTrue(device.isPlaying(0));
        assertEquals(0.75f, device.playedSeconds(0));
        assertFalse(device.isPlaying(1));
        device.update(0.25f);
        assertFalse(device.isPlaying(0));
    }

    @Test
    void thePitchIsTheSpeedOfTheTime() {
        device.play(0, buffer, 0, false, 1, 2);
        device.update(0.25f);
        assertEquals(0.5f, device.playedSeconds(0));
        device.setPitch(0, 0.5f);
        device.update(0.5f);
        assertEquals(0.75f, device.playedSeconds(0));
    }

    @Test
    void aLoopStartsAgainUntilItIsNoLoopAnyMore() {
        device.play(0, buffer, 0, true, 1, 1);
        device.update(2.25f);
        assertTrue(device.isPlaying(0));
        assertEquals(0.25f, device.playedSeconds(0));
        device.setLoop(0, false);
        device.update(0.75f);
        assertFalse(device.isPlaying(0));
    }

    @Test
    void aSoundStartsInTheMiddle() {
        device.play(0, buffer, 0.75f, false, 1, 1);
        assertEquals(0.75f, device.playedSeconds(0));
        device.update(0.25f);
        assertFalse(device.isPlaying(0));
    }

    @Test
    void anEmptyLoopEnds() {
        int empty = device.createBuffer(new SoundLoadInfo(1, 8000, BufferUtils.createShortBuffer(0), false));
        device.play(0, empty, 0, true, 1, 1);
        device.update(0.1f);
        assertFalse(device.isPlaying(0));
    }

    @Test
    void aDeletedBufferIsNotPlayed() {
        device.play(0, buffer, 0, false, 1, 1);
        device.stop(0);
        assertFalse(device.isPlaying(0));
        device.deleteBuffer(buffer);
        assertFalse(device.play(0, buffer, 0, false, 1, 1));
    }

    // Its lengths are enough: nothing is decoded
    @Test
    void aStreamLastsAndLoopsAsItsSourceTells() {
        // 3 s, a loop from 1 to 2.5
        ToneSource source = new ToneSource(2, 1000, 3000, 1000, 2500);
        int stream = device.createStream(source);
        assertTrue(stream > 0 && stream != buffer);
        assertTrue(device.play(0, stream, 0, true, 1, 1));
        device.update(2.25f);
        assertEquals(2.25f, device.playedSeconds(0));
        device.update(0.5f);
        assertEquals(1.25f, device.playedSeconds(0));
        device.update(4);
        assertEquals(2.25f, device.playedSeconds(0));

        // To the end of the file once it no longer loops
        device.setLoop(0, false);
        device.update(0.5f);
        assertTrue(device.isPlaying(0));
        assertEquals(2.75f, device.playedSeconds(0));
        device.update(0.25f);
        assertFalse(device.isPlaying(0));

        device.stop(0);
        assertEquals(0, source.opened.get());
        device.deleteBuffer(stream);
        assertEquals(1, source.released.get());
        assertFalse(device.play(0, stream, 0, true, 1, 1));
    }

    @Test
    void theStreamsLeftAreReleasedWithTheDevice() {
        ToneSource source = new ToneSource(1, 1000, 3000);
        device.createStream(source);
        device.closeVoices();
        device.terminate();
        assertEquals(1, source.released.get());
    }
}
