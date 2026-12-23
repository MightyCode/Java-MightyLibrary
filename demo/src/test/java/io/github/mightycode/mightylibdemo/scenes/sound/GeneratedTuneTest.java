package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.ShortBuffer;

import static org.junit.jupiter.api.Assertions.*;

/* The music made by the code of Sound2D: the same samples wherever a reading starts, heard, without saturation. */
class GeneratedTuneTest {
    // Four seconds
    private static final int FRAMES = 4 * 22050;

    private static ShortBuffer read(ISoundStreamSource source, long from, int frames) {
        ShortBuffer samples = BufferUtils.createShortBuffer(frames);
        try (ISoundStream stream = source.open()) {
            stream.seek(from);
            assertEquals(frames, stream.read(samples));
        }
        return samples.flip();
    }

    @Test
    void aLayerIsTheSameWhereverItStarts() {
        for (Music.Layer layer : GeneratedTune.music().layers()) {
            ISoundStreamSource source = layer.source().get();
            assertEquals(ISoundStreamSource.ENDLESS, source.frames());
            ShortBuffer whole = read(source, 0, FRAMES);
            assertEquals(whole.slice().position(30001).limit(31001).slice(), read(source, 30001, 1000), layer.name());

            int loudest = 0;
            while (whole.hasRemaining())
                loudest = Math.max(loudest, Math.abs(whole.get()));
            assertTrue(loudest > 5000 && loudest < 25000, layer.name() + ": " + loudest);
        }
    }
}
