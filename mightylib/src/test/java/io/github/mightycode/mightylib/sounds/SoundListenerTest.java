package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The placed sounds and the listener of each scene: volume and side at each tick, range, targets, defaults taken from
 * the view, end of the scene, on the device without output. Without camera, the view is 100 units wide and the listener
 * at the origin.
 */
@ExtendWith(BareEngineExtension.class)
class SoundListenerTest {
    private static final float TICK = 1f / 64;
    private static final float EPSILON = 1e-5f;

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    @BeforeEach
    void open() throws IOException {
        bench = new SoundBench(folder, 4);
        service = bench.service;
        // The sides are read as they are computed
        service.setPanStrength(1);
    }

    @AfterEach
    void close() {
        bench.close();
        assertEquals(List.of(), bench.problems);
    }

    private static SoundSettings at(float x, float y) {
        return loop(1).position(x, y).range(10).panWidth(5);
    }

    private static Vector2f position(ISound sound) {
        return sound.position(new Vector2f());
    }

    private static Vector2f position(ISoundListener listener) {
        return listener.position(new Vector2f());
    }

    // ---- Volume and side ----

    @Test
    void aPlacedSoundIsHeardFromTheListener() {
        ISound sound = service.play(at(3, 4));
        assertEquals(0.5f, sound.finalVolume(), EPSILON, "placed from its launch on");
        bench.tick(TICK);
        assertEquals(5, sound.distance(), EPSILON);
        assertEquals(0.5f, sound.distanceVolume(), EPSILON);
        assertEquals(0.5f, bench.device.volumes[0], EPSILON);
        assertEquals(0.6f, sound.pan(), EPSILON);
        assertEquals(0.6f, bench.device.pans[0], EPSILON);
        assertTrue(bench.device.placed[0]);
        assertEquals(new Vector2f(3, 4), sound.position(new Vector2f()));

        service.getListener().setPosition(6, 4);
        bench.tick(TICK);
        assertEquals(0.7f, bench.device.volumes[0], EPSILON);
        assertEquals(-0.6f, bench.device.pans[0], EPSILON);
    }

    @Test
    void aSoundWithoutPositionIsHeardEverywhere() {
        service.getListener().setPosition(1e6f, -1e6f);
        ISound sound = service.play(loop(0.5f));
        bench.tick(TICK);
        assertFalse(sound.isPlaced());
        assertEquals(0.5f, bench.device.volumes[0]);
        assertEquals(0, bench.device.pans[0]);
        assertFalse(bench.device.placed[0]);
        assertEquals(1, sound.distanceVolume());

        sound.setPosition(1e6f, -1e6f + 5).setRange(10);
        bench.tick(TICK);
        assertTrue(sound.isPlaced());
        assertTrue(bench.device.placed[0]);
        assertEquals(0.25f, bench.device.volumes[0], 0.01f);
    }

    @Test
    void theStrengthOfThePanCountsForEverySound() {
        assertEquals(ISoundService.DEFAULT_PAN_STRENGTH, new SoundService(bench.resources, null,
                new RecordingSoundDevice(), 1).getPanStrength());
        ISound sound = service.play(at(5, 0));
        service.setPanStrength(0.5f);
        bench.tick(TICK);
        assertEquals(0.5f, bench.device.pans[0], EPSILON);
        service.setPanStrength(0);
        bench.tick(TICK);
        assertEquals(0, sound.pan());
        for (float bad : new float[]{-0.1f, 1.1f, Float.NaN})
            assertThrows(IllegalArgumentException.class, () -> service.setPanStrength(bad));
        assertEquals(0, service.getPanStrength());
    }

