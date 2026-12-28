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
 * voices left; and a time between two starts, by the loudest of a tick.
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

    // Its voice was taken by the fallback, before there was a limit to count it for
    @Test
    void aDescriptionRepairedByAReloadKeepsItsLimit() throws Exception {
        open("\"maxVoices\": 0", 8);
        ISound first = service.play(step(1).loop());
        bench.tick(TICK);
        assertTrue(first.playsFallback());
        assertFalse(first.isVirtual());

        describe(folder, STEP, limits("\"maxVoices\": 1"));
        bench.reload(STEP);
        bench.tick(TICK);
        assertFalse(first.playsFallback());
        bench.play(3, step(0.5f).loop());
        bench.tick(TICK);
        assertEquals(1, service.getUsedVoices());
        assertFalse(first.isVirtual());
    }

    // ---- minInterval ----

    // Launched, then one tick of this duration
    private ISound launched(SoundSettings settings, float seconds) {
        ISound sound = service.play(settings);
        bench.tick(seconds);
        return sound;
    }

    @Test
    void aSoundLaunchedTooSoonEndsAtOnce() throws IOException {
        open("\"minInterval\": 0.5", 8);
        assertEquals(ESoundState.PLAYING, launched(step(1), 0.25f).state());
        ISound soon = launched(step(1), 0.25f);
        assertEquals(ESoundState.ENDED, soon.state());
        assertEquals(1, service.getLimitedSounds());
        assertEquals(1, service.getUsedVoices());
        assertEquals(1, service.getSounds().size());

        assertEquals(ESoundState.PLAYING, launched(step(1), 0.25f).state(), "0.5 s after the first one, to the tick");
        service.playOnce(bench.data(STEP));
        bench.tick(0.25f);
        assertEquals(2, service.getUsedVoices());
        assertEquals(2, service.getLimitedSounds());
        assertEquals(0, service.getDroppedSounds());

        // The other sounds are launched as often as wanted
        List<ISound> others = bench.play(3, settings(LONG));
        bench.tick(TICK);
        assertEquals(3, Heard(others));
    }

    @Test
    void theLoudestOfATickIsTheOneHeard() throws IOException {
        open("\"minInterval\": 0.5, \"range\": 50", 32);
        ISound far = service.play(step(1).position(40, 0));
        ISound near = service.play(step(1).position(5, 0));
        ISound farther = service.play(step(1).position(45, 0));
        for (int i = 0; i < 20; ++i)
            service.playOnce(bench.data(STEP), 30, 0);
        bench.tick(TICK);
        assertEquals(ESoundState.ENDED, far.state());
        assertEquals(ESoundState.PLAYING, near.state());
        assertEquals(ESoundState.ENDED, farther.state());
        assertEquals(1, service.getUsedVoices());
        assertEquals(22, service.getLimitedSounds());

        bench.tick(0.5f);
        ISound first = service.play(step(1));
        ISound second = service.play(step(1));
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, first.state(), "as loud, launched first");
        assertEquals(ESoundState.ENDED, second.state());
    }

    @Test
    void aSoundThatIsNotHeardNeitherWaitsNorCounts() throws IOException {
        open("\"minInterval\": 0.5, \"range\": 50", 8);
        ISound away = launched(step(1).loop().position(60, 0), TICK);
        assertEquals(ESoundState.PLAYING, away.state());
        ISound heard = launched(step(1), TICK);
        assertEquals(ESoundState.PLAYING, heard.state());
        ISound silent = launched(step(0).loop(), TICK);
        assertTrue(silent.isVirtual());
        assertEquals(0, service.getLimitedSounds());
        // Its start is over: it is heard as soon as it is near
        away.setPosition(0, 0);
        bench.tick(TICK);
        assertFalse(away.isVirtual());
    }

    @Test
    void theIntervalCountsFromTheRealStart() throws Exception {
        describe(folder, STEP, limits("\"minInterval\": 0.5"));
        bench = SoundBench.unloaded(folder, 8);
        service = bench.service;
        ISound waiting = launched(step(1), TICK);
        ISound second = launched(step(1), 1);
        assertEquals(ESoundState.WAITING, waiting.state());
        assertEquals(ESoundState.WAITING, second.state());
        bench.loadNow(STEP);
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, waiting.state(), "both start with this tick");
        assertEquals(ESoundState.ENDED, second.state());

        bench.tick(0.5f);
        ISound late = launched(step(1).delay(0.25f), TICK);
        ISound now = launched(step(1), TICK);
        assertEquals(ESoundState.PLAYING, now.state(), "the late one has not started");
        bench.tick(0.25f);
        assertEquals(ESoundState.ENDED, late.state());
    }

    @Test
    void whatTheGamePlaysAgainAlwaysStartsAndCounts() throws IOException {
        open("\"minInterval\": 0.5", 8);
        ISound held = launched(step(1), TICK);
        held.restart();
        ISound refused = service.play(step(1));
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, held.state());
        assertEquals(ESoundState.ENDED, refused.state());
        held.stop();
        held.play();
        bench.tick(0.25f);
        assertEquals(ESoundState.PLAYING, held.state());
        bench.tick(0.25f);
        assertEquals(ESoundState.ENDED, launched(step(1), 0.125f).state(), "0.375 s after it was played again");
        assertEquals(ESoundState.PLAYING, launched(step(1), 0.125f).state());

        // Refused, then played again by the game
        refused.play();
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, refused.state());
    }

    // Regression: of the torches of a room, launched in one tick, the loudest one only went on
    @Test
    void theLoopsLaunchedTogetherAllGoOn() throws IOException {
        open("\"minInterval\": 0.5, \"range\": 50", 8);
        List<ISound> torches = new ArrayList<>();
        for (int i = 0; i < 3; ++i)
            torches.add(service.play(step(1).loop().position(10 * i, 0)));
        ISound shortOne = service.play(step(1));
        // Made a loop once launched
        ISound changed = service.play(step(1));
        changed.setLoop(true);
        bench.tick(TICK);
        assertEquals(3, Heard(torches));
        assertEquals(ESoundState.PLAYING, changed.state());
        assertEquals(ESoundState.ENDED, shortOne.state(), "the loops count for the short sounds");
        assertEquals(1, service.getLimitedSounds());

        assertEquals(ESoundState.PLAYING, launched(step(1).loop(), TICK).state(), "too soon for a short sound");
        assertEquals(5, service.getUsedVoices());
    }

    // The variants of loops are drawn as those of the other sounds
    @Test
    void theVariantsOfLoopsNeverFollowThemselves() throws IOException {
        describe(folder, STEP, "{\"variants\": [\"short\", \"second\"], \"minInterval\": 0.1}");
        bench = new SoundBench(folder, 32);
        service = bench.service;
        List<ISound> loops = bench.play(10, step(1).loop());
        bench.tick(TICK);
        for (int i = 1; i < loops.size(); ++i)
            assertNotEquals(loops.get(i - 1).variant(), loops.get(i).variant());
    }

    @Test
    void thePauseOfTheGameDoesNotStopTheInterval() throws IOException {
        open("\"minInterval\": 0.5, \"node\": \"noise\"", 8);
        service.setNodeFollowsGameTime("noise", true);
        ISound sound = launched(new SoundSettings(STEP), TICK);
        bench.tick(true, 0.5f);
        assertEquals(ESoundState.PAUSED, sound.state());
        bench.tick(false, TICK);
        assertEquals(ESoundState.PLAYING, launched(new SoundSettings(STEP), TICK).state());
    }

    // The last variant is the last one heard: those held back do not count
    @Test
    void theVariantsHeardNeverFollowThemselves() throws IOException {
        describe(folder, STEP, "{\"variants\": [\"short\", \"second\"], \"minInterval\": 0.1}");
        bench = new SoundBench(folder, 32);
        service = bench.service;
        String last = null;
        for (int tick = 0; tick < 50; ++tick) {
            List<ISound> hits = new ArrayList<>();
            for (int i = 0; i < 5; ++i)
                hits.add(service.play(step(0.1f + 0.1f * ((tick + i) % 5))));
            bench.tick(0.125f);
            assertEquals(1, Heard(hits));
            for (ISound hit : hits) {
                if (hit.state() == ESoundState.PLAYING) {
                    assertNotEquals(last, hit.variant());
                    last = hit.variant();
                }
            }
        }
    }

    // ---- Both ----

    @Test
    void theLimitsAllocateNothing() throws IOException {
        open("\"maxVoices\": 2, \"minInterval\": 0.05", 4);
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
