package io.github.mightycode.mightylib.sounds;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

// The voices of the sounds played once, without OpenAL: a free voice, the oldest cut when all are busy, a voice given
// back at the end of its sound, a deleted buffer stopped, a new gain of the node
class OneShotPoolTest {
    // Voices whose sounds end when the test says so
    private static final class FakeVoices implements OneShotPool.IVoices {
        final int[] buffers = new int[3];
        final float[] gains = new float[3];
        final boolean[] playing = new boolean[3];
        int stops;

        @Override
        public void play(int voice, int buffer, float gain) {
            buffers[voice] = buffer;
            gains[voice] = gain;
            playing[voice] = true;
        }

        @Override
        public void setGain(int voice, float gain) {
            gains[voice] = gain;
        }

        @Override
        public boolean isPlaying(int voice) {
            return playing[voice];
        }

        @Override
        public void stop(int voice) {
            playing[voice] = false;
            ++stops;
        }
    }

    private final FakeVoices voices = new FakeVoices();
    private final OneShotPool pool = new OneShotPool(voices, 3);

    @Test
    void aFullPoolCutsTheOldestSound() {
        assertEquals(0, pool.play(10, "sfx", 1, 0.5f));
        assertEquals(1, pool.play(11, "sfx", 0.5f, 0.5f));
        assertEquals(2, pool.play(12, null, 1, 1));
        assertEquals(0.25f, voices.gains[1], "the volume times the gain of the node");
        assertEquals(3, pool.playing());

        assertEquals(0, pool.play(13, null, 1, 1), "the oldest");
        assertEquals(1, pool.cuts());
        assertEquals(1, voices.stops);
        assertEquals(1, pool.play(14, null, 1, 1), "then the next oldest");
        assertArrayEquals(new int[]{13, 14, 12}, voices.buffers, Arrays.toString(voices.buffers));
    }

    @Test
    void aVoiceIsGivenBackAtTheEndOfItsSound() {
        pool.play(10, "sfx", 1, 1);
        pool.play(11, "sfx", 1, 1);
        voices.playing[0] = false;
        pool.update();
        assertEquals(1, pool.playing());
        assertNull(pool.nodeOf(0));
        assertEquals(0, pool.play(12, null, 1, 1), "the voice given back");
        assertEquals(0, pool.cuts());
    }

    @Test
    void aDeletedBufferStopsItsVoicesAndANewGainReachesThePlayingOnes() {
        pool.play(10, "sfx", 0.5f, 1);
        pool.play(11, "music", 1, 1);
        pool.play(10, "sfx", 1, 1);
        pool.detach(10);
        assertEquals(1, pool.playing());
        assertFalse(voices.playing[0]);
        assertFalse(voices.playing[2]);

        pool.play(12, "sfx", 0.5f, 1);
        for (int voice = 0; voice < pool.size(); ++voice) {
            if ("sfx".equals(pool.nodeOf(voice)))
                pool.setGain(voice, 0.5f);
        }
        assertEquals(0.25f, voices.gains[0]);
        assertEquals(1, voices.gains[1], "another node");
        pool.stopAll();
        assertEquals(0, pool.playing());
        assertThrows(IllegalArgumentException.class, () -> new OneShotPool(voices, 0));
    }
}
