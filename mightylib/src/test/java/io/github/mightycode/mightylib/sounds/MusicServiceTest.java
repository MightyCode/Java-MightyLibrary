package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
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
 * The music of the game: one at a time, across the scenes, the fades between two musics and between two mixes, the
 * files not loaded yet or read again, the pause, the position and the beat.
 */
@ExtendWith(BareEngineExtension.class)
class MusicServiceTest {
    private static final float TICK = 1f / 64;
    private static final float CLOSE = 1e-3f;
    // Two layers, 20 s that loop from 5 to 15, 120 beats a minute from 0.5 s, faded in 1 s, its mixes in 0.5 s
    private static final String CAVE = "cave";
    // One layer, 20 s, faded in 2 s
    private static final String TOWN = "town";
    private static final String BOSS = "boss";

    @TempDir
    Path folder;

    private SoundBench bench;
    private MusicService music;

    // Nothing is loaded
    private void open(int voices) throws IOException {
        ToneDecoder.write(folder, "base", 20, 5, 15);
        ToneDecoder.write(folder, "drums", 20, 0, 20);
        for (String name : List.of(TOWN, BOSS))
            ToneDecoder.write(folder, name + "_all", 20, 0, 20);
        cave("120");
        compose(folder, TOWN, one(TOWN, 2));
        compose(folder, BOSS, one(BOSS, 1));
        bench = SoundBench.unloaded(folder, voices);
        music = bench.music;
    }

    private void cave(String bpm) throws IOException {
        compose(folder, CAVE, "{\"layers\": [{\"name\": \"base\", \"sound\": \"base\"},"
                + " {\"name\": \"drums\", \"sound\": \"drums\"}], \"mixes\": {\"calm\": {\"base\": 1},"
                + " \"fight\": {\"base\": 0.5, \"drums\": 1}}, \"mix\": \"calm\", \"node\": \"full\","
                + " \"bpm\": " + bpm + ", \"firstBeat\": 0.5}");
    }

    private static String one(String name, float fade) {
        return "{\"layers\": [{\"name\": \"all\", \"sound\": \"" + name + "_all\"}], \"node\": \"full\","
                + " \"fade\": " + fade + "}";
    }

    // Every music loaded, and held by the game
    private void openLoaded(int voices) throws Exception {
        open(voices);
        for (String name : List.of(CAVE, TOWN, BOSS))
            bench.resources.reference(MusicData.class, name, "test");
        bench.pump();
    }

    @AfterEach
    void close() {
        if (bench != null)
            bench.close();
    }

    private void run(float seconds) {
        for (int i = Math.round(seconds / TICK); i > 0; --i)
            bench.tick(TICK);
    }

    private List<ISoundGroup> groups() {
        return bench.service.getGroups();
    }

    // Heard now, the voices of the groups in their order
    private float heard(int group) {
        return groups().get(group).finalVolume(0);
    }

    private void noProblem() {
        assertEquals(List.of(), bench.problems);
    }

    private void problem(String text) {
        assertEquals(1, bench.problems.size(), bench.problems.toString());
        assertEquals(ELogLevel.ERROR, bench.problems.get(0).level());
        assertTrue(bench.problems.get(0).message().contains(text), bench.problems.get(0).message());
        bench.problems.clear();
    }

    // ---- One music ----

    @Test
    void theFirstOneStartsAtOnceAndGoesOn() throws Exception {
        openLoaded(8);
        assertNull(music.current());
        assertEquals(0, music.position());
        assertTrue(Double.isNaN(music.beat()));
        music.play(CAVE);
        assertEquals(CAVE, music.current());
        assertEquals("calm", music.currentMix());
        bench.tick(TICK);
        ISoundGroup group = groups().get(0);
        assertEquals(ESoundState.PLAYING, group.state());
        assertTrue(group.isAcrossScenes());
        assertTrue(group.isLooping());
        assertEquals(1, group.finalVolume(0));
        assertEquals(0, group.finalVolume(1));
        run(2);
        music.play(CAVE);
        music.play(CAVE, 3);
        run(1);
        assertEquals(List.of(group), groups(), "the same one goes on");
        assertEquals(3, group.playedSeconds(), CLOSE);

        // The scene that asked for it ends
        bench.service.stopSoundsOf(bench.owner);
        bench.owner = "next";
        run(1);
        assertEquals(ESoundState.PLAYING, group.state());
        noProblem();
    }