    @Test
    void inMonoEverySoundIsInTheMiddleOfItsVoice() {
        ISound placed = service.play(at(5, 0));
        ISound recorded = service.play(loop(1));
        bench.tick(TICK);
        int voiceOfPlaced = ((PlayedSound) placed).voice;
        int voiceOfRecorded = ((PlayedSound) recorded).voice;
        assertFalse(service.isMono());
        assertEquals(1, bench.device.pans[voiceOfPlaced], EPSILON);
        assertFalse(bench.device.placed[voiceOfRecorded], "as recorded");

        service.setMono(true);
        ISound launchedAfter = service.play(loop(1));
        bench.tick(TICK);
        for (int voice = 0; voice < 3; ++voice) {
            assertTrue(bench.device.placed[voice], "mixed by the device: voice " + voice);
            assertEquals(0, bench.device.pans[voice]);
        }
        assertEquals(1, placed.pan(), EPSILON, "its side is still known");
        assertEquals(0.5f, placed.distanceVolume(), EPSILON, "and its distance heard");
        assertFalse(recorded.isPlaced());
        assertFalse(launchedAfter.isPlaced());
        int changes = bench.device.changes;
        bench.tick(TICK);
        assertEquals(changes, bench.device.changes, "told once");

        service.setMono(false);
        bench.tick(TICK);
        assertEquals(1, bench.device.pans[voiceOfPlaced], EPSILON);
        assertFalse(bench.device.placed[voiceOfRecorded]);
        assertFalse(bench.device.placed[((PlayedSound) launchedAfter).voice]);
    }

    // ---- A side given by the game ----

    @Test
    void aGivenSideNeedsNoPlaceAndNoListener() {
        service.getListener().setPosition(1e6f, -1e6f);
        ISound sound = service.play(loop(0.5f).pan(-0.7f));
        bench.tick(TICK);
        assertFalse(sound.isPlaced());
        assertEquals(-0.7f, sound.pan());
        assertEquals(-0.7f, bench.device.pans[0]);
        assertTrue(bench.device.placed[0], "as one point, a stereo file too");
        assertEquals(0.5f, bench.device.volumes[0], "its whole volume");

        sound.setPan(1);
        service.setPanStrength(0.5f);
        bench.tick(TICK);
        assertEquals(0.5f, sound.pan(), "the setting of the player counts");
        assertEquals(0.5f, bench.device.pans[0]);

        sound.setPan(0);
        bench.tick(TICK);
        assertEquals(0, bench.device.pans[0]);
        assertTrue(bench.device.placed[0], "still one point: nothing jumps when the side crosses the middle");
        assertThrows(IllegalArgumentException.class, () -> sound.setPan(1.1f));
    }

    @Test
    void aSideAndAPlaceReplaceEachOther() {
        ISound sound = service.play(at(3, 4));
        bench.tick(TICK);
        sound.setPan(-0.5f);
        assertFalse(sound.isPlaced());
        assertEquals(new Vector2f(), position(sound));
        bench.tick(TICK);
        assertEquals(-0.5f, bench.device.pans[0]);
        assertEquals(1, bench.device.volumes[0], "no distance any more");
        assertEquals(0, sound.distance());

        sound.follow(out -> out.set(3, 4));
        bench.tick(TICK);
        assertTrue(sound.isPlaced());
        assertEquals(0.6f, bench.device.pans[0], EPSILON);
        assertEquals(0.5f, bench.device.volumes[0], EPSILON);

        sound.setPan(0.2f);
        assertNull(sound.target());
        sound.setPosition(-3, 4);
        bench.tick(TICK);
        assertEquals(-0.6f, bench.device.pans[0], EPSILON);
    }

    @Test
    void aSideGivenWhileItFadesIsHeardOnceThePlayGoesOn() {
        ISound sound = service.play(at(3, 4));
        bench.tick(TICK);
        sound.stop(1);
        sound.setPan(-1);
        bench.tick(TICK);
        assertEquals(0.6f, sound.pan(), EPSILON);
        assertEquals(0.5f, sound.distanceVolume(), EPSILON);
        sound.play();
        bench.tick(TICK);
        assertEquals(-1, sound.pan());
        assertEquals(1, sound.distanceVolume());
    }

    @Test
    void aSoundPlayedOnceIsHeardOnItsSideAndLeavesNothingToTheNextOne() {
        SoundData data = bench.data(LONG);
        service.playOnce(data, PLAIN, 0.5f, 1, 0.3f);
        bench.tick(TICK);
        assertEquals(0.3f, bench.device.pans[0]);
        assertTrue(bench.device.placed[0]);
        assertEquals(0.5f, bench.device.volumes[0]);
        assertThrows(IllegalArgumentException.class, () -> service.playOnce(data, null, 1, 1, Float.NaN));

        // The record of the first one serves again
        service.stopSoundsOf("scene");
        bench.tick(TICK);
        service.playOnce(data);
        bench.tick(TICK);
        assertEquals(0, bench.device.pans[0]);
        assertFalse(bench.device.placed[0]);
    }

