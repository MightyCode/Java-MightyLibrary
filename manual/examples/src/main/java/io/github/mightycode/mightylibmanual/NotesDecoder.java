package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.resources.sound.decoder.SoundDecoder;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import org.lwjgl.BufferUtils;

import java.io.IOException;
import java.nio.ShortBuffer;

/**
 * The example of a file format of a game: a melody in a text file, a note per line, its frequency in hertz and its
 * duration in seconds (assets/bells/sounds/noon.notes).
 */
public final class NotesDecoder implements SoundDecoder {
    private static final int RATE = 22050;

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new BellsPlugin());
    }

    // @start region=plugin
    private static final class BellsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "bells";
        }

        @Override
        public void register(EngineRegistry registry) {
            SoundLoader sounds = new SoundLoader();
            sounds.addDecoder(new NotesDecoder());
            registry.resources().classpath().add(sounds);
        }
    }
    // @end

    // @start region=decoder
    @Override
    public String[] extensions() {
        return new String[]{".notes"};
    }

    /** On a worker: it reads the file and computes the samples, it plays nothing. */
    @Override
    public SoundLoadInfo decode(ResourceSources sources, String path, Runnable checkCancelled) {
        String[] lines;
        try {
            lines = sources.readString(path).split("\\R");
        } catch (IOException e) {
            throw new ResourceException("can't read the notes " + path, e);
        }

        double[][] notes = new double[lines.length][];
        int count = 0;
        for (int i = 0; i < lines.length; ++i) {
            if (!lines[i].isBlank() && !lines[i].startsWith("#")) {
                notes[i] = note(path, i, lines[i]);
                count += (int) (notes[i][1] * RATE);
            }
        }

        // The garbage collector frees this buffer (nativeBuffer false)
        ShortBuffer samples = BufferUtils.createShortBuffer(count);
        for (double[] note : notes) {
            // Throws when the sound is no longer wanted
            checkCancelled.run();
            int length = note == null ? 0 : (int) (note[1] * RATE);
            for (int i = 0; i < length; ++i) {
                double fade = 1 - (double) i / length;
                samples.put((short) (12000 * fade * Math.sin(2 * Math.PI * note[0] * i / RATE)));
            }
        }
        return new SoundLoadInfo(1, RATE, samples.flip(), false);
    }

    private static double[] note(String path, int line, String text) {
        try {
            String[] words = text.trim().split("\\s+");
            return new double[]{Double.parseDouble(words[0]), Double.parseDouble(words[1])};
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            throw new ResourceException(path + ", line " + (line + 1) + ": a frequency and a duration, not " + text, e);
        }
    }
    // @end
}
