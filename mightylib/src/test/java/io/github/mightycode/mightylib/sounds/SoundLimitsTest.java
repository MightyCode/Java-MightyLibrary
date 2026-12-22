package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * How often a described sound is heard: as many at once as its description allows, the most important ones, whatever the
 * voices left.
 */
@ExtendWith(BareEngineExtension.class)
class SoundLimitsTest {
    private static final float TICK = 1f / 64;
    // The sound limited: "step", played by "long" (10 s)
    private static final String STEP = "step";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    private static String limits(String fields) {
        return "{\"variants\": [\"long\"], " + fields + "}";
    }

    private void open(String fields, int voices) throws IOException {
        describe(folder, STEP, limits(fields));
        bench = new SoundBench(folder, voices);
        service = bench.service;
    }

    @AfterEach
    void close() {
        bench.close();
    }

    private static SoundSettings step(float volume) {
        return settings(STEP).volume(volume);
    }

    private static int Heard(List<ISound> sounds) {
        int heard = 0;
        for (ISound sound : sounds) {
            if (sound.state() == ESoundState.PLAYING && !sound.isVirtual())
                ++heard;
        }
        return heard;
    }

    // ---- maxVoices ----

    @Test
    void noMoreVoicesThanTheDescriptionAllows() throws IOException {
        open("\"maxVoices\": 3", 8);
        List<ISound> steps = bench.play(10, step(1).loop());
        bench.tick(TICK);
        assertEquals(3, Heard(steps));
        assertEquals(3, service.getUsedVoices(), "the other voices are free");
        assertEquals(7, service.getVirtualSounds());
        assertEquals(0, service.getLimitedSounds(), "the looping ones come back");

        // The others are not touched
        List<ISound> others = bench.play(5, loop(0.1f));
        bench.tick(TICK);
        assertEquals(5, Heard(others));
        assertEquals(3, Heard(steps));
        assertEquals(0, service.getDroppedSounds());

        // A place freed is taken
        for (ISound sound : steps) {
            if (!sound.isVirtual()) {
                sound.stop();
                break;
            }
        }
        bench.tick(TICK);
        assertEquals(3, Heard(steps));
    }

    @Test
    void theShortSoundsBeyondTheLimitAreLeftOut() throws IOException {
        open("\"maxVoices\": 2", 8);
        SoundData data = bench.data(STEP);
        for (int i = 0; i < 5; ++i)
            service.playOnce(data, PLAIN, 0.5f);
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        assertEquals(3, service.getLimitedSounds());
        assertEquals(0, service.getDroppedSounds(), "the voices are not missing");
        assertEquals(3, service.spares.size(), "ended at once");

        // A louder one takes the place of one of them
        service.playOnce(data, PLAIN, 1);
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        assertEquals(4, service.getLimitedSounds());
        assertEquals(1.5f, bench.device.volumes[0] + bench.device.volumes[1]);

        // Given to the game, a short sound left out goes on in silence to its end
        ISound quiet = service.play(step(0.1f));
        bench.tick(TICK);
        assertTrue(quiet.isVirtual());
        assertEquals(5, service.getLimitedSounds());
        bench.tick(TICK);
        assertEquals(5, service.getLimitedSounds(), "counted once");
    }

    @Test
    void theNearestOnesAreHeardAmongAHundred() throws IOException {
        open("\"maxVoices\": 4", 32);
        List<ISound> torches = new ArrayList<>();
        for (int i = 0; i < 100; ++i)
            torches.add(service.play(step(1).loop().position(10 * i, 0).range(400)));
        service.getListener().setPosition(502, 0);
        bench.tick(TICK);
        assertEquals(4, service.getUsedVoices());
        for (int i = 0; i < 100; ++i)
            assertEquals(i < 49 || i > 52, torches.get(i).isVirtual(), "torch " + i);

        // Torch 48 is a little nearer than torch 52, then a little farther: neither takes the voice of the other
        int plays = bench.device.plays;
        for (int i = 0; i < 20; ++i) {
            service.getListener().setPosition(i % 2 == 0 ? 499 : 501, 0);
            bench.tick(TICK);
        }
        assertEquals(plays, bench.device.plays, "nobody changed");

        service.getListener().setPosition(202, 0);
        bench.tick(TICK);
        assertEquals(4, service.getUsedVoices());
        for (int i = 19; i <= 22; ++i)
            assertFalse(torches.get(i).isVirtual(), "torch " + i);
        assertEquals(List.of(), bench.problems);
    }

