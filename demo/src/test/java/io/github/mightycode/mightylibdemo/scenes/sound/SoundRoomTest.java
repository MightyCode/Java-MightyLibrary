package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The room of the zone entities of Sound2D, without window nor sound card: the sound objects of its map, the machine
 * switched by the lever, the walker killed, the room left and entered again, the visitor that hears; the descriptions of
 * sounds of the zone variants.
 */
class SoundRoomTest {
    private static final String BATCH = "soundformats";
    private static final float LEFT = 60;
    private static final float TOP = 594;
    // More than the longest fade of the room (0.6 s), in ticks
    private static final int FADE = 60;

    private TestEngine engine;
    private SoundRoom room;

    @BeforeEach
    void enterTheRoom() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        engine.run(() -> engine.resources().loadBatch(BATCH));
        engine.loadUntilDone();
        room = engine.supply(() -> new SoundRoom(engine.resources().getResource(TileMap.class, SoundRoom.MAP),
                LEFT, TOP));
    }

    @AfterEach
    void close() {
        engine.run(() -> {
            room.close();
            engine.resources().unloadBatch(BATCH);
        });
        engine.loadUntilDone();
        engine.close();
    }

    private void steps(int count) {
        for (int index = 0; index < count; ++index) {
            engine.step();
            engine.run(room::update);
        }
    }

    private SoundComponent sound(String name) {
        Entity entity = room.world().find(name);
        assertNotNull(entity, name);
        SoundComponent sound = entity.component(SoundComponent.class);
        assertNotNull(sound, name);
        return sound;
    }

    private SoundData data(String name) {
        return engine.resources().getResource(SoundData.class, name);
    }

    private int sounds() {
        return engine.supply(() -> engine.engine().sound().getSounds().size());
    }

    @Test
    void theObjectsOfTheMapSoundFromTheirPlace() {
        steps(2);
        engine.run(() -> {
            assertTrue(sound("river").isPlaying());
            assertTrue(sound("spring").isPlaying());
            assertTrue(sound("walker").isPlaying());
            ISound river = sound("river").sound();
            assertEquals(240, river.width());
            assertEquals(100, river.height());
            assertEquals(0, sound("spring").sound().width());
        });
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theLeverSwitchesTheMachine() {
        steps(2);
        assertFalse(engine.supply(() -> sound("machine").isPlaying()));
        int before = sounds();

        engine.run(room::pullLever);
        steps(1);
        assertTrue(engine.supply(() -> sound("machine").isPlaying()));
        assertEquals(before + 1, sounds());

        // Its signal reaches the machine at the next update
        engine.run(room::pullLever);
        steps(1);
        assertFalse(engine.supply(() -> sound("machine").isPlaying()));
        steps(FADE);
        assertEquals(before, sounds());
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theLoopOfTheWalkerGoesWithItAndTheRoomLeftIsSilent() {
        steps(2);
        engine.run(room::killWalker);
        steps(FADE);
        assertNull(engine.supply(() -> room.world().find("walker")));
        assertEquals(2, sounds(), "the river and the spring");

        engine.run(room::leaveOrEnter);
        assertFalse(room.isIn());
        steps(FADE);
        assertEquals(0, sounds());

        engine.run(room::leaveOrEnter);
        steps(2);
        assertEquals(3, sounds(), "the river, the spring and the walker");
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theDescriptionsOfTheZoneVariantsLimitTheirSounds() {
        steps(2);
        engine.run(() -> {
            assertEquals(4, data("footstep").description().variants().size());
            for (int index = 0; index < 20; ++index)
                engine.engine().sound().playOnce(data("hit"));
        });
        steps(1);
        assertEquals(19, engine.supply(() -> engine.engine().sound().getLimitedSounds()));

        engine.run(() -> {
            for (int index = 0; index < 6; ++index)
                engine.engine().sound().play(new SoundSettings("beacon").loop());
        });
        steps(2);
        assertEquals(3, engine.supply(() -> engine.engine().sound().getSounds().stream()
                .filter(sound -> sound.name().equals("beacon") && !sound.isVirtual()).count()));
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theVisitorHearsAndMovesOnlyWhenItIsAsked() {
        engine.hold(ActionId.MOVE_LEFT_2D);
        steps(10);
        float start = engine.supply(() -> room.world().find("visitor").x());
        assertEquals(LEFT + 560, start, 1e-3f);

        engine.run(() -> room.setVisited(true));
        steps(400);
        engine.run(() -> {
            Entity visitor = room.world().find("visitor");
            assertEquals(LEFT, visitor.x(), 1e-3f, "stopped at the side of the room");
            Vector2f heard = new Vector2f();
            engine.engine().sound().getListener().target().position(heard);
            assertEquals(visitor.centerX(), heard.x, 1e-3f);
            assertEquals(visitor.centerY(), heard.y, 1e-3f);
        });
        engine.releaseInputs();
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theVisitorHearsAgainOnceTheRoomIsEnteredAgain() {
        engine.run(() -> room.setVisited(true));
        steps(2);
        engine.run(room::leaveOrEnter);
        steps(2);
        engine.run(room::leaveOrEnter);
        steps(2);
        engine.hold(ActionId.MOVE_LEFT_2D);
        steps(10);
        engine.run(() -> {
            Entity visitor = room.world().find("visitor");
            assertTrue(visitor.x() < LEFT + 560, "moved");
            Vector2f heard = new Vector2f();
            engine.engine().sound().getListener().target().position(heard);
            assertEquals(visitor.centerX(), heard.x, 1e-3f);
        });
        engine.releaseInputs();
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theVisitorIsNotChosenWhileTheRoomIsLeft() {
        int camera = PlacedZone.VISITOR - 1;
        assertEquals(PlacedZone.VISITOR, PlacedZone.NextListener(camera, true));
        assertEquals(PlacedZone.CHARACTER, PlacedZone.NextListener(camera, false));
        assertEquals(PlacedZone.CHARACTER, PlacedZone.NextListener(PlacedZone.VISITOR, true));
        assertEquals(camera, PlacedZone.NextListener(camera - 1, false));
    }
}
