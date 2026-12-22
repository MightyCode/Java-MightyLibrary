package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import static org.junit.jupiter.api.Assertions.*;

// The duration of a sound: from its samples, its channels and its rate, exchanged with the content at a reload
class SoundDurationTest {
    private static SoundLoadInfo samples(int channels, int rate, int count) {
        return new SoundLoadInfo(channels, rate, BufferUtils.createShortBuffer(count), false);
    }

    private static SoundData sound(SoundLoadInfo info) {
        SoundData sound = new SoundData("tone", "sounds/tone.wav");
        assertEquals(0, sound.duration(), "not read");
        sound.setSoundLoadInfo(info);
        return sound;
    }

    @Test
    void theChannelsShareTheSamples() {
        assertEquals(0.5f, sound(samples(1, 8000, 4000)).duration());
        assertEquals(0.25f, sound(samples(2, 8000, 4000)).duration());
        assertEquals(0, sound(samples(1, 8000, 0)).duration());
    }

    // The samples go once they are sent to the device, the duration stays
    @Test
    void theDurationOutlivesTheSamples() {
        SoundLoadInfo info = samples(1, 8000, 4000);
        SoundData sound = sound(info);
        info.release();
        assertEquals(0, info.duration());
        assertEquals(0.5f, sound.duration());
        sound.setSoundLoadInfo(null);
        assertEquals(0.5f, sound.duration());
    }

    @Test
    void aReloadExchangesTheDurations() {
        SoundData sound = sound(samples(1, 8000, 4000));
        SoundData copy = sound(samples(1, 8000, 16000));
        sound.swapContent(copy);
        assertEquals(2, sound.duration());
        assertEquals(0.5f, copy.duration());
    }
}
