package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Sounds played as one by the service: their voices, all or none, taken before those of the sounds; the same pauses,
 * scenes, lost outputs and reloads as a sound.
 */
@ExtendWith(BareEngineExtension.class)
class SoundGroupTest {
    private static final float TICK = 1f / 64;
    private static final String BASE = "base";
    private static final String DRUMS = "drums";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    // "base", 20 s that loop from 5 to 15, and "drums", 20 s
    private void open(int voices) throws IOException {
        write();
        use(new SoundBench(folder, voices));
    }

    private void write() throws IOException {
        ToneDecoder.write(folder, BASE, 20, 5, 15);
        ToneDecoder.write(folder, DRUMS, 20, 0, 20);
    }

    private void use(SoundBench bench) {
        this.bench = bench;
        service = bench.service;
    }

    @AfterEach
    void close() {
        if (bench != null)
            bench.close();
    }

    private SoundGroupSettings settings() {
        return new SoundGroupSettings().sound(bench.data(BASE)).sound(bench.data(DRUMS), 0.5f).node(PLAIN);
    }

    private ISoundGroup played(SoundGroupSettings settings) {
        ISoundGroup group = service.playTogether(settings);
        bench.tick(TICK);
        return group;
    }

    private void noProblem() {
        assertEquals(List.of(), bench.problems);
    }

    // Under a node whose pitch follows the time of the game: all at once, from their launch and after a pause too
    @Test
    void inASlowMotionTheyAreLowerTogether() throws IOException {
        open(4);
        service.setNodePitchFollowsGameTime(PLAIN, true);
        ISoundGroup group = played(settings().loop());
        assertEquals(1, group.pitch());
        service.setGameSpeed(0.5f);
        bench.tick(TICK);
        float at = group.playedSeconds();
        bench.tick(1);
        assertEquals(at + 0.5f, group.playedSeconds(), 1e-4f);
        assertEquals(0.5f, group.pitch());
        assertEquals(0.5f, bench.device.pitches[0]);
        assertEquals(0.5f, bench.device.pitches[1]);

        group.pause();
        bench.tick(TICK);
        group.play();
        bench.tick(TICK);
        assertEquals(0.5f, bench.device.pitches[0], "started again at this speed");
        assertEquals(0.5f, bench.device.pitches[1]);
        ISoundGroup silent = service.playTogether(settings().loop());
        ISoundGroup more = service.playTogether(settings().loop());
        bench.tick(TICK);
        assertTrue(more.isVirtual() || silent.isVirtual());
        ISoundGroup virtual = more.isVirtual() ? more : silent;
        at = virtual.playedSeconds();
        bench.tick(1);
        assertEquals(at + 0.5f, virtual.playedSeconds(), 1e-4f, "without voice too");

        service.setNodePitchFollowsGameTime(PLAIN, false);
        bench.tick(TICK);
        assertEquals(1, group.pitch());
        assertEquals(1, bench.device.pitches[0]);
    }

    // A clock given with the settings, or while they play
    @Test
    void theyFollowTheirClock() throws IOException {
        open(4);
        service.setNodePitchFollowsGameTime(PLAIN, true);
        service.setNodeFollowsGameTime(PLAIN, true);
        ManualClock clock = new ManualClock();
        ISoundGroup group = played(settings().loop().clock(clock));
        clock.setPaused(true);
        bench.tick(TICK);
        assertEquals(ESoundState.PAUSED, group.state());
        clock.setPaused(false);
        clock.setScale(0.5f);
        service.setGameSpeed(2);
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, group.state());
        assertEquals(0.5f, group.pitch());

