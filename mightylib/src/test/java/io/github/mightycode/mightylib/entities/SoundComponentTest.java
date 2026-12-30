package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static io.github.mightycode.mightylib.entities.EntityAttachTest.Walker;
import static io.github.mightycode.mightylib.sounds.SoundBenchEngine.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A sound carried by an entity, on a service without output: when it starts, where it is heard from, how it ends (the
 * death of the entity, the departure of its room, the component taken out), and what is asked before the entity is awake.
 */
@ExtendWith(BareEngineExtension.class)
class SoundComponentTest {
    private static final float TICK = 1f / 64;
    private static final float EPSILON = 1e-5f;

    @TempDir
    Path folder;

    private SoundBenchEngine sounds;
    private final EntityWorld world = new EntityWorld();

    @BeforeEach
    void open() throws IOException {
        sounds = new SoundBenchEngine(folder, 4);
    }

    @AfterEach
    void close() {
        world.clear();
        sounds.close();
    }

    private static SoundComponent loop() {
        return new SoundComponent(new SoundSettings(LONG).node(PLAIN).loop().range(10).panWidth(5));
    }

    private static SoundComponent shot() {
        return new SoundComponent(new SoundSettings(SECOND).node(PLAIN).range(10));
    }

    // An entity of 2 x 2 units whose middle is here
    private static Entity at(float x, float y) {
        return new Entity("source").setBox(x - 1, y - 1, 2, 2);
    }

    private static Vector2f position(ISound sound) {
        return sound.position(new Vector2f());
    }

    // ---- The start ----

    @Test
    void aLoopStartsWithItsEntityAndAShortSoundWaits() {
        Entity entity = at(3, 4);
        SoundComponent loop = entity.add(loop());
        SoundComponent shot = entity.add(shot());
        assertNull(loop.sound());
        assertTrue(loop.isAutoPlay());
        assertFalse(shot.isAutoPlay());
        world.add(entity);
        assertTrue(loop.isPlaying());
        assertFalse(shot.isPlaying());
        sounds.tick(TICK);
        assertEquals(1, sounds.service().getUsedVoices());
        assertEquals(0.5f, sounds.volume(0), EPSILON);
        assertEquals(0.6f, sounds.pan(0), EPSILON);

        shot.play();
        sounds.tick(TICK);
        assertTrue(shot.isPlaying());
        shot.play();
        assertEquals(2, sounds.service().getSounds().size(), "it plays: nothing more");
        ISound first = shot.sound();
        sounds.tick(1);
        assertFalse(shot.isPlaying(), "over");
        shot.play();
        assertSame(first, shot.sound());
        assertTrue(shot.isPlaying());
        assertEquals(0, sounds.problems());
    }

    // Its entity slowed down before or after the launch, stopped, carried; left alone, its sound is no longer held
    @Test
    void theSoundGoesAtTheSpeedOfItsEntity() {
        sounds.service().setNodeFollowsGameTime(PLAIN, true);
        sounds.service().setNodePitchFollowsGameTime(PLAIN, true);
        Entity carrier = at(0, 0);
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        SoundComponent shot = entity.add(shot().setFinishesAlone(true));
        entity.setTimeScale(0.5f);
        world.add(carrier);
        world.add(entity);
        sounds.tick(TICK);
        float at = loop.playedSeconds();
        sounds.tick(1);
        assertEquals(at + 0.5f, loop.playedSeconds(), 1e-4f);

        entity.attachTo(carrier, 0, 0);
        carrier.setTimeScale(0.5f);
        assertEquals(0.25f, loop.sound().timeScale());
        shot.play();
        assertEquals(0.25f, shot.sound().timeScale());
        sounds.tick(TICK);
        carrier.setTimeScale(0);
        sounds.tick(TICK);
        assertEquals(ESoundState.PAUSED, loop.sound().state());

        carrier.setTimeScale(0.5f);
        sounds.tick(TICK);
        ISound left = shot.sound();
        world.remove(entity);
        sounds.tick(TICK);
        assertEquals(ESoundState.PLAYING, left.state());
        assertEquals(1, left.timeScale());
        assertEquals(0, sounds.problems());
    }

    // The sounds of a world paused alone wait with it
    @Test
    void theSoundFollowsTheClockOfItsWorld() {
        sounds.service().setNodeFollowsGameTime(PLAIN, true);
        ManualClock clock = new ManualClock();
        world.setClock(clock);
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        world.add(entity);
        sounds.tick(TICK);
        assertEquals(ESoundState.PLAYING, loop.sound().state());
        clock.setPaused(true);
        sounds.tick(TICK);
        assertEquals(ESoundState.PAUSED, loop.sound().state());
        clock.setPaused(false);
        sounds.tick(TICK);
        assertEquals(ESoundState.PLAYING, loop.sound().state());

        // A clock given later drives the sounds already launched
        ManualClock other = new ManualClock();
        other.setPaused(true);
        world.setClock(other);
        sounds.tick(TICK);
        assertEquals(ESoundState.PAUSED, loop.sound().state());
    }

