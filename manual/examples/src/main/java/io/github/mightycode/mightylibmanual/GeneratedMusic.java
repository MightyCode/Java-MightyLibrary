package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.sounds.ISoundStream;
import io.github.mightycode.mightylib.sounds.ISoundStreamSource;

import java.nio.ShortBuffer;

/**
 * The example of the music made by the code: no file, two layers computed while they play, that never end. Their
 * description is the one a .music file gives.
 */
public final class GeneratedMusic {
    /** The name the music is played by. */
    public static final String NAME = "cavern";

    private GeneratedMusic() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new CavernPlugin());
    }

    // @start region=plugin
    // The musics need the loader of the sounds: their layers are sounds
    private static final class CavernPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cavern";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new SoundLoader()).add(new MusicLoader());
        }
    }
    // @end

    // @start region=music
    /** A low hum, with a pulse on each beat when an enemy is near. */
    public static Music describe() {
        return Music.builder()
                .layer("hum", () -> new Tone(110, 0))
                .layer("pulse", () -> new Tone(220, 2))
                .mix("calm", "hum", 1)
                .mix("danger", "hum", 0.6f).mix("danger", "pulse", 1)
                .startMix("calm").bpm(120).build();
    }

    /** Adds the music to the resources, then asks for it: it starts as soon as it is loaded. */
    public static void start(Engine engine) {
        engine.resources().addResourceAndSetUp(MusicData.class, new MusicData(NAME, describe()));
        engine.music().play(NAME);
    }

    /** The mix follows the game, in a fade of half a second. */
    public static void enemyNear(Engine engine, boolean near) {
        engine.music().mix(near ? "danger" : "calm", 0.5f);
    }
    // @end

    // @start region=source
    /** A tone without end, that fades and comes back a number of times per second (0: always as loud). */
    private static final class Tone implements ISoundStreamSource {
        private static final int RATE = 22050;

        private final double frequency;
        private final int pulses;

        Tone(double frequency, int pulses) {
            this.frequency = frequency;
            this.pulses = pulses;
        }

        // Computed from its place alone: the engine may start the layer anywhere
        private short sample(long frame) {
            double seconds = (double) frame / RATE;
            double sincePulse = seconds * pulses % 1;
            double level = 0.25 * (1 - sincePulse) * (1 - sincePulse);
            return (short) (Short.MAX_VALUE * level * Math.sin(2 * Math.PI * frequency * seconds));
        }

        @Override
        public int channels() { return 1; }

        @Override
        public int sampleRate() { return RATE; }

        @Override
        public long frames() { return ENDLESS; }

        @Override
        public long bytes() { return 0; }

        @Override
        public ISoundStream open() {
            return new ISoundStream() {
                private long frame;

                @Override
                public int read(ShortBuffer samples) {
                    int count = samples.remaining();
                    while (samples.hasRemaining())
                        samples.put(sample(frame++));
                    return count;
                }

                @Override
                public void seek(long to) {
                    frame = to;
                }

                @Override
                public void close() {}
            };
        }

        @Override
        public void release() {}
    }
    // @end
}
