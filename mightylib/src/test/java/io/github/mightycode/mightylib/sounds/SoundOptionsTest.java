package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The volumes of the player as options: on the nodes of the gain tree of a game, in an engine without window
class SoundOptionsTest {
    private static final Option<Float> MUSIC = SoundOptions.volume("game:music_volume");
    private static final Option<Float> LOST = SoundOptions.volume("game:lost_volume");

    @TempDir
    Path resources;
    @TempDir
    Path player;

    private Engine engine;
    private Runnable leave;

    private void start() throws IOException {
        Files.writeString(resources.resolve("game.gaintree"), "{\"global\": {\"value\": 1, "
                + "\"music\": {\"value\": 0.5}, \"sfx\": {\"value\": 1}}}");
        engine = HeadlessEngineTestAccess.start(new EngineConfig().setPlayerDataFolder(player.toString())
                .setGainTreePath("game.gaintree").addPlugin(new IPlugin() {
                    @Override
                    public String namespace() { return "game"; }

                    @Override
                    public void register(EngineRegistry registry) {
                        registry.options().register(MUSIC, SoundOptions.nodeVolume("music"))
                                .register(LOST, SoundOptions.nodeVolume("lost"));
                    }
                }), resources, true);
        leave = HeadlessEngineTestAccess.enter(engine);
    }

    @AfterEach
    void stop() {
        if (leave != null)
            leave.run();
        if (engine != null)
            HeadlessEngineTestAccess.shutdown(engine);
    }

    // The volume follows its square; the gain of the game (0.5) is left alone, a node the game renamed is only reported
    @Test
    void aVolumeSetsTheNodeAndComesBack() throws IOException {
        start();
        ISoundService sound = engine.sound();
        assertEquals(1, sound.getNodeVolume("music"));
        engine.options().set(MUSIC, 0.5f);
        assertEquals(0.25f, sound.getNodeVolume("music"));
        assertEquals(0.125f, sound.getNodeGain("music"));
        assertEquals(1, sound.getNodeGain("sfx"));
        sound.changeGain("music", 1);
        assertEquals(0.25f, sound.getNodeGain("music"));
        engine.options().set(LOST, 0.5f);
        assertEquals(0.5f, engine.options().get(LOST));

        leave.run();
        leave = null;
        HeadlessEngineTestAccess.shutdown(engine);
        start();
        assertEquals(0.25f, engine.sound().getNodeVolume("music"));
    }

    // Without window, nothing takes the focus away
    @Test
    void anEngineWithoutWindowKeepsItsSounds() throws IOException {
        start();
        SoundService sound = (SoundService) engine.sound();
        sound.setMutedWithoutFocus(true);
        sound.lateUpdate();
        assertTrue(sound.isMutedWithoutFocus());
        assertTrue(sound.isFocused());
    }
}