    @Test
    void aSideStaysAcrossScenesAndWhenItIsPlayedAgain() {
        ISound across = service.play(loop(1).pan(-0.4f).acrossScenes());
        ISound ended = service.play(loop(1).pan(0.4f));
        bench.tick(TICK);
        service.stopSoundsOf("scene");
        bench.tick(TICK);
        assertEquals(-0.4f, across.pan());
        assertEquals(ESoundState.ENDED, ended.state());
        ended.play();
        assertEquals(0.4f, ended.pan(), "from its launch on");
        across.stop();
    }

    // ---- The voices ----

    @Test
    void aNearSoundKeepsItsVoiceBeforeADistantOne() {
        List<ISound> near = bench.play(4, at(1, 0));
        bench.tick(TICK);
        // As loud, and newer: only the distance decides
        List<ISound> far = bench.play(4, at(9, 0));
        bench.tick(TICK);
        for (ISound sound : near)
            assertFalse(sound.isVirtual());
        for (ISound sound : far)
            assertTrue(sound.isVirtual());

        service.getListener().setPosition(10, 0);
        bench.tick(TICK);
        for (ISound sound : far)
            assertFalse(sound.isVirtual());
    }

    @Test
    void aSoundOutOfItsRangeIsVirtualAndComesBackAtItsPosition() {
        ISound sound = service.play(at(5, 0));
        bench.tick(TICK);
        bench.tick(1);
        service.getListener().setPosition(-5, 0);
        bench.tick(1);
        assertTrue(sound.isVirtual());
        assertEquals(0, sound.finalVolume());
        assertEquals(0, service.getUsedVoices());
        bench.tick(1);
        service.getListener().setPosition(0, 0);
        bench.tick(1);
        assertFalse(sound.isVirtual());
        assertEquals(4, sound.playedSeconds(), EPSILON);
        assertEquals(4, bench.device.playedSeconds(0), EPSILON);
        assertEquals(0, service.getDroppedSounds());
    }

    // ---- The listener of each scene ----

    @Test
    void eachSceneHasItsListener() {
        bench.camera("scene", 0, 0);
        bench.camera("other", 100, 0);
        ISoundListener first = service.getListener();
        ISound here = service.play(at(5, 0));
        bench.owner = "other";
        ISound there = service.play(at(95, 0));
        ISoundListener second = service.getListener();
        assertNotSame(first, second);
        assertSame(second, service.getListener());
        bench.tick(TICK);
        assertEquals(1, here.pan(), EPSILON);
        assertEquals(-1, there.pan(), EPSILON);

        second.setPosition(95, 0);
        bench.tick(TICK);
        assertEquals(1, there.finalVolume(), EPSILON);
        assertEquals(0.5f, here.finalVolume(), EPSILON, "the one of its scene did not move");
    }

    @Test
    void theListenerIsAtTheCenterOfTheCameraUntilTheGameMovesIt() {
        Camera2D camera = bench.camera("scene", 40, 20);
        ISoundListener listener = service.getListener();
        assertTrue(listener.isOnCamera());
        assertEquals(new Vector2f(40, 20), position(listener));
        camera.setViewCenter(50, 30);
        bench.tick(TICK);
        assertEquals(new Vector2f(50, 30), position(listener));

        listener.setPosition(1, 2);
        assertFalse(listener.isOnCamera());
        camera.setViewCenter(60, 40);
        bench.tick(TICK);
        assertEquals(new Vector2f(1, 2), position(listener));
        assertThrows(IllegalArgumentException.class, () -> listener.setPosition(Float.NaN, 0));

        listener.followCamera();
        // Its scene shows no camera any more: the last known point
        bench.tick(TICK);
        bench.cameras.clear();
        bench.tick(TICK);
        assertEquals(new Vector2f(60, 40), position(listener));
    }

