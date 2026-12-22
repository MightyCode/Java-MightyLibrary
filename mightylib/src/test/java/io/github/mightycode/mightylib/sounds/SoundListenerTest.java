package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The placed sounds and the listener of each scene: volume and side at each tick, range, defaults taken from the view, on
 * the device without output. Without camera, the view is 100 units wide and the listener at the origin.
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

    @Test
    void theTicksOfPlacedSoundsAllocateNothing() {
        Camera2D camera = bench.camera("scene", 0, 0);
        for (int i = 0; i < 200; ++i)
            service.play(loop(0.5f).position(i % 40 - 20, i % 7).falloff(ISoundFalloff.QUADRATIC));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                service.getListener().setPosition(i % 10, 0);
                bench.tick(TICK);
                service.getListener().followCamera();
                bench.tick(TICK);
            }
        }, 1000);
        assertEquals(30, camera.getViewWidth());
    }
}
