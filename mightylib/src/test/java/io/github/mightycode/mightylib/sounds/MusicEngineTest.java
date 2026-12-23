package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.services.EngineServices;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** The music of an engine: the one of the library, or the one of the game in its place. */
@ExtendWith(BareEngineExtension.class)
class MusicEngineTest {
    @TempDir
    Path folder;

    // A music that plays nothing
    private static final class Silence implements IMusicService {
        @Override
        public void play(String name) {}

        @Override
        public void play(String name, float fade) {}

        @Override
        public void play(String name, String mix) {}

        @Override
        public void play(String name, String mix, float fade) {}

        @Override
        public void mix(String mix) {}

        @Override
        public void mix(String mix, float fade) {}

        @Override
        public void setLayerVolume(String layer, float volume, float fade) {}

        @Override
        public float layerVolume(String layer) { return 0; }

        @Override
        public void pause() {}

        @Override
        public void resume() {}

        @Override
        public boolean isPaused() { return false; }

        @Override
        public void stop() {}

        @Override
        public void stop(float fade) {}

        @Override
        public String current() { return "silence"; }

        @Override
        public String currentMix() { return null; }

        @Override
        public double position() { return 0; }

        @Override
        public double beat() { return Double.NaN; }
    }

    private Engine start(IPlugin plugin) throws Exception {
        EngineConfig config = new EngineConfig();
        if (plugin != null)
            config.addPlugin(plugin);
        return HeadlessEngineTestAccess.startWithItsSound(config, folder);
    }

    @Test
    void anEngineHasTheMusicOfTheLibrary() throws Exception {
        Engine engine = start(null);
        try {
            assertInstanceOf(MusicService.class, engine.music());
            assertNull(engine.music().current());
        } finally {
            HeadlessEngineTestAccess.shutdown(engine);
        }
    }

    @Test
    void theGameHasItsOwnMusic() throws Exception {
        Engine engine = start(new IPlugin() {
            @Override
            public String namespace() {
                return "game";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.services().replace(EngineServices.MUSIC, engine -> new Silence());
            }
        });
        try {
            assertEquals("silence", engine.music().current());
        } finally {
            HeadlessEngineTestAccess.shutdown(engine);
        }
    }
}