        group.setClock(null);
        bench.tick(TICK);
        assertEquals(2, group.pitch(), "the time of the game again");
        clock.setPaused(true);
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, group.state());
        group.setClock(clock);
        bench.tick(TICK);
        assertEquals(ESoundState.PAUSED, group.state());
    }

    @Test
    void inMonoTheyAreInTheMiddle() throws IOException {
        open(4);
        service.setMono(true);
        ISoundGroup group = played(settings().loop());
        assertEquals(ESoundState.PLAYING, group.state());
        assertTrue(bench.device.placed[0], "mixed from their start");
        assertTrue(bench.device.placed[1]);
        service.setMono(false);
        bench.tick(TICK);
        assertFalse(bench.device.placed[0], "as recorded");
        assertFalse(bench.device.placed[1]);
        int changes = bench.device.changes;
        bench.tick(TICK);
        assertEquals(changes, bench.device.changes, "told once");
        service.setMono(true);
        bench.tick(TICK);
        assertTrue(bench.device.placed[1], "changed while they play");
        assertEquals(0, bench.device.pans[1]);
        noProblem();
    }

    @Test
    void theyPlayAsOneAtTheirVolumes() throws IOException {
        open(4);
        ISoundGroup group = service.playTogether(settings().node("noise").loop());
        assertEquals(ESoundState.WAITING, group.state());
        assertEquals(List.of(group), service.getGroups());
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, group.state());
        assertFalse(group.isVirtual());
        assertEquals(0, group.playedSeconds());
        assertEquals(1, bench.device.groupPlays);
        assertEquals(2, service.getUsedVoices());
        float gain = service.getNodeGain("noise");
        assertEquals(gain, bench.device.volumes[0]);
        assertEquals(gain * 0.5f, bench.device.volumes[1]);
        assertEquals(gain * 0.5f, group.finalVolume(1));

        group.setVolume(0, 0.25f).setVolume(1, 0);
        service.changeGain("noise", 1);
        gain = service.getNodeGain("noise");
        bench.tick(16);
        assertEquals(6, group.playedSeconds(), 1e-4f, "in the loop of the first one");
        assertEquals(gain * 0.25f, bench.device.volumes[0]);
        assertEquals(0, bench.device.volumes[1]);
        assertEquals(2, service.getUsedVoices(), "a silent one keeps its voice");
        assertEquals(1, bench.device.groupPlays);

        // The volumes of the player, on its node and on everything
        service.setNodeVolume("noise", 0.5f);
        service.setMasterVolume(0.5f);
        bench.tick(TICK);
        assertEquals(gain * 0.25f * 0.25f, bench.device.volumes[0], 1e-6f);
        assertEquals(gain * 0.25f * 0.25f, group.finalVolume(0), 1e-6f);
        service.setMasterVolume(0);
        bench.tick(TICK);
        assertEquals(0, bench.device.volumes[0]);

        group.stop();
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(0, service.getUsedVoices());
        bench.tick(TICK);
        assertEquals(List.of(), service.getGroups());
        noProblem();
    }

    @Test
    void whatCannotPlayAsOneIsRefused() throws Exception {
        write();
        ToneDecoder.write(folder, "absent", 20, 0, 20);
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(BASE);
        bench.loadNow(LONG);
        SoundData wind = bench.addEndless("wind");
        SoundData fast = new SoundData("fast", null);
        fast.setStreamSource(new ToneSource(1, 8000, 80_000));
        fast.setPreloaded();
        bench.resources.addPreLoadedResource(fast);
        bench.pump();
        SoundData base = bench.data(BASE);
        for (SoundData wrong : List.of(bench.data("absent"), bench.data(LONG), wind, fast)) {
            SoundGroupSettings settings = new SoundGroupSettings().sound(base).sound(wrong);
            String message = assertThrows(IllegalArgumentException.class, () -> service.playTogether(settings))
                    .getMessage();
            assertTrue(message.contains(wrong.getDataName()), message);
        }
        assertThrows(IllegalArgumentException.class, () -> service.playTogether(new SoundGroupSettings()));
        assertThrows(IllegalArgumentException.class, () -> settings().sound(base, -1));
        assertEquals(List.of(), service.getGroups());

        ISoundGroup endless = played(new SoundGroupSettings().sound(wind).node(PLAIN));
        bench.tick(1000);
        assertEquals(1000, endless.playedSeconds());
    }

    // ---- The voices ----

    @Test
    void theyTakeTheVoicesOfTheWeakestSoundsAndGiveThemBack() throws IOException {
        open(3);
        ISound always = service.play(loop(0.1f).priority(ESoundPriority.ALWAYS));
        ISound quiet = service.play(loop(0.2f));
        ISound loud = service.play(loop(0.9f).priority(ESoundPriority.HIGH));
        bench.tick(TICK);
        assertEquals(3, service.getUsedVoices());

        ISoundGroup group = played(settings().loop());
        assertFalse(group.isVirtual());
        assertFalse(always.isVirtual());
        assertTrue(quiet.isVirtual());
        assertTrue(loud.isVirtual());

        // Never taken back, whatever the sound
        ISound important = service.play(loop(1).priority(ESoundPriority.ALWAYS));
        bench.tick(TICK);
        assertTrue(important.isVirtual());
        assertFalse(group.isVirtual());
        assertEquals(3, service.getUsedVoices());
        important.stop();

        group.stop();
        bench.tick(TICK);
        assertFalse(quiet.isVirtual());
        assertFalse(loud.isVirtual());
    }

    @Test
    void theyNeverTakeTheVoiceOfAnAlwaysOne() throws IOException {
        open(3);
        List<ISound> always = bench.play(2, loop(0.1f).priority(ESoundPriority.ALWAYS));
        bench.tick(TICK);
        ISoundGroup group = played(settings().loop());
        assertTrue(group.isVirtual());
        assertEquals(2, service.getUsedVoices());
        for (ISound sound : always)
            assertFalse(sound.isVirtual());
        always.get(0).stop();
        bench.tick(TICK);
        assertFalse(group.isVirtual());
        assertFalse(always.get(1).isVirtual());
        assertEquals(3, service.getUsedVoices());
    }

    @Test
    void withoutEnoughVoicesTheirTimeRunsInSilence() throws IOException {
        open(3);
        ISoundGroup first = played(settings().loop());
        ISoundGroup second = played(settings().loop());
        assertFalse(first.isVirtual());
        assertTrue(second.isVirtual(), "one voice is left, none is taken");
        assertEquals(2, service.getUsedVoices());
        bench.tick(2);
        assertEquals(2, second.playedSeconds(), 1e-4f);
        assertEquals(1, bench.problems.size(), "told once");
        first.stop();
        bench.tick(1);
        assertFalse(second.isVirtual());
        assertEquals(3, second.playedSeconds(), 1e-4f);
        bench.tick(1);
        assertEquals(4, second.playedSeconds(), 1e-4f, "from its position");
        assertEquals(1, bench.problems.size());
    }

    @Test
    void aDeviceThatRefusesThemEndsThem() throws IOException {
        open(3);
        bench.device.refusesToPlay = true;
        ISoundGroup group = played(settings().loop());
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(0, service.getUsedVoices());
    }

    // ---- Their position ----

    @Test
    void theyEndWithTheFirstOne() throws IOException {
        open(3);
        ISoundGroup group = played(settings().startAt(18));
        assertEquals(18, group.playedSeconds());
        bench.tick(1);
        assertEquals(19, group.playedSeconds(), 1e-4f);
        bench.tick(1.5f);
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(20, group.playedSeconds());
        assertEquals(0, service.getUsedVoices());
        assertSame(group, group.seek(3));
        assertEquals(20, group.playedSeconds(), "ended");

        group.play();
        assertEquals(ESoundState.WAITING, group.state());
        bench.tick(TICK);
        bench.tick(1);
        assertEquals(1, group.playedSeconds(), 1e-4f, "from the start");
        group.seek(25);
        assertEquals(ESoundState.ENDED, group.state(), "past its end");
    }

    @Test
    void theyMoveTogether() throws IOException {
        open(3);
        ISoundGroup group = played(settings().loop());
        group.seek(17);
        assertEquals(7, group.playedSeconds(), "in the loop");
        assertEquals(2, bench.device.groupPlays);
        bench.tick(1);
        assertEquals(8, group.playedSeconds(), 1e-4f);
        for (float wrong : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> group.seek(wrong));
        // Before its start: where it starts
        ISoundGroup waiting = service.playTogether(settings());
        waiting.seek(12);
        bench.tick(TICK);
        assertEquals(12, waiting.playedSeconds());
    }

    @Test
    void theyPauseAlone() throws IOException {
        open(3);
        ISoundGroup group = played(settings().loop());
        bench.tick(2);
        group.pause();
        assertEquals(ESoundState.PAUSED, group.state());
        assertEquals(0, service.getUsedVoices());
        bench.tick(5);
        assertEquals(2, group.playedSeconds(), 1e-4f);
        group.play();
        bench.tick(1);
        assertEquals(2, group.playedSeconds(), 1e-4f, "its time goes on with the next tick");
        assertEquals(2, service.getUsedVoices());
        bench.tick(1);
        assertEquals(3, group.playedSeconds(), 1e-4f);
        noProblem();
    }

    @Test
    void theyPauseWithTheGameUnderANodeThatFollowsIt() throws IOException {
        open(6);
        service.setNodeFollowsGameTime(PLAIN, true);
        ISoundGroup held = played(settings().loop());
        ISoundGroup other = played(settings().node("noise").loop());
        bench.tick(true, 1);
        assertEquals(ESoundState.PAUSED, held.state());
        assertEquals(ESoundState.PLAYING, other.state());
        ISoundGroup launched = service.playTogether(settings().loop());
        bench.tick(true, 1);
        bench.tick(true, 1);
        assertEquals(ESoundState.PLAYING, launched.state(), "launched during the pause");
        float position = held.playedSeconds();
        bench.tick(1);
        assertEquals(ESoundState.PLAYING, held.state());
        assertEquals(position, held.playedSeconds());
        bench.tick(1);
        assertEquals(position + 1, held.playedSeconds(), 1e-4f);
    }

    // ---- The scenes, the output, the files ----

    @Test
    void theyStopWithTheirSceneUnlessTheySayOtherwise() throws Exception {
        write();
        use(SoundBench.unloaded(folder, 6));
        bench.loadNow(BASE);
        bench.loadNow(DRUMS);
        ISoundGroup group = played(settings().loop());
        ISoundGroup across = played(settings().loop().acrossScenes());
        service.stopSoundsOf("another");
        assertEquals(ESoundState.PLAYING, group.state());
        service.stopSoundsOf(bench.owner);
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(ESoundState.PLAYING, across.state());

        // It keeps its files
        bench.unloadNow(BASE);
        bench.unloadNow(DRUMS);
        bench.tick(1);
        assertEquals(ESoundState.PLAYING, across.state());
        assertTrue(bench.data(DRUMS).isLoaded());
        across.stop();
        bench.pump();
        assertFalse(bench.data(BASE).isLoaded());
        assertFalse(bench.data(DRUMS).isLoaded());
        assertEquals(0, service.getKeptStreams());
        noProblem();
    }

    @Test
    void theyGoOnWhenTheOutputComesBack() throws IOException {
        open(3);
        ISoundGroup group = played(settings().loop());
        bench.tick(2);
        bench.device.connected = false;
        bench.device.cut();
        bench.tick(1);
        assertTrue(group.isVirtual());
        assertEquals(3, group.playedSeconds(), 0.1f);
        bench.device.connected = true;
        bench.tick(1);
        assertFalse(group.isVirtual());
        assertEquals(4, group.playedSeconds(), 0.1f);
        assertEquals(2, bench.device.groupPlays);

        // Cut and back between two ticks
        bench.device.cut();
        bench.tick(1);
        assertFalse(group.isVirtual());
        assertEquals(5, group.playedSeconds(), 0.1f);
        assertEquals(3, bench.device.groupPlays);
        noProblem();
    }

    @Test
    void aFileReadAgainKeepsTheirPosition() throws Exception {
        open(3);
        ISoundGroup group = played(settings().loop());
        bench.tick(2);
        bench.reload(DRUMS);
        assertEquals(0, service.getUsedVoices(), "nothing holds the former one");
        bench.tick(TICK);
        bench.tick(1);
        assertEquals(2, service.getUsedVoices());
        assertEquals(3, group.playedSeconds(), 0.1f);
        assertEquals(bench.data(DRUMS).getBufferId(), bench.device.buffers[group.isVirtual() ? 0 : 1]);
        noProblem();

        // Too short now to be decoded while it plays
        ToneDecoder.write(folder, DRUMS, 2, 0, 2);
        bench.reload(DRUMS);
        bench.tick(TICK);
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(1, bench.problems.size());
        assertTrue(bench.problems.get(0).message().contains(DRUMS), bench.problems.get(0).message());
    }

    @Test
    void theyWaitForAFileUnloaded() throws Exception {
        write();
        use(SoundBench.unloaded(folder, 3));
        bench.loadNow(BASE);
        bench.loadNow(DRUMS);
        ISoundGroup group = played(settings().loop());
        bench.tick(2);
        bench.unloadNow(DRUMS);
        bench.tick(1);
        bench.tick(1);
        assertEquals(ESoundState.WAITING, group.state());
        assertEquals(0, service.getUsedVoices());
        assertEquals(1, bench.problems.size(), "nothing loads it, told once");
        bench.loadNow(DRUMS);
        bench.tick(1);
        assertEquals(ESoundState.PLAYING, group.state());
        assertEquals(2, group.playedSeconds(), 1e-4f);
    }

    @Test
    void aFileThatFailsMeanwhileEndsThem() throws Exception {
        write();
        use(SoundBench.unloaded(folder, 3));
        bench.loadNow(BASE);
        bench.loadNow(DRUMS);
        ISoundGroup group = played(settings().loop());
        ToneDecoder.write(folder, DRUMS, "20 0");
        bench.unloadNow(DRUMS);
        bench.loadNow(DRUMS);
        bench.tick(TICK);
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(0, service.getUsedVoices());
        assertEquals(1, bench.problems.size(), bench.problems.toString());
        assertTrue(bench.problems.get(0).message().contains("its group ends"), bench.problems.get(0).message());
        bench.tick(TICK);
        assertEquals(List.of(), service.getGroups());
    }

    @Test
    void theEndOfTheEngineStopsThem() throws IOException {
        open(3);
        ISoundGroup group = played(settings().loop().acrossScenes());
        service.unload();
        assertEquals(ESoundState.ENDED, group.state());
        assertEquals(List.of(), service.getGroups());
    }

    @Test
    void aTickAllocatesNothing() throws IOException {
        open(4);
        ISoundGroup group = played(settings().loop());
        service.play(loop(1));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                group.setVolume(1, (i % 10) / 10f);
                bench.tick(TICK);
            }
        }, 2000);
        assertFalse(group.isVirtual());
    }
}
