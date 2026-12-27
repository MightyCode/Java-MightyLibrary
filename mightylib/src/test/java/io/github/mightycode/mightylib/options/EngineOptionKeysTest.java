package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.graphics.color.PictureSettings;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.sounds.ISoundService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The options of the engine and what they set, in an engine without window
class EngineOptionKeysTest {
    @TempDir
    Path resources;
    @TempDir
    Path player;

    private Engine engine;
    private Runnable leave;

    private void start(IPlugin... plugins) {
        EngineConfig config = new EngineConfig().setPlayerDataFolder(player.toString()).setStrictResources(true);
        for (IPlugin plugin : plugins)
            config.addPlugin(plugin);
        engine = HeadlessEngineTestAccess.start(config, resources, false);
        leave = HeadlessEngineTestAccess.enter(engine);
    }

    @AfterEach
    void stop() {
        leave.run();
        HeadlessEngineTestAccess.shutdown(engine);
    }

    @Test
    void theDefaultsChangeNothing() {
        start();
        assertEquals(PictureSettings.DEFAULT, engine.colors().picture());
        assertEquals(1, engine.sound().getMasterVolume());
        assertEquals(ISoundService.DEFAULT_PAN_STRENGTH, engine.sound().getPanStrength());
        assertFalse(engine.sound().isMutedWithoutFocus());
        assertEquals(12, engine.options().list().size());
        // Nothing written by a start
        assertFalse(Files.exists(player.resolve("options")));
    }

    @Test
    void eachOptionSetsItsPartOfTheEngine() {
        start();
        EngineOptions options = engine.options();
        options.set(EngineOptionKeys.GAMMA, 1.5f);
        options.set(EngineOptionKeys.BRIGHTNESS, 0.5f);
        options.set(EngineOptionKeys.CONTRAST, 9f);
        assertEquals(PictureSettings.of(1.5f, 0.5f, PictureSettings.MAX), engine.colors().picture());
        options.resetPage(EngineOptionKeys.PICTURE_PAGE);
        assertEquals(PictureSettings.DEFAULT, engine.colors().picture());

        options.set(EngineOptionKeys.MASTER_VOLUME, 0.5f);
        assertEquals(0.25f, engine.sound().getMasterVolume(), "the curve of the volumes");
        options.set(EngineOptionKeys.PAN_STRENGTH, 0f);
        assertEquals(0, engine.sound().getPanStrength());
        options.set(EngineOptionKeys.MUTED_WITHOUT_FOCUS, true);
        assertTrue(engine.sound().isMutedWithoutFocus());
        // No gamepads without window: kept all the same
        options.set(EngineOptionKeys.RUMBLE, 0.5f);
        assertEquals(0.5f, options.get(EngineOptionKeys.RUMBLE));
    }

    // The picture belongs to the screen of the machine, the sound to the player; back at the next start
    @Test
    void thePictureIsKeptForTheMachine() {
        start();
        engine.options().set(EngineOptionKeys.GAMMA, 1.5f);
        engine.options().set(EngineOptionKeys.PAN_STRENGTH, 0.5f);
        stop();
        assertTrue(Files.exists(player.resolve("options/machine/mightylib.json")));
        assertTrue(Files.exists(player.resolve("options/player/mightylib.json")));
        start();
        assertEquals(1.5f, engine.colors().picture().gamma());
        assertEquals(0.5f, engine.sound().getPanStrength());
    }

    @Test
    void aGameChoosesAnotherDefault() {
        start(new IPlugin() {
            @Override
            public String namespace() { return "game"; }

            @Override
            public void register(EngineRegistry registry) {
                registry.options().defaultValue(EngineOptionKeys.MUTED_WITHOUT_FOCUS, true);
            }
        });
        assertTrue(engine.sound().isMutedWithoutFocus());
        assertTrue(engine.options().isDefault(EngineOptionKeys.MUTED_WITHOUT_FOCUS));
    }
}