    // The side is the one of the screen: turned by a quarter, what is above in the world is seen on a side
    @Test
    void theSideFollowsTheRotationOfTheCamera() {
        Camera2D camera = bench.camera("scene", 40, 20);
        ISoundListener listener = service.getListener().setPosition(0, 0);
        ISound right = service.play(at(4, 0));
        ISound below = service.play(at(0, 4));
        ISound wide = service.play(at(8, 4).size(10, 2));
        float[][] sides = {{0, 0.8f, 0, 0.6f}, {(float) Math.PI / 2, 0, -0.8f, -0.6f},
                {(float) Math.PI, -0.8f, 0, -0.6f}, {(float) -Math.PI / 6, 0.8f * (float) Math.cos(Math.PI / 6), 0.4f,
                0.6f * (float) Math.cos(Math.PI / 6) + 0.3f}};
        Vector2f center = new Vector2f();
        Vector2f onScreen = new Vector2f();
        for (float[] expected : sides) {
            camera.setRotation(expected[0]);
            bench.tick(TICK);
            assertEquals(expected[1], right.pan(), EPSILON);
            assertEquals(expected[2], below.pan(), EPSILON);
            assertEquals(expected[3], wide.pan(), EPSILON, "from its nearest point");
            assertEquals(4, below.distance(), EPSILON, "the distance does not turn");
            // As the camera draws them
            camera.worldToScreen(0, 0, center);
            camera.worldToScreen(4, 0, onScreen);
            assertEquals(Math.signum(Math.round(onScreen.x - center.x)), Math.signum(Math.round(right.pan() * 100)));
            camera.worldToScreen(0, 4, onScreen);
            assertEquals(Math.signum(Math.round(onScreen.x - center.x)), Math.signum(Math.round(below.pan() * 100)));
        }

        // The point of the world shown in the middle of the screen
        listener.followCamera();
        bench.tick(TICK);
        assertTrue(position(listener).distance(camera.screenToWorld(240, 135, center)) < 1e-3f, position(listener)
                + " and not " + center);
    }

    @Test
    void theListenerOfAnEndedSceneIsForgotten() {
        ISoundListener listener = service.getListener().setPosition(3, 0);
        service.stopSoundsOf("scene");
        assertNotSame(listener, service.getListener());
        assertEquals(new Vector2f(), position(service.getListener()));
        assertNull(((SoundListener) listener).owner);
        listener.setPosition(4, 0);
    }

    @Test
    void theDefaultRangeAndPanWidthAreThoseOfTheViewWithoutItsZoom() {
        Camera2D camera = bench.camera("scene", 0, 0);
        ISound sound = service.play(loop(1).position(7.5f, 0));
        bench.tick(TICK);
        assertEquals(30, sound.range(), EPSILON);
        assertEquals(0.75f, sound.distanceVolume(), EPSILON);
        assertEquals(0.5f, sound.pan(), EPSILON);

        camera.setZoomLevel(2);
        camera.setViewCenter(0, 0);
        bench.tick(TICK);
        assertEquals(0.75f, sound.distanceVolume(), EPSILON);
        assertEquals(0.5f, sound.pan(), EPSILON);

        // Without camera, the size given by the engine
        bench.owner = "other";
        assertEquals(VIEW_WIDTH, service.play(loop(1).position(0, 0)).range());
    }

    // ---- Targets ----

    @Test
    void aSoundFollowsItsTargetFromItsLaunchOn() {
        Vector2f point = new Vector2f(5, 0);
        ISound sound = service.play(at(0, 0).follow(out -> out.set(point)));
        assertEquals(point, position(sound), "not a tick at the origin");
        assertEquals(0.5f, sound.finalVolume(), EPSILON);
        point.set(-2, 0);
        // The time of the game is paused: the target still leads
        bench.tick(true, TICK);
        assertEquals(point, position(sound));
        assertEquals(0.8f, bench.device.volumes[0], EPSILON);

        sound.setPosition(1, 0);
        bench.tick(TICK);
        point.set(9, 0);
        bench.tick(TICK);
        assertEquals(new Vector2f(1, 0), position(sound));
        sound.follow(out -> out.set(point));
        bench.tick(TICK);
        assertEquals(point, position(sound));
        assertThrows(NullPointerException.class, () -> sound.follow(null));

        // Played again: it still follows
        sound.stop();
        point.set(3, 0);
        sound.play();
        assertEquals(point, position(sound));
    }

    @Test
    void aTargetThatGivesNoNumberLeavesTheSoundWhereItIs() {
        Vector2f point = new Vector2f(4, 0);
        ISound sound = service.play(at(0, 0).follow(out -> out.set(point)));
        service.getListener().follow(out -> out.set(point));
        bench.tick(TICK);
        point.set(Float.NaN, 0);
        bench.tick(TICK);
        bench.tick(TICK);
        assertEquals(new Vector2f(4, 0), position(sound));
        assertEquals(new Vector2f(4, 0), position(service.getListener()));
        assertEquals(1, sound.finalVolume(), EPSILON);
        assertEquals(2, bench.problems.size(), "one WARNING for the sound, one for the listener");
        bench.problems.clear();
    }