    @Test
    void thePriorityCountsBeforeTheVolume() throws IOException {
        open("\"maxVoices\": 1", 4);
        ISound loud = service.play(step(1).loop());
        ISound high = service.play(step(0.1f).loop().priority(ESoundPriority.HIGH));
        bench.tick(TICK);
        assertTrue(loud.isVirtual());
        assertFalse(high.isVirtual());
    }

    // ALWAYS is about the voices of the device
    @Test
    void aSoundAlwaysHeardKeepsWithinTheLimit() throws IOException {
        open("\"maxVoices\": 2, \"priority\": \"always\"", 4);
        List<ISound> steps = bench.play(3, step(1).loop());
        bench.tick(TICK);
        assertEquals(2, Heard(steps));
        assertEquals(List.of(), bench.problems);
    }

    @Test
    void theLimitHoldsWhenTheVoicesAreAllTaken() throws IOException {
        open("\"maxVoices\": 2", 3);
        List<ISound> others = bench.play(3, loop(0.5f));
        bench.tick(TICK);
        List<ISound> steps = bench.play(4, step(1).loop());
        bench.tick(TICK);
        assertEquals(2, Heard(steps));
        assertEquals(1, Heard(others));

        // Louder than the last of the others, but not than those of its name: this one goes on
        ISound step = service.play(step(0.8f).loop());
        ISound other = service.play(loop(0.7f));
        bench.tick(TICK);
        assertTrue(step.isVirtual());
        assertFalse(other.isVirtual(), "the one after it has its turn");
        assertEquals(2, Heard(steps));
    }

    // Left out by both: each one is counted for what stops it
    @Test
    void whatIsLeftOutIsCountedForItsReason() throws IOException {
        open("\"maxVoices\": 1", 2);
        service.play(loop(1));
        service.play(step(1).loop());
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        service.playOnce(bench.data(STEP), PLAIN, 0.5f);
        service.playOnce(bench.data(LONG), PLAIN, 0.5f);
        bench.tick(TICK);
        assertEquals(1, service.getLimitedSounds());
        assertEquals(1, service.getDroppedSounds());
    }

    @Test
    void aLimitLoweredByAReloadTakesTheVoicesOfTheWeakest() throws Exception {
        open("\"maxVoices\": 4", 8);
        List<ISound> steps = new ArrayList<>();
        for (float volume : new float[] { 0.4f, 1, 0.2f, 0.8f })
            steps.add(service.play(step(volume).loop()));
        ISound shortOne = service.play(step(0.1f));
        bench.tick(TICK);
        assertEquals(4, Heard(steps));
        assertTrue(shortOne.isVirtual());

        describe(folder, STEP, limits("\"maxVoices\": 2"));
        bench.reload(STEP);
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        assertFalse(steps.get(1).isVirtual());
        assertFalse(steps.get(3).isVirtual());

        // Without limit, they all come back
        describe(folder, STEP, "{\"variants\": [\"long\"]}");
        bench.reload(STEP);
        bench.tick(TICK);
        assertEquals(4, Heard(steps));
    }

    @Test
    void theLimitsAllocateNothing() throws IOException {
        open("\"maxVoices\": 2", 4);
        bench.play(100, step(0.5f).loop());
        SoundData data = bench.data(STEP);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                service.playOnce(data);
                service.playOnce(data);
                bench.tick(TICK);
            }
        }, 1000);
    }
}