    @Test
    void itHoldsItsFilesUntilItsEnd() throws Exception {
        open(8);
        music.play(TOWN);
        assertEquals(TOWN, music.current());
        assertNull(music.currentMix());
        assertEquals(0, music.position());
        bench.tick(TICK);
        assertEquals(List.of(), groups(), "not loaded yet");
        bench.pump();
        bench.tick(TICK);
        bench.tick(TICK);
        assertEquals(1, heard(0));
        music.stop(0);
        assertNull(music.current());
        bench.tick(TICK);
        bench.pump();
        assertEquals(List.of(), groups());
        assertFalse(bench.music(TOWN).isLoaded());
        assertEquals(0, bench.service.getKeptStreams());
        noProblem();
    }

    @Test
    void anAudioFileIsAMusicOfOneLayer() throws Exception {
        open(8);
        music.play(SHORT);
        bench.pump();
        run(1);
        assertEquals(SHORT, music.current());
        assertEquals(1, groups().size());
        assertTrue(groups().get(0).isLooping());
        assertEquals("music", groups().get(0).node(), "the node of the project");
        assertEquals(0.7f, heard(0), CLOSE);
        music.stop(0);
        bench.pump();
        assertFalse(bench.music(SHORT).isLoaded(), "registered, not kept loaded");
        music.play(SHORT);
        bench.pump();
        run(1);
        assertEquals(1, groups().size());
        noProblem();
    }

    @Test
    void aMusicThatDoesNotLoopEnds() throws Exception {
        openLoaded(8);
        Music once = Music.builder().layer("all", "town_all").loop(false).build();
        bench.resources.addResourceAndSetUp(MusicData.class, new MusicData("once", once));
        bench.pump();
        music.play("once");
        run(19);
        assertEquals(19, music.position(), 0.05);
        run(2);
        assertNull(music.current());
        assertEquals(0, music.position());
        music.play("once");
        assertEquals("once", music.current());
        run(1);
        assertEquals(1, groups().size());
    }

    // ---- From one to another ----

