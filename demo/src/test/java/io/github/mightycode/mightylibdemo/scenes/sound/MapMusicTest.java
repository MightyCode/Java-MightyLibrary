package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The music of SoundMap2D and the one that comes with it from Sound2D, without window nor sound card: resumed at the
 * launch, silent near the machine whatever the key pressed there, stopped with the scene that nobody follows.
 */
class MapMusicTest {
    private static final String BATCH = "soundmap";

    private TestEngine engine;
    private IMusicService service;
    private TravellingMusic travelling;
    private MapMusic music;

    @BeforeEach
    void enterTheMap() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        service = engine.engine().music();
        engine.run(() -> {
            engine.resources().loadBatch(BATCH);
            travelling = new TravellingMusic(engine.engine());
            travelling.arrive();
            music = new MapMusic(engine.engine());
        });
        engine.loadUntilDone();
    }

    @AfterEach
    void close() {
        engine.run(() -> {
            travelling.leave();
            engine.resources().unloadBatch(BATCH);
        });
        engine.loadUntilDone();
        engine.close();
    }

    // The music asked before, playing
    private void playFromTheOtherScene(String name) {
        engine.run(() -> service.play(name));
        engine.loadUntilDone();
        engine.step(5);
    }

    private double advance() {
        double before = engine.supply(service::position);
        engine.step(5);
        return engine.supply(service::position) - before;
    }

    @Test
    void theMusicInLayersStartsWhenNoneCame() {
        engine.run(music::launch);
        engine.step(5);
        assertEquals(MapMusic.MUSIC, engine.supply(service::current));
        assertTrue(advance() > 0);
    }

    @Test
    void aMusicPausedInTheOtherSceneIsHeardAgain() {
        playFromTheOtherScene(MapMusic.MUSIC);
        engine.run(service::pause);
        double position = engine.supply(service::position);

        engine.run(music::launch);
        assertFalse(engine.supply(service::isPaused));
        assertTrue(advance() > 0);
        assertTrue(engine.supply(service::position) > position, "it goes on at its place");
    }

    @Test
    void theMusicWaitsNearTheMachine() {
        engine.run(music::launch);
        engine.step(5);
        engine.run(() -> music.holdNear(true));
        assertTrue(engine.supply(service::isPaused));
        String mix = engine.supply(service::currentMix);
        engine.run(music::nextMood);
        engine.run(() -> music.holdNear(true));
        assertNotEquals(mix, engine.supply(service::currentMix));
        assertTrue(engine.supply(service::isPaused));

        engine.run(() -> music.holdNear(false));
        assertFalse(engine.supply(service::isPaused));
        assertTrue(advance() > 0);
    }

    // The launch of another music ends the pause: both would play the same files
    @Test
    void theMusicLaunchedNearTheMachineWaitsToo() {
        playFromTheOtherScene(TravellingMusic.GENERATED);
        engine.run(music::launch);
        engine.run(() -> music.holdNear(true));
        engine.run(() -> {
            music.nextMood();
            music.holdNear(true);
        });
        assertEquals(MapMusic.MUSIC, engine.supply(service::current));
        assertTrue(engine.supply(service::isPaused));

        engine.run(() -> music.holdNear(false));
        engine.step(5);
        assertEquals(MapMusic.MUSIC, engine.supply(service::current));
        assertTrue(advance() > 0);
    }

    // The map is left near the machine
    @Test
    void theMusicHeldGoesOnInTheNextScene() {
        engine.run(music::launch);
        engine.step(5);
        engine.run(() -> {
            music.holdNear(true);
            music.close();
        });
        assertFalse(engine.supply(service::isPaused));
    }

    @Test
    void onlyTheOtherSceneKeepsTheMusicAndItsData() {
        playFromTheOtherScene(TravellingMusic.GENERATED);
        engine.run(() -> {
            TravellingMusic left = new TravellingMusic(engine.engine());
            left.travel();
            left.leave();
        });
        assertEquals(TravellingMusic.GENERATED, engine.supply(service::current));

        // The scene that arrives, left before its launch
        engine.run(() -> new TravellingMusic(engine.engine()).leave());
        engine.step();
        assertNull(engine.supply(service::current));
        assertFalse(engine.resources().isExistingResource(MusicData.class, TravellingMusic.GENERATED));
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }
}
