package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The captions of the demo, written by what it wraps around the sound: the sounds heard only, their side, nothing kept
 * for a scene that shows none.
 */
class CaptionsServiceTest {
    private static final String BATCH = "soundmap";

    private TestEngine engine;
    private CaptionsService captions;
    private ISoundService sounds;

    @BeforeEach
    void start() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        engine.run(() -> {
            engine.resources().loadBatch(BATCH);
            sounds = engine.engine().sound();
            sounds.getListener().setPosition(0, 0);
        });
        engine.loadUntilDone();
        captions = engine.engine().service(CaptionsService.KEY);
    }

    @AfterEach
    void close() {
        engine.run(() -> {
            for (var sound : sounds.getSounds())
                sound.stop();
            engine.resources().unloadBatch(BATCH);
        });
        engine.loadUntilDone();
        engine.close();
    }

    private String text() {
        return engine.supply(captions::text);
    }

    private SoundData data(String name) {
        return engine.resources().getResource(SoundData.class, name);
    }

    @Test
    void aSoundHeardIsWrittenWithItsSideAndOneOutOfRangeIsNot() {
        engine.run(() -> {
            captions.setRecording(true);
            sounds.play(new SoundSettings("chime").loop().range(100).position(-90, 0));
            sounds.play(new SoundSettings("campfire").loop().range(100).position(90, 0));
            sounds.play(new SoundSettings("river").loop().range(100).position(500, 0));
            sounds.play("selectwav");
        });
        engine.step();
        String text = text();
        assertTrue(text.contains("chime (left)"), text);
        assertTrue(text.contains("campfire (right)"), text);
        assertTrue(text.endsWith("selectwav"), text);
        assertFalse(text.contains("river"), text);
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void aShortSoundIsWrittenOnceThenGoes() {
        engine.run(() -> {
            captions.setRecording(true);
            sounds.playOnce(data("footstep"), -200, 0);
            sounds.playOnce(data("footstep"), -210, 0);
            // Its range is 260
            sounds.playOnce(data("footstep"), 400, 0);
        });
        assertEquals("footstep (left)", text());
        int changes = captions.changes();
        engine.run(() -> sounds.playOnce(data("footstep"), -200, 0));
        assertEquals(changes, captions.changes(), "the same line lasts longer");

        engine.step((int) (CaptionsService.SECONDS / engine.supply(GameTime::FixedDeltaTime)) + 2);
        assertEquals("", text());
        assertNotEquals(changes, captions.changes());
    }

    @Test
    void aShortSoundGivenASideIsWrittenWithIt() {
        engine.run(() -> {
            captions.setRecording(true);
            sounds.playOnce(data("chime"), null, 1, 1, 0.7f);
            sounds.playOnce(data("footstep"), null, 1, 1, -0.7f);
        });
        assertEquals("chime (right)\nfootstep (left)", text());
    }

    @Test
    void theOldestLeavesItsPlaceAndNothingIsKeptWithoutAsking() {
        engine.run(() -> {
            sounds.playOnce(data("chime"));
            sounds.play("chime");
        });
        engine.step();
        assertEquals("", text());

        String[] names = {"chime", "campfire", "river", "breeze", "footstep", "selectwav"};
        engine.run(() -> captions.setRecording(true));
        for (String name : names) {
            engine.run(() -> sounds.playOnce(data(name)));
            engine.step();
        }
        String text = text();
        assertEquals(CaptionsService.LINES, text.split("\n").length, text);
        assertFalse(text.contains("chime"), text);
        assertTrue(text.contains("selectwav"), text);

        engine.run(() -> captions.setRecording(false));
        assertEquals("", text());
    }
}