    @Test
    void twoMusicsKeepTheSamePower() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        music.play(TOWN);
        assertEquals(TOWN, music.current());
        bench.tick(TICK);
        assertEquals(2, groups().size());
        for (int i = 1; i < 126; ++i) {
            bench.tick(TICK);
            float former = heard(0);
            float next = heard(1);
            assertEquals(1, former * former + next * next, 1e-4f);
            assertEquals(Math.sin(i * TICK / 2 * Math.PI / 2), next, 1e-3f, "in the 2 s of the new one");
        }
        run(0.1f);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0));
        noProblem();
    }

    @Test
    void theFadeAskedForReplacesItsOwn() throws Exception {
        openLoaded(8);
        music.play(CAVE, 1);
        bench.tick(TICK);
        assertEquals(0, heard(0), "from the silence too");
        run(0.5f);
        assertEquals(Math.sqrt(0.5), heard(0), 1e-3f);
        run(0.5f);
        assertEquals(1, heard(0));
        music.play(TOWN, 0);
        bench.tick(TICK);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0));
        for (float wrong : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> music.play(CAVE, wrong));
            assertThrows(IllegalArgumentException.class, () -> music.stop(wrong));
        }
        assertEquals(TOWN, music.current());
    }

    @Test
    void oneAskedForAgainComesBackFromWhereItIs() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(2);
        ISoundGroup cave = groups().get(0);
        music.play(TOWN, 1);
        bench.tick(TICK);
        run(0.25f);
        float left = cave.finalVolume(0);
        assertEquals(Math.cos(Math.PI / 8), left, 1e-2f);
        music.play(CAVE, 1);
        assertEquals(CAVE, music.current());
        bench.tick(TICK);
        assertTrue(cave.finalVolume(0) > left);
        assertEquals(1, Math.pow(cave.finalVolume(0), 2) + Math.pow(groups().get(1).finalVolume(0), 2), 1e-3);
        run(0.5f);
        assertEquals(List.of(cave), groups());
        assertEquals(1, cave.finalVolume(0));
        assertEquals(2.8, music.position(), 0.05, "it never stopped");
    }

    @Test
    void aThirdOneHurriesTheOldest() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        music.play(TOWN, 4);
        run(1);
        music.play(BOSS, 4);
        bench.tick(TICK);
        assertEquals(3, groups().size());
        run(0.125f);
        assertEquals(2, groups().size());
        assertEquals("town/town_all", groups().get(0).sounds().get(0).getDataName());
        run(4);
        assertEquals(1, groups().size());
        assertEquals(BOSS, music.current());
        assertEquals(1, heard(0));
    }

    @Test
    void theFormerOneGoesOnUntilTheNextIsLoaded() throws Exception {
        open(8);
        music.play(CAVE);
        bench.pump();
        run(1);
        music.play(TOWN);
        assertEquals(TOWN, music.current());
        run(1);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0));
        // Back to the first one before that: nothing changed
        music.play(CAVE);
        bench.pump();
        run(1);
        assertEquals(1, groups().size());
        assertFalse(bench.music(TOWN).isLoaded());
        music.play(TOWN);
        bench.pump();
        run(3);
        assertEquals(1, groups().size());
        assertEquals(TOWN, music.current());
        bench.pump();
        assertFalse(bench.music(CAVE).isLoaded(), "released");
        noProblem();
    }

    @Test
    void oneReplacedAtTheSameTickIsNeverHeard() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        music.play(TOWN);
        bench.tick(TICK);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0), "at once: nothing played");
    }

    @Test
    void anUnknownOrBrokenOneLeavesTheSilence() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        for (int i = 0; i < 5; ++i) {
            music.play("nothing");
            bench.tick(TICK);
        }
        problem("The music nothing is unknown");
        assertNull(music.current());
        run(1);
        assertEquals(List.of(), groups());

        compose(folder, TOWN, "{}");
        bench.resources.release(MusicData.class, TOWN, "test");
        bench.pump();
        music.play(CAVE);
        run(1);
        music.play(TOWN);
        bench.pump();
        for (int i = 0; i < 5; ++i) {
            bench.tick(TICK);
            music.play(TOWN);
        }
        problem("The music town failed to load");
        assertNull(music.current());
        run(1);
        assertEquals(List.of(), groups());
        // Its file is written again while the game runs
        compose(folder, TOWN, one(TOWN, 2));
        bench.resources.reload(bench.music(TOWN));
        bench.pump();
        run(1);
        assertEquals(TOWN, music.current());
        assertEquals(1, groups().size());
        noProblem();
    }

    @Test
    void anAudioFileThatFailsIsToldOnce() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        ToneDecoder.write(folder, "base", "20 0");
        for (int i = 0; i < 5; ++i) {
            music.play("base");
            bench.pump();
            bench.tick(TICK);
        }
        problem("The music base failed to load");
        assertNull(music.current());
        run(1);
        assertEquals(List.of(), groups());
        // Repaired, and asked for again after a stop
        ToneDecoder.write(folder, "base", 20, 0, 20);
        music.stop();
        bench.pump();
        music.play("base");
        bench.pump();
        run(1);
        assertEquals("base", music.current());
        assertEquals(1, groups().size());
        noProblem();
    }

    // A sound service of the game that refuses the groups when the test says so
    private MusicService refusing(boolean[] refuses) {
        ISoundService sounds = (ISoundService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ISoundService.class}, (proxy, method, arguments) -> {
                    if (refuses[0] && method.getName().equals("playTogether"))
                        throw new IllegalArgumentException("no group here");
                    return method.invoke(bench.service, arguments);
                });
        return new MusicService(sounds, bench.resources);
    }

    @Test
    void theGroupsRefusedByTheSoundsEndTheMusic() throws Exception {
        openLoaded(8);
        boolean[] refuses = {true};
        MusicService other = refusing(refuses);
        for (int i = 0; i < 3; ++i)
            other.play(CAVE);
        problem("The music cave can't be played");
        assertNull(other.current());

        // Read again while it plays, with another layer
        refuses[0] = false;
        other.play(TOWN);
        other.tick(TICK);
        bench.tick(TICK);
        assertEquals(1, groups().size());
        refuses[0] = true;
        compose(folder, TOWN, "{\"layers\": [{\"name\": \"all\", \"sound\": \"drums\"}], \"node\": \"full\"}");
        bench.resources.reload(bench.music(TOWN));
        bench.pump();
        other.tick(TICK);
        bench.tick(TICK);
        problem("The music town can't be played");
        assertNull(other.current());
        assertEquals(List.of(), groups());
    }

    @Test
    void theOnesThatLeaveEndWithinTheNewFade() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        music.stop(10);
        run(1);
        assertEquals(1, groups().size());
        music.play(TOWN, 0);
        bench.tick(TICK);
        assertEquals(1, groups().size(), "at once");
        assertEquals("town/town_all", groups().get(0).sounds().get(0).getDataName());

        music.stop(10);
        run(1);
        music.play(BOSS, 0.5f);
        run(0.25f);
        assertEquals(2, groups().size());
        run(0.3f);
        assertEquals(1, groups().size());

        // Replaced at the same tick by one that comes at once
        music.play(CAVE);
        music.play(TOWN, 0);
        bench.tick(TICK);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0));

        // One that comes back hurries the others too
        music.stop(10);
        music.play(BOSS, 10);
        run(0.5f);
        music.stop(10);
        bench.tick(TICK);
        assertEquals(2, groups().size());
        music.play(TOWN, 0);
        bench.tick(TICK);
        assertEquals(1, groups().size());
        assertEquals(TOWN, music.current());
        noProblem();
    }

    @Test
    void theStopFadesInItsOwnTime() throws Exception {
        openLoaded(8);
        music.stop();
        music.play(TOWN);
        run(1);
        music.stop();
        assertNull(music.current());
        run(1);
        assertEquals(Math.sqrt(0.5), heard(0), 1e-2f);
        run(1.1f);
        assertEquals(List.of(), groups());
        noProblem();
    }

    // ---- The mixes ----

    @Test
    void aMixBringsEachLayerToItsVolume() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        ISoundGroup group = groups().get(0);
        music.mix("fight");
        assertEquals("fight", music.currentMix());
        run(0.25f);
        assertEquals(0.75f, group.finalVolume(0), CLOSE);
        assertEquals(0.5f, group.finalVolume(1), CLOSE);
        assertEquals(0.5f, music.layerVolume("drums"), CLOSE);
        // From what is heard
        music.mix("calm", 1);
        run(0.5f);
        assertEquals(0.875f, group.finalVolume(0), CLOSE);
        assertEquals(0.25f, group.finalVolume(1), CLOSE);
        run(0.5f);
        assertEquals(1, group.finalVolume(0));
        assertEquals(0, group.finalVolume(1));

        music.setLayerVolume("drums", 0.5f, 0);
        assertEquals(0.5f, group.volume(1));
        music.mix("fight", 0);
        assertEquals(1, group.volume(1));
        music.play(CAVE, "calm");
        run(0.25f);
        assertEquals(0.5f, group.volume(1), CLOSE, "in the time of its mixes");
        music.play(CAVE, "fight");
        music.play(CAVE, "calm", 0);
        assertEquals("calm", music.currentMix());
        assertEquals(0, group.volume(1));
        assertEquals(List.of(group), groups());
        noProblem();
    }

    @Test
    void whatTheMusicDoesNotHaveChangesNothing() throws Exception {
        openLoaded(8);
        music.play(CAVE, "rest", 0);
        problem("has no mix rest (known: calm, fight)");
        assertEquals("calm", music.currentMix());
        music.mix("rest");
        problem("has no mix rest");
        music.setLayerVolume("bass", 1, 0);
        problem("has no layer bass");
        assertEquals("calm", music.currentMix());
        assertEquals(0, music.layerVolume("bass"));
        assertThrows(IllegalArgumentException.class, () -> music.setLayerVolume("base", -1, 0));
        music.stop(0);
        music.mix("calm");
        music.setLayerVolume("base", 1, 0);
        assertEquals(2, bench.problems.size(), "no music");
        assertEquals(ELogLevel.WARNING, bench.problems.get(0).level());
    }

    @Test
    void aMixAskedForBeforeTheFilesIsTheFirstHeard() throws Exception {
        open(8);
        music.play(CAVE);
        assertNull(music.currentMix());
        music.mix("fight");
        assertEquals("fight", music.currentMix());
        bench.pump();
        bench.tick(TICK);
        bench.tick(TICK);
        assertEquals(0.5f, heard(0));
        assertEquals("fight", music.currentMix());
        noProblem();
    }

    // ---- The pause ----

    @Test
    void thePauseHoldsTheMusicAndItsFades() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        music.play(TOWN, 1);
        run(0.5f);
        music.pause();
        music.pause();
        assertTrue(music.isPaused());
        assertEquals(0, bench.service.getUsedVoices());
        double position = music.position();
        float volume = heard(1);
        run(3);
        assertEquals(position, music.position(), 0.05);
        assertEquals(volume, heard(1));
        assertEquals(2, groups().size());
        music.resume();
        assertFalse(music.isPaused());
        run(1);
        assertEquals(1, groups().size());
        assertEquals(1, heard(0));

        music.pause();
        music.play(TOWN);
        assertFalse(music.isPaused(), "asked for, it plays");
        run(1);
        assertEquals(1, bench.service.getUsedVoices());
        music.pause();
        music.stop();
        assertEquals(List.of(), groups().stream().filter(group -> group.state() != ESoundState.ENDED)
                .collect(java.util.stream.Collectors.toList()), "a pause never ends its fade");
        assertFalse(music.isPaused());
    }

    @Test
    void underANodeThatFollowsTheGameItsFadesWaitToo() throws Exception {
        openLoaded(8);
        bench.service.setNodeFollowsGameTime(PLAIN, true);
        music.play(CAVE);
        run(1);
        music.mix("fight", 1);
        run(0.5f);
        bench.tick(true, TICK);
        double position = music.position();
        float volume = music.layerVolume("drums");
        for (int i = 0; i < 64; ++i)
            bench.tick(true, TICK);
        assertEquals(position, music.position(), 0.05);
        assertEquals(volume, music.layerVolume("drums"), 0.05f);
        run(1);
        assertEquals(1, music.layerVolume("drums"));
    }

    // Silent already, it would be heard again at the end of the pause
    @Test
    void oneSilencedByThePauseOfTheGameLeavesAtOnce() throws Exception {
        openLoaded(8);
        bench.service.setNodeFollowsGameTime(PLAIN, true);
        for (boolean replaced : new boolean[]{false, true}) {
            music.play(CAVE);
            run(1);
            bench.tick(true, TICK);
            bench.tick(true, TICK);
            assertEquals(ESoundState.PAUSED, groups().get(0).state());
            if (replaced)
                music.play(TOWN);
            else
                music.stop();
            bench.tick(true, TICK);
            assertEquals(replaced ? 1 : 0, groups().size());
            run(3);
            assertEquals(replaced ? TOWN : null, music.current());
            assertEquals(replaced ? 1 : 0, groups().size());
        }

        // In the middle of its fade when the game stops
        music.play(CAVE, 1);
        run(0.5f);
        bench.tick(true, TICK);
        bench.tick(true, TICK);
        assertEquals(2, groups().size());
        music.play(BOSS, 1);
        bench.tick(true, TICK);
        assertEquals(1, groups().size());
        assertEquals(BOSS, music.current());

        // One that comes back is kept, with its position
        run(2);
        music.play(TOWN, 2);
        run(1);
        ISoundGroup boss = groups().get(0);
        double position = boss.playedSeconds();
        bench.tick(true, TICK);
        bench.tick(true, TICK);
        music.play(BOSS, 1);
        run(2);
        assertEquals(List.of(boss), groups());
        assertEquals(position + 2, music.position(), 0.1);
        noProblem();
    }

    // ---- The position ----

    @Test
    void thePositionAndTheBeatFollowTheLoop() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        assertTrue(Double.isNaN(music.beat()), "not started");
        bench.tick(TICK);
        assertEquals(-1, music.beat(), 0.05);
        run(6.5f);
        assertEquals(6.5, music.position(), CLOSE);
        assertEquals(12, music.beat(), 0.01);
        double last = music.position();
        for (int i = 0; i < 64 * 8; ++i) {
            bench.tick(TICK);
            assertTrue(music.position() > last, "no way back before the loop");
            last = music.position();
        }
        run(1);
        assertEquals(5.5, music.position(), CLOSE, "back in the loop");
        assertEquals(10, music.beat(), 0.01);
        music.play(TOWN, 0);
        bench.tick(TICK);
        assertTrue(Double.isNaN(music.beat()), "no beats per minute");
    }

    // Under a node whose pitch follows the time of the game, the beat is still the one heard
    @Test
    void inASlowMotionThePositionIsTheOneHeard() throws Exception {
        openLoaded(8);
        bench.service.setNodePitchFollowsGameTime("full", true);
        bench.device.step = 0.021f;
        music.play(CAVE);
        run(1);
        bench.service.setGameSpeed(0.5f);
        bench.tick(TICK);
        double at = music.position(), last = at;
        for (int i = 0; i < 128; ++i) {
            bench.tick(TICK);
            assertEquals(0.5 * TICK, music.position() - last, 0.003, "tick " + i);
            last = music.position();
        }
        assertEquals(at + 1, last, 0.03);
    }

    // The one that plays, then the next one
    @Test
    void theMusicFollowsItsClock() throws Exception {
        openLoaded(8);
        bench.service.setNodePitchFollowsGameTime("full", true);
        ManualClock clock = new ManualClock();
        clock.setScale(0.5f);
        music.play(CAVE);
        run(1);
        music.setClock(clock);
        bench.tick(TICK);
        double at = music.position();
        run(1);
        assertEquals(at + 0.5, music.position(), 0.05);
        music.stop(0);
        music.play(CAVE);
        run(1);
        assertEquals(0.5, music.position(), 0.05);
        music.setClock(null);
        at = music.position();
        run(1);
        assertEquals(at + 1, music.position(), 0.05);
    }

    @Test
    void thePositionRunsBetweenTheStepsOfTheSound() throws Exception {
        openLoaded(8);
        bench.device.step = 0.021f;
        music.play(TOWN);
        bench.tick(TICK);
        double last = 0;
        for (int i = 0; i < 640; ++i) {
            bench.tick(TICK);
            double moved = music.position() - last;
            last = music.position();
            assertTrue(moved > TICK * 0.8 && moved < TICK * 1.2, "moved of " + moved);
            assertEquals(groups().get(0).playedSeconds(), last, 0.03);
        }
    }

    // ---- Read again ----

    @Test
    void itsFileReadAgainKeepsThePositionOfTheSameLayers() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(2);
        ISoundGroup group = groups().get(0);
        cave("60");
        bench.resources.reload(bench.music(CAVE));
        bench.pump();
        run(1);
        assertEquals(List.of(group), groups());
        assertEquals(3, music.position(), 0.05);
        assertEquals(2.5, music.beat(), 0.05);

        // Another layer: from the start
        compose(folder, CAVE, "{\"layers\": [{\"name\": \"base\", \"sound\": \"drums\"}], \"node\": \"full\"}");
        bench.resources.reload(bench.music(CAVE));
        bench.pump();
        run(1);
        assertEquals(1, groups().size());
        assertEquals("cave/drums", groups().get(0).sounds().get(0).getDataName());
        assertEquals(1, music.position(), 0.05);
        assertNull(music.currentMix());

        // The same one, under another node: from its position
        compose(folder, CAVE, "{\"layers\": [{\"name\": \"base\", \"sound\": \"drums\"}], \"node\": \"noise\"}");
        bench.resources.reload(bench.music(CAVE));
        bench.pump();
        run(1);
        assertEquals("noise", groups().get(0).node());
        assertEquals(2, music.position(), 0.05);
        assertEquals(CAVE, music.current());
        noProblem();
    }

    @Test
    void theFileOfALayerReadAgainKeepsThePosition() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(2);
        bench.reload("cave/drums");
        run(1);
        assertEquals(ESoundState.PLAYING, groups().get(0).state());
        assertEquals(3, music.position(), 0.1);
        assertEquals(CAVE, music.current());
        noProblem();
    }

    @Test
    void theEndOfTheEngineStopsItAndReleasesItsFiles() throws Exception {
        open(8);
        music.play(CAVE);
        bench.pump();
        run(1);
        music.play(TOWN);
        music.unload();
        bench.pump();
        bench.tick(TICK);
        assertEquals(List.of(), groups());
        assertFalse(bench.music(CAVE).isLoaded());
        assertFalse(bench.music(TOWN).isLoaded());
        assertNull(music.current());
    }

    @Test
    void aTickAllocatesNothing() throws Exception {
        openLoaded(8);
        music.play(CAVE);
        run(1);
        music.play(TOWN, 1000);
        music.mix("calm");
        bench.problems.clear();
        run(1);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                bench.tick(TICK);
        }, 2000);
        assertEquals(2, groups().size());
    }
}
