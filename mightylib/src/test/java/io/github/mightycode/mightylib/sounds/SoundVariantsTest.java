package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A sound drawn from several others: its variant, its volume and its pitch at each launch, the values its description
 * gives to a launch that says nothing, and what a reload changes of it while it plays.
 */
@ExtendWith(BareEngineExtension.class)
class SoundVariantsTest {
    private static final float TICK = 1f / 64;
    // "step", from two sounds: each launch draws the other one
    private static final String TWO = "{\"variants\": [\"second\", \"long\"]}";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    private void open(String description, int voices) throws IOException {
        describe(folder, "step", description);
        bench = new SoundBench(folder, voices);
        service = bench.service;
    }

    @AfterEach
    void close() {
        if (bench != null)
            bench.close();
    }

    // Launched and started
    private ISound played(SoundSettings settings) {
        ISound sound = service.play(settings);
        bench.tick(TICK);
        return sound;
    }

    private static String Other(String variant) {
        return variant.equals(SECOND) ? LONG : SECOND;
    }

    // ---- The draw ----

    // The names drawn and heard, one after the other
    private static List<String> drawn(SoundDescription description, SoundHistory history, int count) {
        SoundDraw draw = new SoundDraw(new Random(3));
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; ++i) {
            int index = draw.variant(description, history);
            history.heard(description, index, draw.run());
            names.add(description.variants().get(index).name());
        }
        return names;
    }

    private static SoundDescription ordered(ESoundOrder order, String... names) {
        SoundDescription.Builder builder = SoundDescription.builder().order(order);
        for (String name : names)
            builder.variant(name);
        return builder.build();
    }

    @Test
    void theVariantsAreDrawnByTheirWeights() {
        SoundDraw draw = new SoundDraw(new Random(3));
        SoundDescription description = SoundDescription.builder()
                .variant("a").variant("b").variantWeight(2).variant("c").variantWeight(5).build();
        int[] counts = new int[3];
        int draws = 40_000;
        for (int i = 0; i < draws; ++i)
            ++counts[draw.variant(description, new SoundHistory())];
        assertEquals(1 / 8f, counts[0] / (float) draws, 0.01f);
        assertEquals(2 / 8f, counts[1] / (float) draws, 0.01f);
        assertEquals(5 / 8f, counts[2] / (float) draws, 0.01f);
    }

    @Test
    void theLastVariantIsNotDrawnAgain() {
        SoundDescription description = SoundDescription.builder()
                .variant("a").variant("b").variantWeight(100).variant("c").build();
        Set<String> drawn = new HashSet<>();
        String last = null;
        for (String name : drawn(description, new SoundHistory(), 1000)) {
            assertNotEquals(last, name);
            drawn.add(name);
            last = name;
        }
        assertEquals(Set.of("a", "b", "c"), drawn);
    }

    @Test
    void aSoundOfASingleVariantPlaysItAgain() {
        for (ESoundOrder order : ESoundOrder.values()) {
            assertEquals(List.of("a", "a", "a"), drawn(ordered(order, "a"), new SoundHistory(), 3), "" + order);
            assertEquals(List.of("a", "a", "a"), drawn(ordered(order, "a", "a"), new SoundHistory(), 3),
                    order + ", the same sound twice");
        }
    }

    @Test
    void aSequenceFollowsItsListAndStartsAgain() {
        SoundDescription clock = ordered(ESoundOrder.SEQUENCE, "tic", "tac", "tic", "toc");
        assertEquals(List.of("tic", "tac", "tic", "toc", "tic", "tac"), drawn(clock, new SoundHistory(), 6));
    }

    @Test
    void aSequenceGoesOnInANewVersionOfItsDescription() {
        SoundHistory history = new SoundHistory();
        drawn(ordered(ESoundOrder.SEQUENCE, "a", "b", "c"), history, 2);
        assertEquals(List.of("d", "c", "a"),
                drawn(ordered(ESoundOrder.SEQUENCE, "c", "a", "b", "d"), history, 3), "b moved");
        assertEquals(List.of("e", "f"), drawn(ordered(ESoundOrder.SEQUENCE, "e", "f"), history, 2), "a is gone");
        assertEquals(List.of("f"), drawn(ordered(ESoundOrder.SEQUENCE, "f"), history, 1), "a shorter list");
    }

    @Test
    void aShuffleHearsEachVariantOncePerRound() {
        SoundDescription description = SoundDescription.builder().order(ESoundOrder.SHUFFLE)
                .variant("a").variant("b").variantWeight(50).variant("c").variant("d").build();
        List<String> names = drawn(description, new SoundHistory(), 400);
        Set<List<String>> rounds = new HashSet<>();
        int startedByB = 0;
        for (int i = 0; i < names.size(); i += 4) {
            List<String> round = names.subList(i, i + 4);
            assertEquals(Set.of("a", "b", "c", "d"), new HashSet<>(round));
            if (i > 0)
                assertNotEquals(names.get(i - 1), names.get(i), "round " + i / 4);
            rounds.add(round);
            if (round.get(0).equals("b"))
                ++startedByB;
        }
        assertTrue(rounds.size() > 4, "not always the same round");
        assertTrue(startedByB > 80, "the weights count within a round: " + startedByB);
    }

    @Test
    void aShuffleStartsANewRoundInANewVersionOfItsDescription() {
        SoundHistory history = new SoundHistory();
        String last = drawn(ordered(ESoundOrder.SHUFFLE, "a", "b", "c"), history, 1).get(0);
        List<String> round = drawn(ordered(ESoundOrder.SHUFFLE, "a", "b", "c"), history, 3);
        assertEquals(Set.of("a", "b", "c"), new HashSet<>(round));
        assertNotEquals(last, round.get(0));
    }

    @Test
    void theVolumeAndThePitchAreDrawnInTheirRanges() throws IOException {
        open("{\"variants\": [{\"name\": \"long\", \"volume\": 0.5, \"pitch\": 2}], \"volume\": [0.4, 0.8],"
                + "\"pitch\": [0.9, 1.1]}", 1);
        float lowest = 1;
        float highest = 0;
        for (int i = 0; i < 200; ++i) {
            ISound sound = played(settings("step"));
            assertTrue(sound.finalVolume() >= 0.2f && sound.finalVolume() <= 0.4f, "" + sound.finalVolume());
            assertEquals(sound.finalVolume(), bench.device.volumes[0]);
            float pitch = bench.device.pitches[0];
            assertTrue(pitch >= 1.8f && pitch <= 2.2f, "" + pitch);
            lowest = Math.min(lowest, sound.finalVolume());
            highest = Math.max(highest, sound.finalVolume());
            sound.stop();
        }
        assertTrue(lowest < 0.22f && highest > 0.38f, lowest + " to " + highest);
    }

    @Test
    void theVolumeAndThePitchOfTheGameKeepTheVariation() throws IOException {
        open("{\"variants\": [\"long\"], \"volume\": 0.5, \"pitch\": 1.5}", 1);
        ISound sound = played(settings("step").volume(0.8f).pitch(2));
        assertEquals(0.8f, sound.volume());
        assertEquals(2, sound.pitch());
        assertEquals(0.4f, bench.device.volumes[0], 1e-6f);
        assertEquals(3, bench.device.pitches[0], 1e-6f);

        sound.setVolume(0.2f).setPitch(1);
        bench.tick(TICK);
        assertEquals(0.1f, bench.device.volumes[0], 1e-6f);
        assertEquals(1.5f, bench.device.pitches[0], 1e-6f);
        assertEquals(0.1f, sound.finalVolume(), 1e-6f);
    }

    // ---- One draw per launch ----

    @Test
    void everyLaunchOfTheSoundSharesItsLastVariant() throws IOException {
        open(TWO, 2);
        ISound sound = played(settings("step"));
        assertEquals(bench.data(sound.variant()).getBufferId(), bench.device.buffers[0]);
        // Then the other one, whoever plays it
        service.playOnce(bench.data("step"));
        bench.tick(TICK);
        assertEquals(bench.data(Other(sound.variant())).getBufferId(), bench.device.buffers[1]);
        assertEquals(sound.variant(), played(settings("step")).variant());
    }

    private List<String> draws(int count) {
        List<String> drawn = new ArrayList<>();
        for (int i = 0; i < count; ++i) {
            ISound sound = played(settings("step"));
            drawn.add(sound.variant());
            sound.stop();
        }
        return drawn;
    }

    @Test
    void everyLaunchOfTheSoundSharesItsSequence() throws IOException {
        open("{\"variants\": [\"short\", \"second\", \"long\"], \"order\": \"sequence\"}", 4);
        assertEquals(List.of(SHORT, SECOND, LONG, SHORT), draws(4));
        service.playOnce(bench.data("step"));
        bench.tick(TICK);
        assertEquals(List.of(LONG), draws(1), "the second one played once");
    }

    // Two launches in a tick, then one too soon: what is not heard does not take a place in the sequence
    @Test
    void aLaunchHeldBackDoesNotMoveTheSequence() throws IOException {
        open("{\"variants\": [\"short\", \"second\", \"long\"], \"order\": \"sequence\", \"minInterval\": 1}", 4);
        ISound first = service.play(settings("step"));
        ISound held = service.play(settings("step").volume(0.5f));
        bench.tick(TICK);
        assertEquals(SHORT, first.variant());
        assertEquals(ESoundState.ENDED, held.state());
        assertEquals(ESoundState.ENDED, played(settings("step")).state(), "too soon");
        bench.tick(1);
        assertEquals(SECOND, played(settings("step")).variant());
    }

    // Whatever was heard before the seed: the last variant is forgotten with it, and the place in a round or a sequence
    @ParameterizedTest
    @ValueSource(strings = {"", ", \"minInterval\": 0.001", ", \"order\": \"shuffle\"", ", \"order\": \"sequence\""})
    void theSameSeedGivesTheSameVariants(String interval) throws IOException {
        open("{\"variants\": [\"short\", \"second\", \"long\"]" + interval + "}", 1);
        for (int seed = 0; seed < 20; ++seed) {
            bench.random.setSeed(seed);
            long state = bench.random.state();
            List<String> drawn = draws(5);
            for (int before = 1; before < 4; ++before) {
                draws(before);
                if (before == 2)
                    bench.random.setState(state);
                else
                    bench.random.setSeed(seed);
                assertEquals(drawn, draws(5), "seed " + seed + ", " + before + " sounds before");
            }
        }
    }

    // Drawn before the seed and heard after it: it does not take the place of the last one of the new draws
    @Test
    void aVariantOfAPreviousRunDoesNotReplaceTheLastOne() {
        SoundHistory history = new SoundHistory();
        SoundDescription description = ordered(ESoundOrder.SHUFFLE, "a", "b", "c");
        history.heard(description, 0, 1);
        assertEquals("a", history.lastVariant(1));
        assertNull(history.lastVariant(2));
        assertFalse(history.isInRound(description, 0, 2));
        history.heard(description, 1, 2);
        history.heard(description, 0, 1);
        assertEquals("b", history.lastVariant(2));
        assertEquals(1, history.lastIndex(description, 2));
        assertFalse(history.isInRound(description, 0, 2));
        assertTrue(history.isInRound(description, 1, 2));
    }

    @Test
    void theVariantIsKnownOnceTheSoundStarts() throws Exception {
        describe(folder, "step", TWO);
        bench = SoundBench.unloaded(folder, 1);
        service = bench.service;
        ISound sound = played(settings("step"));
        assertNull(sound.variant(), "its file is not loaded");
        bench.loadNow("step");
        bench.tick(TICK);
        assertNotNull(sound.variant());
        assertEquals(ESoundState.PLAYING, sound.state());
        assertFalse(sound.playsFallback());

        ISound late = service.play(settings("step").delay(1));
        bench.tick(0.5f);
        assertNull(late.variant());
        bench.tick(0.6f);
        assertNotNull(late.variant());

        bench.loadNow(SHORT);
        assertNull(played(settings(SHORT)).variant(), "a sound of a single file");
    }

    @Test
    void aLoopKeepsItsVariantAndANewLaunchDrawsAgain() throws IOException {
        open(TWO, 1);
        ISound sound = played(settings("step").loop());
        String variant = sound.variant();
        for (int i = 0; i < 40; ++i)
            bench.tick(0.7f);
        assertEquals(variant, sound.variant());
        sound.pause();
        bench.tick(TICK);
        sound.play();
        bench.tick(TICK);
        assertEquals(variant, sound.variant());

        sound.restart();
        assertNull(sound.variant());
        bench.tick(TICK);
        assertEquals(Other(variant), sound.variant());
        sound.stop();
        sound.play();
        bench.tick(TICK);
        assertEquals(variant, sound.variant());
    }

    @Test
    void aVirtualSoundComesBackOnItsVariantAndAtItsPosition() throws IOException {
        open("{\"variants\": [\"second\", \"long\"], \"pitch\": 0.5}", 1);
        ISound sound = played(settings("step").loop().volume(0.5f));
        String variant = sound.variant();
        ISound louder = played(settings(LONG));
        assertTrue(sound.isVirtual());
        float before = sound.playedSeconds();
        bench.tick(1);
        assertEquals(before + 0.5f, sound.playedSeconds(), 1e-4f, "at the pitch drawn");
        louder.stop();
        bench.tick(TICK);
        assertFalse(sound.isVirtual());
        assertEquals(variant, sound.variant());
        assertEquals(bench.data(variant).getBufferId(), bench.device.buffers[0]);
        assertEquals(0.5f, bench.device.pitches[0]);
    }

    @Test
    void aVariantThatFailedPlaysTheFallback() throws IOException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/broken.wav"), "not a sound");
        open("{\"variants\": [\"broken\", \"long\"]}", 2);
        for (ISound sound : List.of(played(settings("step")), played(settings("step"))))
            assertEquals(sound.variant().equals("broken"), sound.playsFallback());
    }

    // ---- The values a launch does not give ----

    private static final String VALUES = "{\"variants\": [\"long\"], \"node\": \"noise\", \"priority\": \"high\","
            + "\"range\": 20, \"fullVolumeRadius\": 5}";

    @Test
    void theDescriptionGivesWhatTheLaunchDoesNot() throws IOException {
        open(VALUES, 4);
        ISound sound = service.play(new SoundSettings("step").position(4, 0));
        assertEquals("noise", sound.node());
        assertEquals(ESoundPriority.HIGH, sound.priority());
        assertEquals(20, sound.range());
        assertEquals(5, sound.fullVolumeRadius());
        assertEquals(1, sound.distanceVolume(), "heard so at its launch already");

        ISound given = service.play(new SoundSettings("step").position(0, 0).node("music")
                .priority(ESoundPriority.NORMAL).range(30).fullVolumeRadius(0));
        assertEquals("music", given.node());
        assertEquals(ESoundPriority.NORMAL, given.priority());
        assertEquals(30, given.range());
        assertEquals(0, given.fullVolumeRadius(), "0 is given");

        sound.setRange(40).setFullVolumeRadius(0);
        assertEquals(40, sound.range());
        assertEquals(0, sound.fullVolumeRadius());

        ISound plain = service.play(new SoundSettings(LONG).position(0, 0));
        assertEquals("global", plain.node());
        assertEquals(ESoundPriority.NORMAL, plain.priority());
        assertEquals(VIEW_WIDTH, plain.range());
        assertEquals(0, plain.fullVolumeRadius());
    }

    // At 5 of a range of 20, a quarter of the way: 3 / 4 of the volume in a straight line, 9 / 16 with the quadratic one
    @Test
    void theDescriptionGivesTheFalloffAndThePanWidth() throws IOException {
        open("{\"variants\": [\"long\"], \"range\": 20, \"falloff\": \"quadratic\", \"panWidth\": 10}", 4);
        ISound sound = played(new SoundSettings("step").position(5, 0));
        assertEquals(9 / 16f, sound.distanceVolume(), 1e-5f);
        assertEquals(0.5f * service.getPanStrength(), sound.pan(), 1e-5f);

        ISound given = played(new SoundSettings("step").position(5, 0).falloff(ISoundFalloff.LINEAR).panWidth(5));
        assertEquals(3 / 4f, given.distanceVolume(), 1e-5f);
        assertEquals(service.getPanStrength(), given.pan(), 1e-5f);

        sound.setFalloff(ISoundFalloff.LINEAR).setPanWidth(20);
        bench.tick(TICK);
        assertEquals(3 / 4f, sound.distanceVolume(), 1e-5f);
        assertEquals(service.getPanStrength() / 4, sound.pan(), 1e-5f);
    }

    @Test
    void theValuesOfADescriptionLoadedLaterCountFromItsLoading() throws Exception {
        describe(folder, "step", VALUES);
        bench = SoundBench.unloaded(folder, 1);
        service = bench.service;
        ISound sound = played(new SoundSettings("step").position(30, 0));
        assertEquals("global", sound.node());
        assertEquals(ESoundPriority.NORMAL, sound.priority());
        assertEquals(VIEW_WIDTH, sound.range());
        bench.loadNow("step");
        bench.tick(TICK);
        assertEquals("noise", sound.node());
        assertEquals(ESoundPriority.HIGH, sound.priority());
        assertEquals(20, sound.range());
        assertEquals(0, sound.distanceVolume(), "out of its range");
    }

    @Test
    void aSoundPlayedOnceHasTheRangeOfItsDescription() throws IOException {
        describe(folder, "far", "{\"variants\": [\"long\"], \"node\": \"" + PLAIN
                + "\", \"range\": 300, \"fullVolumeRadius\": 200}");
        open(VALUES, 4);
        service.playOnce(bench.data("step"), 25, 0);
        bench.tick(TICK);
        assertEquals(0, service.getUsedVoices(), "in the view, but out of its range");
        service.playOnce(bench.data("far"), 150, 0);
        bench.tick(TICK);
        assertEquals(1, service.getUsedVoices(), "out of the view, but in its range");
        assertEquals(1, bench.device.volumes[0]);
    }

    @Test
    void anUnknownNodeOfADescriptionIsReportedOnce() throws IOException {
        open("{\"variants\": [\"long\"], \"node\": \"nose\"}", 4);
        played(new SoundSettings("step"));
        service.playOnce(bench.data("step"));
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        assertEquals(1, bench.problems.size());
        assertTrue(bench.problems.get(0).message().contains("step names the node nose"),
                bench.problems.get(0).message());
    }

    @Test
    void theNodeOfADescriptionLoadedDuringAPauseOfTheGameIsTheOneThatCounts() throws Exception {
        describe(folder, "step", VALUES);
        describe(folder, "tune", "{\"variants\": [\"long\"], \"node\": \"" + PLAIN + "\"}");
        bench = SoundBench.unloaded(folder, 4);
        service = bench.service;
        service.setNodeFollowsGameTime("noise", true);
        ISound step = played(new SoundSettings("step"));
        bench.tick(true, TICK);
        assertEquals(ESoundState.WAITING, step.state());
        bench.loadNow("step");
        bench.tick(true, TICK);
        assertEquals(0, service.getUsedVoices(), "under a node that follows the pause");
        bench.tick(false, TICK);
        assertEquals(ESoundState.PLAYING, step.state());

        // Held under the default node, not under its own
        service.setNodeFollowsGameTime("global", true);
        ISound tune = played(new SoundSettings("tune"));
        bench.tick(true, TICK);
        bench.loadNow("tune");
        bench.tick(true, TICK);
        assertEquals(ESoundState.PLAYING, tune.state());
    }

    // ---- A description made by the code ----

    // The same draws, volumes and pitches as from the file
    @Test
    void aDescriptionMadeByTheCodePlaysAsItsFile() throws Exception {
        List<Float> fromFile = draws(() -> open("{\"variants\": [\"second\", {\"name\": \"long\", \"weight\": 3,"
                + "\"pitch\": 1.5}, \"short\"], \"volume\": [0.4, 0.8], \"pitch\": [0.9, 1.1]}", 1));
        Files.delete(folder.resolve("sounds/step.sound"));
        List<Float> fromCode = draws(() -> {
            bench = new SoundBench(folder, 1);
            service = bench.service;
            SoundData step = new SoundData("step", null);
            step.setDescription(SoundDescription.builder().variant(SECOND).variant(LONG).variantWeight(3)
                    .variantPitch(1.5f).variant(SHORT).volume(0.4f, 0.8f).pitch(0.9f, 1.1f).build());
            bench.resources.addResourceAndSetUp(SoundData.class, step);
            bench.pump();
        });
        assertEquals(fromFile, fromCode);
    }

    private interface IOpening {
        void open() throws Exception;
    }

    // The duration of the variant, the volume and the pitch of each launch
    private List<Float> draws(IOpening opening) throws Exception {
        close();
        opening.open();
        List<Float> draws = new ArrayList<>();
        for (int i = 0; i < 50; ++i) {
            ISound sound = played(settings("step"));
            draws.add(bench.data(sound.variant()).duration());
            draws.add(bench.device.volumes[0]);
            draws.add(bench.device.pitches[0]);
            sound.stop();
        }
        return draws;
    }

    // ---- Reloads ----

    @Test
    void aReloadThatKeepsTheVariantKeepsThePositionAndTheDraw() throws Exception {
        open("{\"variants\": [\"long\"], \"volume\": [0, 1]}", 1);
        ISound sound = played(settings("step"));
        float part = sound.finalVolume();
        bench.tick(2);
        float position = sound.playedSeconds();
        int plays = bench.device.plays;

        describe(folder, "step", "{\"variants\": [\"second\", \"long\"], \"volume\": [1, 2], \"pitch\": 2}");
        bench.reload("step");
        bench.tick(TICK);
        assertEquals(LONG, sound.variant());
        assertEquals(plays, bench.device.plays, "not cut");
        assertTrue(sound.playedSeconds() >= position);
        assertEquals(1 + part, bench.device.volumes[0], 1e-5f, "the same draw in the new range");
        assertEquals(2, bench.device.pitches[0]);
    }

    @Test
    void aVariantRemovedByAReloadIsReplacedByAnother() throws Exception {
        open("{\"variants\": [\"long\"]}", 1);
        ISound sound = played(settings("step").loop());
        bench.tick(2);
        describe(folder, "step", "{\"variants\": [\"second\"]}");
        bench.reload("step");
        bench.tick(TICK);
        assertEquals(SECOND, sound.variant());
        assertEquals(ESoundState.PLAYING, sound.state());
        assertTrue(sound.playedSeconds() < 1);
        assertEquals(bench.data(SECOND).getBufferId(), bench.device.buffers[0]);
    }

    @Test
    void aPausedSoundWhoseVariantIsRemovedPlaysNoFallback() throws Exception {
        open("{\"variants\": [\"long\"]}", 1);
        ISound sound = played(settings("step").loop());
        sound.pause();
        describe(folder, "step", "{\"variants\": [\"second\"]}");
        bench.reload("step");
        bench.tick(TICK);
        assertFalse(sound.playsFallback());
        assertNull(sound.variant());

        sound.play();
        bench.tick(TICK);
        assertEquals(SECOND, sound.variant());
        assertFalse(sound.playsFallback());
    }

    @Test
    void aSoundWaitsForItsUnloadedDescription() throws Exception {
        describe(folder, "step", TWO);
        bench = SoundBench.unloaded(folder, 2);
        service = bench.service;
        bench.loadNow("step");
        // The variants stay loaded: the sound waits all the same
        bench.loadNow(SECOND);
        bench.loadNow(LONG);
        ISound sound = played(settings("step").loop());
        String variant = sound.variant();
        service.playOnce(bench.data("step"));
        bench.tick(TICK);
        assertEquals(2, service.getUsedVoices());
        bench.unloadNow("step");
        bench.tick(TICK);
        assertEquals(0, service.getUsedVoices());
        assertEquals(ESoundState.WAITING, sound.state());
        bench.loadNow("step");
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, sound.state());
        assertEquals(variant, sound.variant());
        assertEquals(1, service.getUsedVoices(), "the one played once ended");
    }

    // ---- Allocations ----

    @Test
    void playingOnceAVariantAllocatesNothing() throws IOException {
        open("{\"variants\": [\"short\", \"second\", \"long\"], \"volume\": [0.5, 1], \"pitch\": [0.9, 1.1],"
                + "\"node\": \"noise\", \"range\": 50}", 2);
        SoundData step = bench.data("step");
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                service.playOnce(step);
                service.playOnce(step, 10, 0);
                bench.tick(TICK);
            }
        }, 1000);
    }
}