    @Test
    void aJumpOfTheListenerIsHeardAtTheNextTick() {
        Vector2f player = new Vector2f(5, 0);
        ISoundListener listener = service.getListener().follow(out -> out.set(player));
        assertNotNull(listener.target());
        assertFalse(listener.isOnCamera());
        ISound sound = service.play(at(5, 0));
        bench.tick(TICK);
        assertEquals(1, bench.device.volumes[0], EPSILON);
        listener.follow(out -> out.set(0, 0));
        bench.tick(TICK);
        assertEquals(0.5f, bench.device.volumes[0], EPSILON);
        assertEquals(1, sound.pan(), EPSILON);
        listener.setPosition(10, 0);
        assertNull(listener.target());
        bench.tick(TICK);
        assertEquals(-1, sound.pan(), EPSILON);
        assertThrows(NullPointerException.class, () -> listener.follow(null));
    }

    // ---- Sounds played once ----

    @Test
    void aSoundPlayedOnceIsHeardFromItsPoint() {
        SoundData sound = bench.data(SECOND);
        service.playOnce(sound, PLAIN, 1, 1, 25, 0);
        bench.tick(TICK);
        // The view: 100 units
        assertEquals(0.75f, bench.device.volumes[0], EPSILON);
        assertEquals(0.5f, bench.device.pans[0], EPSILON);
        service.getListener().setPosition(25, 0);
        bench.tick(TICK);
        assertEquals(1, bench.device.volumes[0], EPSILON);
        assertThrows(IllegalArgumentException.class, () -> service.playOnce(sound, PLAIN, 1, 1, Float.NaN, 0));

        // Out of range: ignored, even when it could come back
        service.playOnce(sound, PLAIN, 1, 1, 125, 0);
        service.getListener().setPosition(125, 0);
        bench.tick(TICK);
        assertEquals(0, service.getUsedVoices());
        assertEquals(1, service.getVirtualSounds(), "the first one only");
        // The listener moved since the last tick: in range now
        service.playOnce(sound, PLAIN, 1, 1, 200, 0);
        bench.tick(TICK);
        assertEquals(1, service.getUsedVoices());
    }

    @Test
    void theRecordOfAPlacedSoundServesForAnyOther() {
        SoundData sound = bench.data(SHORT);
        service.playOnce(sound, PLAIN, 1, 1.5f, 25, 0);
        bench.tick(TICK);
        assertEquals(1.5f, bench.device.pitches[0]);
        bench.tick(1);
        assertEquals(1, service.spares.size());
        PlayedSound record = service.spares.get(0);
        assertNull(record.listener);
        assertNull(record.owner);
        assertNull(record.target);
        assertNull(record.data);
        assertNull(record.source);
        assertSame(ISoundFalloff.LINEAR, record.falloff());

        service.playOnce(sound, PLAIN, 1);
        assertEquals(0, service.spares.size(), "the same record");
        bench.tick(TICK);
        assertEquals(1, bench.device.volumes[0]);
        assertFalse(bench.device.placed[0]);
        assertEquals(0, bench.device.pans[0]);
        assertEquals(1, bench.device.pitches[0]);
    }

    @Test
    void aSoundPlayedOnceHasItsPitch() {
        SoundData sound = bench.data(SECOND);
        service.playOnce(sound, PLAIN, 0.5f, 2);
        bench.tick(TICK);
        assertEquals(2, bench.device.pitches[0]);
        assertEquals(0.5f, bench.device.volumes[0]);
        assertFalse(bench.device.placed[0]);
        bench.tick(0.5f);
        assertEquals(0, service.getUsedVoices(), "twice as fast");
        for (float bad : new float[]{0, -1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> service.playOnce(sound, PLAIN, 1, bad));
            assertThrows(IllegalArgumentException.class, () -> service.playOnce(sound, PLAIN, 1, bad, 0, 0));
        }
    }

    // ---- Sounds that have an extent ----

