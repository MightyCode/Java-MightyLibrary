package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;

/** The example of the music: two layers of the same length (assets/harbor/sounds/harbor.music), the storm on demand. */
public final class HarborMusic {
    private HarborMusic() {}

    // @start region=config
    /** The settings of the game: the layers of a music are sounds, so it needs both loaders. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new HarborPlugin()).setGainTreePath("sounds/harbor.gaintree");
    }

    private static final class HarborPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "harbor";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new SoundLoader()).add(new MusicLoader());
        }
    }
    // @end

    // @start region=play
    /** Called by every scene of the harbor: the music that already plays goes on. */
    public static void enter(Engine engine) {
        engine.music().play("harbor");
    }

    /** The storm comes over the same music, in two seconds. */
    public static void storm(Engine engine, boolean storm) {
        engine.music().mix(storm ? "tempest" : "day", 2);
    }
    // @end

    // @start region=beat
    /** How large a lantern is drawn: it swells on each beat, then comes back. */
    public static float lantern(Engine engine) {
        double beat = engine.music().beat();
        // Before the music starts
        if (Double.isNaN(beat))
            return 1;
        double sinceBeat = beat - Math.floor(beat);
        return 1 + 0.2f * (float) Math.exp(-5 * sinceBeat);
    }
    // @end
}