    @Test
    void aClockGivenWithTheSettingsIsKept() {
        sounds.service().setNodeFollowsGameTime(PLAIN, true);
        ManualClock clock = new ManualClock();
        clock.setPaused(true);
        world.setClock(clock);
        ManualClock own = new ManualClock();
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(new SoundComponent(new SoundSettings(LONG).node(PLAIN).loop().clock(own)));
        world.add(entity);
        sounds.tick(TICK);
        assertEquals(ESoundState.PLAYING, loop.sound().state());
        own.setPaused(true);
        sounds.tick(TICK);
        assertEquals(ESoundState.PAUSED, loop.sound().state());
    }

    @Test
    void theAutomaticStartIsChosen() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setAutoPlay(false));
        SoundComponent shot = entity.add(shot().setAutoPlay(true));
        world.add(entity);
        assertFalse(loop.isPlaying());
        assertTrue(shot.isPlaying());
    }

    @Test
    void whatIsAskedBeforeTheEntityIsAwakeReplacesTheStart() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        SoundComponent shot = entity.add(shot());
        loop.stop();
        shot.play();
        assertNull(shot.sound());
        world.add(entity);
        assertFalse(loop.isPlaying());
        assertTrue(shot.isPlaying());

        // For this time only
        world.remove(entity);
        world.add(entity);
        assertTrue(loop.isPlaying());
        assertFalse(shot.isPlaying());
    }

    @Test
    void whatIsAskedWhileTheEntityLeavesIsNotKept() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        SoundComponent shot = entity.add(shot());
        // Its departure comes after the one of the sounds
        entity.add(new EntityComponent() {
            @Override
            protected void onRemoved() {
                loop.stop();
                shot.play();
            }
        });
        world.add(entity);
        world.remove(entity);
        world.add(entity);
        assertTrue(loop.isPlaying());
        assertFalse(shot.isPlaying());
    }

    @Test
    void aSoundStoppedWhenItsEntityAwakesIsNeverHeard() {
        Entity entity = new Entity("machine") {
            @Override
            protected void onAwake() {
                component(SoundComponent.class).stop();
            }
        };
        SoundComponent loop = entity.add(loop());
        world.add(entity);
        assertFalse(loop.isPlaying());
        sounds.tick(TICK);
        assertEquals(0, sounds.plays());
        assertTrue(sounds.service().getSounds().isEmpty());
    }

    // ---- Its place ----

    @Test
    void theSoundFollowsItsEntityAndItsCarrier() {
        Walker platform = new Walker("platform", 2, 0);
        Entity lamp = at(1, 0);
        SoundComponent loop = lamp.add(loop());
        world.add(platform);
        world.add(lamp);
        lamp.attachTo(platform, 0, -1);
        sounds.tick(TICK);
        assertEquals(new Vector2f(1, 0), position(loop.sound()));
        world.update(TICK);
        sounds.tick(TICK);
        assertEquals(new Vector2f(3, 0), position(loop.sound()));
        assertEquals(0.7f, sounds.volume(0), EPSILON);

        loop.setOffset(0.5f, 0.25f);
        sounds.tick(TICK);
        assertEquals(new Vector2f(2.5f, -0.75f), position(loop.sound()));
        loop.centerOnEntity();
        sounds.tick(TICK);
        assertEquals(new Vector2f(3, 0), position(loop.sound()));
    }

    @Test
    void anEntityOutOfTheActiveAreaIsStillHeard() {
        Entity entity = at(5, 0);
        entity.add(loop());
        world.add(entity);
        world.setActiveArea(1000, 1000, 1, 1);
        world.update(TICK);
        entity.setPosition(1, -1);
        world.update(TICK);
        sounds.tick(TICK);
        assertEquals(0.8f, sounds.volume(0), EPSILON);
    }

    // ---- The end ----

    @Test
    void theSoundFadesOutWithItsEntity() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        world.add(entity);
        sounds.tick(TICK);
        ISound sound = loop.sound();
        world.remove(entity);
        assertNull(loop.sound());
        assertFalse(loop.isPlaying());
        assertEquals(SoundComponent.DEFAULT_FADE_OUT, loop.fadeOut());
        sounds.tick(0.1f);
        assertEquals(0.5f, sounds.volume(0), EPSILON);
        sounds.tick(0.11f);
        assertEquals(ESoundState.ENDED, sound.state());

        loop.setFadeOut(0);
        world.add(entity);
        sounds.tick(TICK);
        world.remove(entity);
        assertEquals(0, sounds.service().getUsedVoices(), "cut at once");
    }

    @Test
    void aSoundThatFinishesAloneIsHeardToTheEndOfItsPassAtItsLastPlace() {
        Entity entity = at(5, 0);
        SoundComponent loop = entity.add(loop().setFinishesAlone(true));
        world.add(entity);
        sounds.tick(TICK);
        sounds.tick(4);
        ISound sound = loop.sound();
        entity.setPosition(1, -1);
        world.remove(entity);
        entity.setPosition(100, 100);
        sounds.tick(5);
        assertEquals(ESoundState.PLAYING, sound.state());
        assertEquals(new Vector2f(2, 0), position(sound));
        assertNull(sound.target());
        assertEquals(0.8f, sounds.volume(0), EPSILON);
        sounds.tick(1);
        assertEquals(ESoundState.ENDED, sound.state(), "one pass");
    }

    // Its entity gone, then its room with its files: nothing waits for them, nothing starts again with them
    @Test
    void aSoundThatFinishesAloneEndsWithItsFile() throws Exception {
        sounds.close();
        sounds = SoundBenchEngine.unloaded(folder.resolve("unloaded"), 4);
        sounds.loadNow(LONG);
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setFinishesAlone(true));
        world.add(entity);
        sounds.tick(TICK);
        ISound sound = loop.sound();
        world.remove(entity);
        sounds.tick(1);
        assertEquals(ESoundState.PLAYING, sound.state());

        sounds.unloadNow(LONG);
        sounds.tick(TICK);
        assertEquals(ESoundState.ENDED, sound.state());
        sounds.loadNow(LONG);
        sounds.tick(TICK);
        assertEquals(0, sounds.service().getUsedVoices());
        assertEquals(0, sounds.problems(), "no WARNING");

        // Played again by a game that kept it, it is followed: it waits for its file
        sound.setLoop(true).play();
        sounds.tick(TICK);
        sounds.unloadNow(LONG);
        sounds.tick(TICK);
        assertEquals(ESoundState.WAITING, sound.state());
    }

    // Launched just before the end of its entity, while its file is read: it is heard once it is there
    @Test
    void aSoundThatFinishesAloneWaitsForAFileBeingLoaded() throws Exception {
        sounds.close();
        sounds = SoundBenchEngine.unloaded(folder.resolve("unloaded"), 4);
        sounds.askFor(LONG);
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setFinishesAlone(true));
        world.add(entity);
        ISound sound = loop.sound();
        world.remove(entity);
        sounds.tick(TICK);
        assertEquals(ESoundState.WAITING, sound.state());
        sounds.loadNow(LONG);
        sounds.tick(TICK);
        assertEquals(ESoundState.PLAYING, sound.state());
        assertEquals(0, sounds.problems());
    }

    @Test
    void theDepartureOfTheWorldStopsEvenASoundThatFinishesAlone() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setFinishesAlone(true));
        world.add(entity);
        sounds.tick(TICK);
        ISound sound = loop.sound();
        world.clear();
        sounds.tick(0.1f);
        assertEquals(ESoundState.PLAYING, sound.state(), "its fade out");
        sounds.tick(0.11f);
        assertEquals(ESoundState.ENDED, sound.state());
    }

    @Test
    void theDepartureOfTheRoomStopsEvenASoundThatFinishesAlone() {
        SoundComponent[] made = new SoundComponent[1];
        world.setFactories(EntityFactories.builder().add("Drip", (object, context) -> {
            Entity entity = context.place(new Entity("drip"));
            made[0] = entity.add(loop().setFinishesAlone(true));
            return entity;
        }).build());
        EntityGroup room = world.spawnMap(world.instance(MapSoundFactoryTest.room(MapObject.builder(1).className("Drip").point(0, 0).build())), 0, 0);
        sounds.tick(TICK);
        ISound sound = made[0].sound();
        world.removeGroup(room);
        // The listener is already in the next room
        sounds.service().getListener().setPosition(1000, 0);
        sounds.tick(0.1f);
        assertEquals(0.5f, sounds.volume(0), EPSILON);
        sounds.tick(0.11f);
        assertEquals(ESoundState.ENDED, sound.state());
    }

    @Test
    void theComponentTakenOutStopsItsSound() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        world.add(entity);
        sounds.tick(TICK);
        ISound sound = loop.sound();
        entity.remove(loop);
        assertNull(loop.sound());
        sounds.tick(1);
        assertEquals(ESoundState.ENDED, sound.state());
    }

    // ---- Stop, play again ----

    @Test
    void theSoundIsStoppedAndPlayedAgain() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setFadeOut(1));
        world.add(entity);
        sounds.tick(TICK);
        loop.stop();
        assertFalse(loop.isPlaying(), "it fades out");
        sounds.tick(0.5f);
        assertEquals(0.5f, sounds.volume(0), EPSILON);
        loop.play();
        assertTrue(loop.isPlaying());
        sounds.tick(TICK);
        assertEquals(1, sounds.volume(0));
        assertTrue(loop.sound().playedSeconds() > 0.5f, "from its position");
        loop.restart();
        sounds.tick(TICK);
        assertEquals(0, loop.sound().playedSeconds());
        loop.stop(0);
        assertEquals(ESoundState.ENDED, loop.sound().state());
        loop.play();
        sounds.tick(TICK);
        assertTrue(loop.isPlaying());
        assertThrows(IllegalArgumentException.class, () -> loop.stop(-1));
        assertThrows(IllegalArgumentException.class, () -> loop.setFadeOut(Float.NaN));
        assertTrue(loop.isPlaying());
    }

    @Test
    void aPositionIsAskedBeforeTheSoundOrWhileItPlays() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        assertEquals(0, loop.playedSeconds());
        loop.seek(3);
        assertEquals(3, loop.playedSeconds());
        world.add(entity);
        sounds.tick(TICK);
        assertEquals(3, loop.playedSeconds());
        assertSame(loop, loop.seek(6));
        sounds.tick(0.5f);
        assertEquals(6.5f, loop.playedSeconds());
        assertThrows(IllegalArgumentException.class, () -> loop.seek(-1));
        assertThrows(IllegalArgumentException.class, () -> loop.seek(Float.NaN));

        // The next entry is a new launch
        world.remove(entity);
        assertEquals(0, loop.playedSeconds());
        world.add(entity);
        sounds.tick(TICK);
        assertEquals(0, loop.playedSeconds());
        world.remove(entity);

        Entity other = at(0, 0);
        SoundComponent shot = other.add(shot());
        world.add(other);
        shot.seek(0.25f);
        assertFalse(shot.isPlaying(), "not launched by it");
        shot.restart();
        sounds.tick(TICK);
        assertEquals(0, shot.playedSeconds(), "from the start");
    }

    // Its scene ended while the world of the game went on
    @Test
    void aSoundThatLostItsTargetFollowsItsEntityAgainOncePlayed() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop());
        world.add(entity);
        sounds.tick(TICK);
        sounds.service().stopSoundsOf("scene");
        assertNull(loop.sound().target());
        assertFalse(loop.isPlaying());
        loop.play();
        entity.setPosition(4, -1);
        sounds.tick(TICK);
        assertEquals(new Vector2f(5, 0), position(loop.sound()));
    }

    @Test
    void theVolumeAndThePitchAreGivenAtAnyTime() {
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(loop().setVolume(0.5f).setPitch(2));
        world.add(entity);
        sounds.tick(TICK);
        assertEquals(0.5f, sounds.volume(0));
        assertEquals(2, sounds.pitch(0));
        loop.setVolume(0.25f).setPitch(1.5f);
        sounds.tick(TICK);
        assertEquals(0.25f, sounds.volume(0));
        assertEquals(1.5f, sounds.pitch(0));
        assertEquals(0.25f, loop.volume());
        assertEquals(1.5f, loop.pitch());
        assertThrows(IllegalArgumentException.class, () -> loop.setVolume(-1));
        assertThrows(IllegalArgumentException.class, () -> loop.setPitch(0));
        world.remove(entity);
        world.add(entity);
        assertEquals(0.25f, loop.sound().volume(), "kept");
    }

    // ---- The settings ----

    @Test
    void theSettingsAreCopiedAndHaveNoPlaceOfTheirOwn() {
        SoundSettings settings = new SoundSettings(LONG).node(PLAIN).loop();
        Entity entity = at(0, 0);
        SoundComponent loop = entity.add(new SoundComponent(settings));
        settings.volume(0);
        world.add(entity);
        assertEquals(1, loop.sound().volume());
        assertFalse(settings.isPlaced());
        assertThrows(IllegalArgumentException.class,
                () -> new SoundComponent(new SoundSettings(LONG).position(1, 2)));
        assertThrows(IllegalArgumentException.class, () -> new SoundComponent(new SoundSettings(LONG).pan(1)));
        assertThrows(IllegalArgumentException.class, () -> new SoundComponent(new SoundSettings(LONG).acrossScenes()));
    }

    @Test
    void theTicksOfTheSoundsOfTheEntitiesAllocateNothing() {
        for (int i = 0; i < 100; ++i) {
            Entity entity = new Walker("walker", 0.01f, 0).setBox(i % 10, 0, 1, 1);
            entity.add(loop());
            world.add(entity);
        }
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                world.update(TICK);
                sounds.tick(TICK);
            }
        }, 1000);
    }
}