    @Test
    void aSoundWithASizeIsHeardFromItsNearestPoint() {
        // A river 40 units wide
        ISound river = service.play(at(30, 0).size(40, 6));
        bench.tick(TICK);
        assertEquals(10, river.distance(), EPSILON);
        assertTrue(river.isVirtual(), "its range starts from its edge");

        service.getListener().setPosition(5, 0);
        bench.tick(TICK);
        assertEquals(0.5f, bench.device.volumes[0], EPSILON);
        assertEquals(1, river.pan(), EPSILON);

        // Inside: whole, in the middle, wherever
        for (float x : new float[]{10, 15, 30, 49}) {
            service.getListener().setPosition(x, 2);
            bench.tick(TICK);
            assertEquals(1, river.finalVolume());
            assertEquals(0, river.pan());
        }
        service.getListener().setPosition(15, 8);
        bench.tick(TICK);
        assertEquals(0.5f, river.finalVolume(), EPSILON);
        assertEquals(0, river.pan(), "above it");
        assertEquals(1, service.getUsedVoices());

        river.setSize(0, 0);
        assertEquals(0, river.width());
        bench.tick(TICK);
        assertEquals(17, river.distance(), EPSILON);
        assertThrows(IllegalArgumentException.class, () -> river.setSize(-1, 0));
    }

    // ---- Fade out ----

    @Test
    void aFadingSoundKeepsThePlaceItWasHeardAt() {
        Vector2f point = new Vector2f(3, 0);
        ISound sound = service.play(at(0, 0).follow(out -> out.set(point)));
        bench.tick(TICK);
        sound.stop(1);
        // Another room, and what it follows is gone
        service.getListener().setPosition(1000, 0);
        point.set(Float.NaN, 0);
        bench.tick(0.25f);
        assertEquals(0.7f * 0.75f, bench.device.volumes[0], EPSILON);
        assertEquals(0.6f, bench.device.pans[0], EPSILON);
        assertEquals(new Vector2f(3, 0), position(sound));
        // The setting of the player still counts
        service.setPanStrength(0.5f);
        bench.tick(0.25f);
        assertEquals(0.3f, bench.device.pans[0], EPSILON);

        // Played again: heard from where the listener is
        point.set(3, 0);
        sound.play();
        bench.tick(TICK);
        assertTrue(sound.isVirtual());
    }

    // It was heard everywhere: no view was read for it yet
    @Test
    void aSoundPlacedWhileItFadesStaysInTheMiddle() {
        ISound sound = service.play(loop(1));
        bench.tick(TICK);
        sound.stop(1);
        sound.setPosition(3, 4);
        bench.tick(TICK);
        assertEquals(0, sound.pan());
        assertEquals(0, bench.device.pans[0]);
        assertEquals(1, sound.distanceVolume());
    }

    // ---- The end of the scene ----

    @Test
    void aSoundPlayedAgainByAnotherSceneNoLongerFollowsTheTargetOfItsScene() {
        Vector2f point = new Vector2f(3, 0);
        ISound sound = service.play(at(0, 0).follow(out -> out.set(point)));
        assertNotNull(sound.target());
        bench.tick(TICK);
        service.stopSoundsOf("scene");
        assertEquals(ESoundState.ENDED, sound.state());
        assertNull(sound.target());

        bench.owner = "other";
        point.set(9, 0);
        sound.restart();
        bench.tick(TICK);
        assertEquals(new Vector2f(3, 0), position(sound), "at its last position");
        assertEquals(0.7f, sound.finalVolume(), EPSILON);
    }

    @Test
    void aSoundAcrossScenesStaysAsHeardWhenItsSceneEnds() {
        Vector2f point = new Vector2f(3, 0);
        ISound sound = service.play(at(0, 0).follow(out -> out.set(point)).acrossScenes());
        ISound everywhere = service.play(loop(1).acrossScenes());
        bench.tick(TICK);
        service.stopSoundsOf("scene");
        PlayedSound record = (PlayedSound) sound;
        assertNull(record.target);
        assertNull(record.listener);
        assertNull(record.owner);
        assertNull(((PlayedSound) everywhere).owner);

        bench.owner = "other";
        service.getListener().setPosition(1000, 0);
        point.set(9, 0);
        bench.tick(TICK);
        assertEquals(0.7f, sound.finalVolume(), EPSILON);
        assertEquals(0.6f, sound.pan(), EPSILON);
        // The setting of the player
        service.setPanStrength(0.5f);
        bench.tick(TICK);
        assertEquals(0.3f, sound.pan(), EPSILON);
        service.setPanStrength(1);

        // Placed again: in the current scene, whose end leaves it again
        sound.setPosition(1005, 0);
        bench.tick(TICK);
        assertEquals(0.5f, sound.finalVolume(), EPSILON);
        assertEquals(1, sound.pan(), EPSILON);
        service.stopSoundsOf("other");
        assertNull(record.listener);
        bench.tick(TICK);
        assertEquals(0.5f, sound.finalVolume(), EPSILON);

        bench.owner = "third";
        sound.restart();
        bench.tick(TICK);
        assertTrue(sound.isVirtual(), "far from the listener of the third scene");
        sound.stop();
        everywhere.stop();
    }

