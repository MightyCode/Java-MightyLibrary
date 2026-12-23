package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The map of SoundMap2D, without window nor sound card: the objects of its map, the places of the sounds of the code,
 * their total, the voices of the engine never exceeded, the listener that changes.
 */
class SoundMapRoomTest {
    private static final String BATCH = "soundmap";
    private static final int TOTAL = 500;
    // The rivers, the fires, the gusts of wind, the walkers and the machine, the two falloffs
    private static final int MAP_SOUNDS = 3 + 24 + 8 + 4 + 1 + 2;
    // More than the longest fade of the room (0.6 s), in ticks
    private static final int FADE = 60;

    private TestEngine engine;
    private SoundMapRoom room;
    private int total = TOTAL;

    @BeforeEach
    void enterTheMap() {
        engine = MightyTest.headless(new DemoTestConfig().get()).start();
        engine.run(() -> engine.resources().loadBatch(BATCH));
        engine.loadUntilDone();
        room = engine.supply(() -> new SoundMapRoom(engine.engine().sound(),
                engine.resources().getResource(TileMap.class, SoundMapRoom.MAP)));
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
            engine.run(() -> room.update(total));
        }
    }

    private void setTotal(int next) {
        total = next;
        steps(FADE);
    }

    // Walks to a point of the world
    private void walkTo(float x, float y) {
        engine.run(() -> room.walk(x - room.characterX(), y - room.characterY()));
        steps(2);
    }

    private static int inRange(ISoundService sounds) {
        int count = 0;
        for (ISound sound : sounds.getSounds()) {
            if (sound.distanceVolume() > 0)
                ++count;
        }
        return count;
    }

    // The machine is off: it is a sound of the map that does not play
    @Test
    void theTotalFollowsTheTweakWithTheMapFirst() {
        steps(2);
        ISoundService sounds = engine.engine().sound();
        assertEquals(MAP_SOUNDS, room.mapSounds());
        assertEquals(TOTAL - MAP_SOUNDS, room.launchedSounds());
        assertEquals(TOTAL - 1, engine.supply(() -> sounds.getSounds().size()));

        setTotal(900);
        assertEquals(899, engine.supply(() -> sounds.getSounds().size()));
        setTotal(10);
        assertEquals(0, room.launchedSounds());
        assertEquals(MAP_SOUNDS - 1, engine.supply(() -> sounds.getSounds().size()));
        setTotal(0);
        assertEquals(0, engine.supply(() -> sounds.getSounds().size()), "the map is left too");
        setTotal(TOTAL);
        assertEquals(TOTAL - 1, engine.supply(() -> sounds.getSounds().size()));
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void thePlacesAreTheSameAtEachRunAndLeaveTheOtherZonesInPeace() {
        SoundMapPlaces first = new SoundMapPlaces();
        SoundMapPlaces second = new SoundMapPlaces();
        for (int index = 0; index < SoundMapPlaces.MAX_SOUNDS; ++index) {
            assertEquals(first.x(index), second.x(index));
            assertEquals(first.y(index), second.y(index));
            for (float[] rect : List.of(SoundMapPlaces.GROUP, SoundMapPlaces.CURVE)) {
                float dx = Math.max(Math.max(rect[0] - first.x(index), first.x(index) - rect[0] - rect[2]), 0);
                float dy = Math.max(Math.max(rect[1] - first.y(index), first.y(index) - rect[1] - rect[3]), 0);
                assertTrue(Math.max(dx, dy) >= SoundMapPlaces.RANGE, "sound " + index);
            }
        }
    }

    @Test
    void theCrowdHasMoreSoundsInRangeThanVoicesAndNeverExceedsThem() {
        float[] crowd = SoundMapPlaces.CROWD;
        walkTo(crowd[0] + crowd[2] / 2, crowd[1] + crowd[3] / 2);
        ISoundService sounds = engine.engine().sound();
        int voices = sounds.getVoices();
        for (int step = 0; step < 100; ++step) {
            engine.run(() -> room.walk(-20, 0));
            steps(1);
            int used = engine.supply(sounds::getUsedVoices);
            assertTrue(used <= voices, used + " voices");
        }
        walkTo(crowd[0] + crowd[2] / 2, crowd[1] + crowd[3] / 2);
        steps(FADE);
        engine.run(() -> {
            assertTrue(inRange(sounds) > voices, inRange(sounds) + " in range");
            assertEquals(voices, sounds.getUsedVoices());
            for (ISound sound : sounds.getSounds())
                assertTrue(sound.distanceVolume() > 0 || sound.isVirtual(), "a voice out of range");
        });
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theListenerGoesFromTheCharacterToTheCameraThenToTheWalker() {
        steps(1);
        engine.run(() -> {
            Vector2f heard = new Vector2f();
            ISoundService sounds = engine.engine().sound();
            assertEquals(SoundMapRoom.EListener.CHARACTER, room.listener());
            room.walk(-100, 20);
            sounds.getListener().target().position(heard);
            assertEquals(room.characterX(), heard.x);
            assertEquals(room.characterY(), heard.y);

            room.nextListener();
            assertTrue(sounds.getListener().isOnCamera());

            room.nextListener();
            assertEquals(SoundMapRoom.EListener.WALKER, room.listener());
            Entity walker = room.world().find("walker1");
            sounds.getListener().target().position(heard);
            assertEquals(walker.x(), heard.x, 20);
            assertEquals(walker.y(), heard.y, 20);

            room.nextListener();
            assertEquals(SoundMapRoom.EListener.CHARACTER, room.listener());
            assertFalse(sounds.getListener().isOnCamera());
        });
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theFalloffOfTheDemoIsHeardWholeWhereTheDefaultOneFalls() {
        steps(1);
        FalloffPair falloffs = room.falloffs();
        Vector2f place = new Vector2f();
        falloffs.linear().position(place);
        walkTo(place.x - 105, place.y);
        float linear = engine.supply(() -> falloffs.linear().distanceVolume());
        falloffs.plateau().position(place);
        walkTo(place.x + 105, place.y);
        assertEquals(0.5f, linear, 0.06f);
        assertEquals(1, engine.supply(() -> falloffs.plateau().distanceVolume()));
        assertEquals(0, FalloffPair.PLATEAU.volume(1), 1e-6f);
        assertEquals(1, FalloffPair.PLATEAU.volume(0.6f), 1e-6f);
    }

    @Test
    void theFloorsOfTheGroupFollowTheCharacterAndWaitFarFromIt() {
        LayeredMachine machine = engine.supply(() -> new LayeredMachine(engine.engine()));
        float x = SoundMapPlaces.GROUP[0] + 100;
        engine.run(() -> machine.update(3000, 100));
        steps(2);
        assertFalse(machine.isHeard());
        assertEquals(ESoundState.PAUSED, engine.supply(() -> machine.group().state()));

        engine.run(() -> machine.update(x, LayeredMachine.FloorTop(2) + LayeredMachine.FloorHeight() / 2));
        steps(10);
        assertTrue(machine.isHeard());
        assertEquals(ESoundState.PLAYING, engine.supply(() -> machine.group().state()));
        assertTrue(engine.supply(() -> machine.group().playedSeconds()) > 0);
        assertTrue(machine.volume(2) > machine.volume(1) && machine.volume(1) > machine.volume(0));

        engine.run(() -> machine.update(x, LayeredMachine.FloorTop(0) + LayeredMachine.FloorHeight() / 2));
        assertTrue(machine.volume(0) > machine.volume(1) && machine.volume(1) > machine.volume(2));
        engine.run(machine::close);
        steps(2);
        assertTrue(engine.problems().isEmpty(), engine.problems().toString());
    }

    @Test
    void theLeverSwitchesTheMachine() {
        steps(2);
        SoundComponent machine = room.world().find("machine").component(SoundComponent.class);
        assertFalse(engine.supply(machine::isPlaying));
        engine.run(room::pullLever);
        steps(1);
        assertTrue(engine.supply(machine::isPlaying));
    }
}
