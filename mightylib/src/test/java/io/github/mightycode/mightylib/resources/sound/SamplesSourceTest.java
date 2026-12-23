package io.github.mightycode.mightylib.resources.sound;

import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ShortBuffer;

import static org.junit.jupiter.api.Assertions.*;

/** The samples of a file decoded whole, given chunk after chunk as those of a stream. */
class SamplesSourceTest {
    // Stereo: the frame on the left, its opposite on the right
    private static SoundLoadInfo samples(int frames) {
        ShortBuffer samples = BufferUtils.createShortBuffer(frames * 2);
        for (int i = 0; i < frames; ++i)
            samples.put((short) i).put((short) -i);
        return new SoundLoadInfo(2, 1000, samples.flip(), false);
    }

    @Test
    void itTellsWhatItKeeps() {
        SamplesSource source = new SamplesSource(samples(700), "bell.wav");
        assertEquals(700, source.frames());
        assertEquals(2, source.channels());
        assertEquals(1000, source.sampleRate());
        assertEquals(2800, source.bytes());
        assertFalse(source.hasLoopPoints());
        assertEquals("bell.wav", source.toString());
    }

    @Test
    void itsReadingsAreIndependent() {
        SamplesSource source = new SamplesSource(samples(700), "bell.wav");
        ShortBuffer samples = BufferUtils.createShortBuffer(1000);
        try (ISoundStream first = source.open(); ISoundStream second = source.open()) {
            second.seek(690);
            assertEquals(500, first.read(samples));
            assertEquals(1000, samples.position());
            assertEquals(0, samples.get(0));
            assertEquals(-499, samples.get(999));
            samples.clear();
            assertEquals(10, second.read(samples));
            assertEquals(690, samples.get(0));
            samples.clear();
            assertEquals(200, first.read(samples));
            assertEquals(500, samples.get(0));
            assertEquals(0, first.read(samples));
            second.seek(700);
            assertEquals(0, second.read(samples));
            second.seek(0);
            samples.clear().limit(4);
            assertEquals(2, second.read(samples));
            assertEquals(1, samples.get(2));
        }
        source.release();
    }
}