    // Placed for the first time by the unload of its scene, after its last tick
    @Test
    void aSoundPlacedWhenItsSceneEndsKeepsThisPlace() {
        ISound sound = service.play(loop(1).acrossScenes());
        bench.tick(TICK);
        sound.setPosition(25, 0);
        service.stopSoundsOf("scene");
        bench.tick(TICK);
        assertEquals(0.75f, sound.finalVolume(), EPSILON);
        assertEquals(0.5f, sound.pan(), EPSILON);
        sound.stop();
    }

    @Test
    void anEndedSoundLetsItsListenerGo() {
        ISound sound = service.play(at(1, 0));
        bench.tick(TICK);
        sound.stop();
        assertNull(((PlayedSound) sound).listener);
        sound.setPosition(2, 0);
        assertNull(((PlayedSound) sound).listener, "placed at its next launch");
        sound.play();
        assertEquals(0.8f, sound.finalVolume(), EPSILON);
    }

    // ---- Debug drawing ----

    private static DebugDraw2D drawing() {
        return DebugAccess.debugDraw2D().create(new DebugDraws(true), (IView) Proxy.newProxyInstance(
                IView.class.getClassLoader(), new Class<?>[]{IView.class}, (view, method, args) -> null), "View");
    }

    @Test
    void theSoundsOfTheCurrentSceneAreDrawnOnceAskedFor() {
        service.setDebugDrawEnabled(true);
        DebugDraw2D nothing = drawing();
        service.debugDraw(nothing);
        assertEquals(0, nothing.size(), "no listener yet, and none made");

        service.play(at(1, 0));
        service.play(at(100, 0).fullVolumeRadius(2));
        service.play(at(0, 0).size(4, 2).fullVolumeRadius(1));
        service.play(loop(1));
        service.playOnce(bench.data(SECOND), PLAIN, 1, 1, 3, 0);
        bench.tick(TICK);
        DebugDraw2D draw = drawing();
        service.debugDraw(draw);
        // The listener; the point, the range and the name of four sounds; two radii; one box
        assertEquals(1 + 4 * 3 + 2 + 1, draw.size());

        bench.owner = "other";
        DebugDraw2D other = drawing();
        service.getListener();
        service.debugDraw(other);
        assertEquals(1, other.size(), "its listener only");

        service.setDebugDrawEnabled(false);
        DebugDraw2D off = drawing();
        service.debugDraw(off);
        assertEquals(0, off.size());
        service.debugDraw(null);
    }

    // ---- Allocations ----

    @Test
    void theTicksOfPlacedSoundsAllocateNothing() {
        Camera2D camera = bench.camera("scene", 0, 0);
        for (int i = 0; i < 200; ++i)
            service.play(loop(0.5f).position(i % 40 - 20, i % 7).size(i % 3, 1).falloff(ISoundFalloff.QUADRATIC));
        Vector2f point = new Vector2f(3, 4);
        ITarget2D target = out -> out.set(point);
        for (int i = 0; i < 50; ++i)
            service.play(loop(0.5f).follow(target));
        SoundData shot = bench.data(SHORT);
        ISound faded = service.play(loop(1));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                service.getListener().setPosition(i % 10, 0);
                bench.tick(TICK);
                service.getListener().followCamera();
                service.playOnce(shot, "noise", 1, 1, 2, 3);
                faded.stop(1);
                bench.tick(TICK);
                faded.play();
            }
        }, 1000);
        assertEquals(30, camera.getViewWidth());
    }
}
