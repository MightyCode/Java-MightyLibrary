package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/** The gain of a node that changes little by little: its values, what replaces it, the pause of the game. */
@ExtendWith(BareEngineExtension.class)
class GainFadeTest {
    // The gains of the tree: global 0.7 > noise 0.7, music; full 1
    private static final String PARENT = "global";
    private static final String CHILD = "noise";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    @BeforeEach
    void open() throws IOException {
        bench = new SoundBench(folder, 2);
        service = bench.service;
    }

    @AfterEach
    void close() {
        bench.close();
    }

    private void assertGain(float expected, String node) {
        assertEquals(expected, service.getNodeGain(node), 1e-5f);
    }

    private float valueOf(String name) {
        return service.getGainNodes().stream().filter(node -> node.getKey().equals(name)).findAny().orElseThrow()
                .getValue();
    }

    @Test
    void theGainGoesInALineToItsValue() {
        service.play(loop(1));
        bench.tick(0.25f);
        assertTrue(service.changeGain(PLAIN, 0.5f, 1));
        assertGain(1, PLAIN);
        assertEquals(0.5f, valueOf(PLAIN), "where it goes");
        bench.tick(0.25f);
        assertGain(0.875f, PLAIN);
        assertEquals(0.875f, bench.device.volumes[0], 1e-5f, "heard in the same tick");
        bench.tick(0.25f);
        assertGain(0.75f, PLAIN);
        bench.tick(0.5f);
        assertGain(0.5f, PLAIN);
        bench.tick(0.25f);
        assertGain(0.5f, PLAIN);
        assertEquals(0.5f, bench.device.volumes[0], 1e-5f);
    }

    // The fade of the game goes on under the volume of the player, which changes on the way
    @Test
    void theVolumeOfThePlayerMultipliesTheFadeOfTheGame() {
        assertTrue(service.setNodeVolume(PLAIN, 0.5f));
        assertGain(0.5f, PLAIN);
        assertEquals(1, valueOf(PLAIN), "the gain of the game");
        assertTrue(service.changeGain(PLAIN, 0, 1));
        bench.tick(0.5f);
        assertGain(0.25f, PLAIN);

        assertTrue(service.setNodeVolume(PLAIN, 0.8f));
        assertGain(0.4f, PLAIN);
        bench.tick(0.25f);
        assertGain(0.2f, PLAIN);

        // Back up from the gain of the game, not from what is heard: the volume of the player is not lost
        assertTrue(service.changeGain(PLAIN, 1));
        assertGain(0.8f, PLAIN);
        assertEquals(0.8f, service.getNodeVolume(PLAIN));

        service.setNodeVolume(PARENT, 0.5f);
        assertGain(0.7f * 0.7f * 0.5f, CHILD);
        assertEquals(1, service.getNodeVolume(CHILD));
    }

    @Test
    void theVolumeOfThePlayerIsKeptFromZeroToOne() {
        assertTrue(service.setNodeVolume(PLAIN, 3));
        assertEquals(1, service.getNodeVolume(PLAIN));
        assertTrue(service.setNodeVolume(PLAIN, -1));
        assertEquals(0, service.getNodeVolume(PLAIN));
        assertFalse(service.setNodeVolume("absent", 0.5f));
        assertEquals(1, service.getNodeVolume("absent"));
        assertThrows(IllegalArgumentException.class, () -> service.setNodeVolume(PLAIN, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> service.setMasterVolume(Float.NaN));
        service.setMasterVolume(2);
        assertEquals(1, service.getMasterVolume());
    }

    @Test
    void anotherChangeStartsFromTheGainHeard() {
        service.changeGain(PLAIN, 0, 1);
        bench.tick(0.5f);
        assertTrue(service.changeGain(PLAIN, 1, 2), "back to where it was");
        assertGain(0.5f, PLAIN);
        bench.tick(1);
        assertGain(0.75f, PLAIN);

        assertTrue(service.changeGain(PLAIN, 0.2f));
        assertGain(0.2f, PLAIN);
        bench.tick(0.5f);
        assertGain(0.2f, PLAIN);

        // At once, to the value it was going to: the fade ends
        service.changeGain(PLAIN, 1, 1);
        bench.tick(0.25f);
        assertTrue(service.changeGain(PLAIN, 1));
        assertGain(1, PLAIN);
        assertFalse(service.changeGain(PLAIN, 1));
        assertFalse(service.changeGain(PLAIN, 1, 3), "nothing changes");
    }

    @Test
    void theDescendantsFollowAndFadeOnTheirOwn() {
        service.changeGain(PARENT, 0, 1);
        service.changeGain(CHILD, 0, 2);
        bench.tick(0.5f);
        assertGain(0.35f, PARENT);
        assertGain(0.35f * 0.525f, CHILD);
    }

    @Test
    void theFadeOfANodeThatFollowsTheGameWaitsWithIt() {
        service.setNodeFollowsGameTime(PARENT, true);
        service.changeGain(CHILD, 0, 1);
        service.changeGain(PLAIN, 0, 1);
        bench.tick(0.25f);
        bench.tick(true, 0.5f);
        assertGain(0.7f * 0.7f * 0.75f, CHILD);
        assertGain(0.25f, PLAIN);
        bench.tick(false, 0.5f);
        assertGain(0.7f * 0.7f * 0.25f, CHILD);
        assertGain(0, PLAIN);
    }

    @Test
    void aSoundPlayedOnceAsItsNodeLeavesTheSilenceIsHeard() {
        service.changeGain(PLAIN, 0);
        service.changeGain(PARENT, 0);
        service.playOnce(bench.data(SECOND), PLAIN, 1);
        bench.tick(0.1f);
        assertEquals(0, bench.device.plays);

        service.changeGain(PLAIN, 1, 1);
        service.playOnce(bench.data(SECOND), PLAIN, 1);
        service.changeGain(CHILD, 1, 1);
        service.playOnce(bench.data(SECOND), CHILD, 1);
        bench.tick(0.25f);
        assertEquals(1, bench.device.plays, "the other one is under a silent node");
        assertEquals(0.25f, bench.device.volumes[0], 1e-5f);
    }

    @Test
    void whatMeansNothingIsRefused() {
        assertFalse(service.changeGain("absent", 1, 1));
        for (float seconds : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> service.changeGain(PLAIN, 0, seconds), "" + seconds);
        assertThrows(IllegalArgumentException.class, () -> service.changeGain(PLAIN, Float.NaN, 1));
        assertGain(1, PLAIN);
        service.changeGain(PLAIN, -3, 1);
        bench.tick(1);
        assertGain(0, PLAIN);
    }

    @Test
    void aTickOfAFadeAllocatesNothing() {
        service.play(loop(1));
        service.changeGain(PLAIN, 0, 1e9f);
        bench.tick(0.1f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                bench.tick(1e-3f);
        }, 1000);
    }
}
