package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The life of a sound: its delay, its pauses (by the game, with the time of the game), its scene, the loading of its
 * file, its reload, the fallback; on the device without output.
 */
@ExtendWith(BareEngineExtension.class)
class SoundLifeTest {
    private static final float TICK = 1f / 64;

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    @BeforeEach
    void open() throws IOException {
        use(new SoundBench(folder, 6));
    }

    private void use(SoundBench bench) {
        if (this.bench != null)
            this.bench.close();
        this.bench = bench;
        service = bench.service;
    }

    @AfterEach
    void close() {
        bench.close();
    }

    private static void assertState(ESoundState state, ISound sound) {
        assertEquals(state, sound.state());
    }

    private void noProblem() {
        assertEquals(List.of(), bench.problems);
    }

    private static SoundSettings under(String node) {
        return new SoundSettings(LONG).node(node);
    }

    // ---- The speed of the time of the game ----

    @Test
    void inASlowMotionTheSoundsOfANodeThatFollowsItAreLowerAndLonger() {
        assertFalse(service.setNodePitchFollowsGameTime("unknown", true));
        assertTrue(service.setNodePitchFollowsGameTime("noise", true));
        assertTrue(service.nodePitchFollowsGameTime("noise"));
        ISound world = service.play(under("noise").pitch(2));
        ISound menu = service.play(under(PLAIN));
        bench.tick(TICK);
        float worldAt = world.playedSeconds(), menuAt = menu.playedSeconds();

        // Seen by this tick, played so from the next one: those already launched too
        service.setGameSpeed(0.5f);
        bench.tick(TICK);
        worldAt += 2 * TICK;
        bench.tick(1);
        assertEquals(worldAt + 1, world.playedSeconds(), 1e-4f, "a pitch of 2 at half speed");
        assertEquals(menuAt + TICK + 1, menu.playedSeconds(), 1e-4f, "another node: as recorded");
        assertEquals(2, world.pitch(), "the pitch of the game is kept");

        // Stopped without a pause: very slow, never a pitch of 0, which no device plays
        service.setGameSpeed(0);
        bench.tick(TICK);
        for (float pitch : bench.device.pitches)
            assertTrue(pitch >= 0, "pitch " + pitch);
        assertState(ESoundState.PLAYING, world);

        service.setNodePitchFollowsGameTime("noise", false);
        bench.tick(TICK);
        float before = world.playedSeconds();
        bench.tick(1);
        assertEquals(before + 2, world.playedSeconds(), 1e-4f, "no longer followed: its own pitch");
        noProblem();
    }

    // A world slowed down or paused alone, an entity slowed down alone: their sounds under the nodes that follow the
    // time of the game, and only there
    @Test
    void aSoundFollowsItsOwnClockAndTheSpeedOfWhatMakesIt() {
        service.setNodePitchFollowsGameTime("noise", true);
        service.setNodeFollowsGameTime("noise", true);
        Clock world = Engine.current().time().game().child();
        ISound own = service.play(under("noise").clock(world));
        ISound menu = service.play(under(PLAIN).clock(world));
        ISound game = service.play(under("noise"));
        bench.tick(TICK);
        world.setScale(0.5f);
        own.setTimeScale(0.5f);
        bench.tick(TICK);
        float ownAt = own.playedSeconds(), menuAt = menu.playedSeconds(), gameAt = game.playedSeconds();
        bench.tick(1);
        assertEquals(ownAt + 0.25f, own.playedSeconds(), 1e-4f, "half of a world at half speed");
        assertEquals(menuAt + 1, menu.playedSeconds(), 1e-4f);
        assertEquals(gameAt + 1, game.playedSeconds(), 1e-4f);

        world.pause();
        bench.tick(TICK);
        assertState(ESoundState.PAUSED, own);
        assertState(ESoundState.PLAYING, menu);
        assertState(ESoundState.PLAYING, game);
        ISound late = service.play(under("noise").clock(world));
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, late);
        world.resume();
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, own);

        // Its time stands still, then goes on
        own.setTimeScale(0);
        game.setTimeScale(0);
        bench.tick(TICK);
        assertState(ESoundState.PAUSED, own);
        assertState(ESoundState.PAUSED, game);
        float heldAt = own.playedSeconds();
        bench.tick(1);
        assertEquals(heldAt, own.playedSeconds());
        own.setTimeScale(1);
        game.setTimeScale(1);
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, own);
        assertState(ESoundState.PLAYING, game);

        // The pause of the game holds it too: its clock follows this one
        Engine.current().time().game().pause();
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, own);
        assertState(ESoundState.PAUSED, game);
        Engine.current().time().game().resume();
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, own);
        assertState(ESoundState.PLAYING, game);
        assertThrows(IllegalArgumentException.class, () -> own.setTimeScale(-1));
        noProblem();
    }

    // ---- Delay, pause, end ----

    @Test
    void aDelayedSoundStartsAfterItsDelay() {
        ISound sound = service.play(settings(SECOND).delay(0.5f));
        bench.tick(0.25f);
        assertState(ESoundState.WAITING, sound);
        assertEquals(0, service.getUsedVoices());
        bench.tick(0.25f);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0, sound.playedSeconds());
    }

    @Test
    void aPausedSoundGivesItsVoiceAndGoesOnFromItsPosition() {
        ISound sound = service.play(settings(SECOND));
        bench.tick(TICK);
        bench.tick(0.25f);
        sound.pause();
        assertState(ESoundState.PAUSED, sound);
        assertEquals(0, service.getUsedVoices(), "at once");
        bench.tick(5);
        assertEquals(0.25f, sound.playedSeconds());
        assertEquals(List.of(sound), service.getSounds());

        sound.play();
        bench.tick(0.25f);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0.25f, sound.playedSeconds());
        assertEquals(1, service.getUsedVoices());
        bench.tick(0.25f);
        assertEquals(0.5f, sound.playedSeconds());
        sound.play();
        bench.tick(0.125f);
        assertEquals(0.625f, sound.playedSeconds(), "no effect on a sound that plays");
    }

    @Test
    void aWaitingSoundPausedKeepsTheRestOfItsDelay() {
        ISound sound = service.play(settings(SECOND).delay(0.5f));
        bench.tick(0.25f);
        sound.pause();
        bench.tick(5);
        assertState(ESoundState.PAUSED, sound);
        sound.play();
        assertState(ESoundState.WAITING, sound);
        bench.tick(0.25f);
        assertState(ESoundState.PLAYING, sound);
    }

    @Test
    void anEndedSoundPlaysAgainFromTheStartWithItsSettings() {
        ISound sound = service.play(settings(SECOND).delay(0.25f));
        sound.setVolume(0.5f).setPitch(2);
        bench.tick(0.25f);
        bench.tick(0.5f);
        assertState(ESoundState.ENDED, sound);
        assertEquals(List.of(), service.getSounds());
        sound.stop();
        sound.pause();
        assertState(ESoundState.ENDED, sound);
        sound.setVolume(0.25f);

        sound.play();
        assertEquals(List.of(sound), service.getSounds());
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0, sound.playedSeconds(), "without its delay");
        assertEquals(0.25f, bench.device.volumes[0]);
        assertEquals(2, bench.device.pitches[0]);

        // Ended and launched again before the tick: listed once
        sound.stop();
        sound.play();
        bench.tick(TICK);
        assertEquals(List.of(sound), service.getSounds());
    }

    // ---- Fade out ----

    private ISound fading(float seconds) {
        ISound sound = service.play(loop(0.5f));
        bench.tick(TICK);
        sound.stop(seconds);
        return sound;
    }

    @Test
    void aSoundFadesOutThenEnds() {
        ISound sound = fading(1);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0.5f, sound.finalVolume());
        for (float left : new float[]{0.75f, 0.5f, 0.25f}) {
            bench.tick(0.25f);
            assertState(ESoundState.PLAYING, sound);
            assertEquals(0.5f * left, bench.device.volumes[0], 1e-5f);
        }
        assertEquals(0.75f, sound.playedSeconds(), 1e-5f, "it still plays");
        bench.tick(0.25f);
        assertState(ESoundState.ENDED, sound);
        assertEquals(0, service.getUsedVoices());
        assertEquals(List.of(), service.getSounds());

        sound.play();
        bench.tick(TICK);
        assertEquals(0.5f, bench.device.volumes[0], "whole again");
        noProblem();
    }

    @Test
    void theShorterOfTwoFadesIsKept() {
        ISound sound = fading(1);
        bench.tick(0.5f);
        sound.stop(5);
        bench.tick(0.25f);
        assertEquals(0.125f, bench.device.volumes[0], 1e-5f, "not lengthened");

        ISound shortened = fading(10);
        bench.tick(5);
        assertEquals(0.25f, shortened.finalVolume(), 1e-5f);
        shortened.stop(0.5f);
        assertEquals(0.25f, shortened.finalVolume(), 1e-5f, "from its present volume");
        bench.tick(0.25f);
        assertEquals(0.125f, shortened.finalVolume(), 1e-5f);
        bench.tick(0.25f);
        assertState(ESoundState.ENDED, shortened);

        ISound cut = fading(10);
        cut.stop();
        assertState(ESoundState.ENDED, cut);
    }

    @Test
    void playAndRestartCancelAFade() {
        ISound sound = fading(1);
        bench.tick(0.5f);
        sound.play();
        assertEquals(0.5f, sound.finalVolume());
        bench.tick(2);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(2.5f, sound.playedSeconds(), 1e-5f, "it kept its position");

        sound.stop(1);
        bench.tick(0.5f);
        sound.restart();
        bench.tick(TICK);
        assertEquals(0, sound.playedSeconds());
        assertEquals(0.5f, bench.device.volumes[0]);
        bench.tick(2);
        assertState(ESoundState.PLAYING, sound);
    }

    @Test
    void aSoundThatIsNotHeardYetOrIsHeldEndsAtOnce() {
        ISound none = fading(0);
        assertState(ESoundState.ENDED, none);

        ISound launched = service.play(loop(1));
        launched.stop(1);
        assertState(ESoundState.ENDED, launched);
        ISound delayed = service.play(loop(1).delay(5));
        bench.tick(TICK);
        delayed.stop(1);
        assertState(ESoundState.ENDED, delayed);

        ISound paused = service.play(loop(1));
        bench.tick(TICK);
        paused.pause();
        paused.stop(1);
        assertState(ESoundState.ENDED, paused);

        service.setNodeFollowsGameTime("noise", true);
        ISound held = service.play(under("noise"));
        ISound fades = service.play(under("noise"));
        bench.tick(TICK);
        fades.stop(1);
        bench.tick(true, TICK);
        assertState(ESoundState.ENDED, fades);
        held.stop(1);
        assertState(ESoundState.ENDED, held);
        assertEquals(0, service.getUsedVoices());
    }

    // What pauses then resumes every sound (a menu) does not bring back one that was ending
    @Test
    void aSoundPausedWhileItFadesEnds() {
        ISound sound = fading(1);
        bench.tick(0.25f);
        for (ISound playing : service.getSounds())
            playing.pause();
        assertState(ESoundState.ENDED, sound);
        assertEquals(0, service.getUsedVoices());
        bench.tick(TICK);
        assertEquals(List.of(), service.getSounds());
        noProblem();
    }

    @Test
    void aVirtualSoundEndsAtTheTimeOfItsFade() {
        ISound sound = service.play(loop(0));
        bench.tick(TICK);
        assertTrue(sound.isVirtual());
        sound.stop(0.5f);
        bench.tick(0.25f);
        assertState(ESoundState.PLAYING, sound);
        bench.tick(0.25f);
        assertState(ESoundState.ENDED, sound);
    }

    @Test
    void theEndOfTheSceneCutsAFade() {
        ISound sound = fading(5);
        service.stopSoundsOf("scene");
        assertState(ESoundState.ENDED, sound);
        assertEquals(0, service.getUsedVoices());
    }

    @Test
    void aFadeThatMeansNothingIsRefused() {
        ISound sound = service.play(loop(1));
        bench.tick(TICK);
        for (float bad : new float[]{-1, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> sound.stop(bad));
        bench.tick(1);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(1, sound.finalVolume());
    }

    @Test
    void restartGoesBackToTheStartWhateverTheState() {
        ISound sound = service.play(settings(SECOND).delay(10));
        sound.restart();
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, sound);
        bench.tick(0.5f);
        sound.restart();
        bench.tick(TICK);
        assertEquals(0, sound.playedSeconds());
        sound.pause();
        sound.restart();
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(1, service.getUsedVoices());
    }

    // ---- The time of the game ----

    @Test
    void theSoundsOfTheNodesThatFollowTheGamePauseWithIt() {
        assertTrue(service.setNodeFollowsGameTime("noise", true));
        assertFalse(service.setNodeFollowsGameTime("unknown", true));
        assertTrue(service.nodeFollowsGameTime("noise"));
        assertFalse(service.nodeFollowsGameTime("music"));
        assertFalse(service.nodeFollowsGameTime("global"));
        assertFalse(service.nodeFollowsGameTime(null));

        ISound noise = service.play(under("noise"));
        ISound music = service.play(under("music"));
        service.playOnce(bench.data(SECOND), "noise", 1);
        bench.tick(TICK);
        assertEquals(3, service.getUsedVoices());

        bench.tick(true, 0.5f);
        assertState(ESoundState.PAUSED, noise);
        assertState(ESoundState.PLAYING, music);
        assertEquals(1, service.getUsedVoices(), "the sound played once too");
        bench.tick(true, 0.5f);
        assertEquals(0.5f, noise.playedSeconds());

        // Launched during the pause: plays
        ISound started = service.play(under("noise"));
        bench.tick(true, TICK);
        assertState(ESoundState.PLAYING, started);

        bench.tick(false, 0.25f);
        assertState(ESoundState.PLAYING, noise);
        assertEquals(4, service.getUsedVoices());
        bench.tick(false, 0.25f);
        assertEquals(0.75f, noise.playedSeconds());
        bench.tick(false, 0.25f);
        assertEquals(3, service.getUsedVoices(), "the sound played once ended after its second");
    }

    // The scene pauses the game, then plays the click of its menu, before the tick of the sounds
    @Test
    void aSoundLaunchedInTheTickOfThePausePlays() {
        service.setNodeFollowsGameTime("noise", true);
        ISound before = service.play(under("noise"));
        bench.tick(TICK);
        bench.gamePaused = true;
        ISound click = service.play(under("noise"));
        service.playOnce(bench.data(SECOND), "noise", 1);
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, before);
        assertState(ESoundState.PLAYING, click);
        assertEquals(2, service.getUsedVoices(), "the sound played once too");

        // The next pause holds it
        bench.tick(false, TICK);
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, click);
        assertEquals(0, service.getUsedVoices());
    }

    @Test
    void aNodeLeadsItsDescendants() {
        service.setNodeFollowsGameTime("global", true);
        assertTrue(service.nodeFollowsGameTime("music"));
        ISound music = service.play(under("music"));
        bench.tick(TICK);
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, music);
        service.setNodeFollowsGameTime("global", false);
        assertFalse(service.nodeFollowsGameTime("music"));
        bench.tick(false, TICK);
        assertState(ESoundState.PLAYING, music);
    }

    // The same node for every way to play it: sfx if the project has it, otherwise the root
    @Test
    void aSoundWhoseNodeIsNotGivenIsUnderTheDefaultOne() {
        ISound sound = service.play(SECOND);
        assertEquals("global", sound.node());
        assertEquals("global", service.play(under(null)).node());
        service.playOnce(bench.data(SECOND), null, 1);
        bench.tick(TICK);
        assertEquals(0.7f, sound.finalVolume());
        assertEquals(List.of(0.7f, 0.7f, 0.7f), List.of(bench.device.volumes[0], bench.device.volumes[1],
                bench.device.volumes[2]));
        service.setNodeFollowsGameTime("global", true);
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, sound);
        assertEquals(0, service.getUsedVoices(), "the sound played once too");

        service.changeGain("global", 0);
        service.playOnce(bench.data(SECOND), null, 1);
        bench.tick(false, TICK);
        assertEquals(0, service.getUsedVoices());

        assertEquals("sfx", new GainTree(new JSONObject("{\"all\": {\"value\": 1, \"sfx\": {\"value\": 1}}}"))
                .defaultNode());
        assertEquals("all", new GainTree(new JSONObject("{\"all\": {\"value\": 1}}")).defaultNode());
        assertNull(new GainTree(null).defaultNode());
    }

    // The end of one pause does not end the other
    @Test
    void thePauseOfTheGameAndTheOneOfTheSoundAreIndependent() {
        service.setNodeFollowsGameTime("noise", true);
        ISound pausedBefore = service.play(under("noise"));
        ISound pausedMeanwhile = service.play(under("noise"));
        ISound resumedMeanwhile = service.play(under("noise"));
        ISound stopped = service.play(under("noise"));
        bench.tick(TICK);
        pausedBefore.pause();
        resumedMeanwhile.pause();
        bench.tick(true, TICK);
        pausedMeanwhile.pause();
        resumedMeanwhile.play();
        stopped.stop();
        bench.tick(true, TICK);
        assertState(ESoundState.PAUSED, resumedMeanwhile);

        bench.tick(false, TICK);
        assertState(ESoundState.PAUSED, pausedBefore);
        assertState(ESoundState.PAUSED, pausedMeanwhile);
        assertState(ESoundState.PLAYING, resumedMeanwhile);
        assertState(ESoundState.ENDED, stopped);
    }

    @Test
    void theDelayOfAWaitingSoundStopsWithTheGame() {
        service.setNodeFollowsGameTime("noise", true);
        ISound noise = service.play(under("noise").delay(0.5f));
        ISound music = service.play(under("music").delay(0.5f));
        bench.tick(TICK);
        bench.tick(true, TICK);
        ISound started = service.play(under("noise").delay(0.5f));
        bench.tick(true, 1);
        assertState(ESoundState.WAITING, noise);
        assertState(ESoundState.PLAYING, music);
        assertState(ESoundState.PLAYING, started);
        bench.tick(false, 0.5f);
        assertState(ESoundState.PLAYING, noise);
    }

    // ---- The scene ----

    @Test
    void theSoundsOfASceneStopWithIt() {
        ISound playing = service.play(under("music").loop());
        ISound paused = service.play(under("music"));
        ISound waiting = service.play(under("music").delay(10));
        service.playOnce(bench.data(SECOND), PLAIN, 1);
        ISound music = service.play(under("music").loop().acrossScenes());
        bench.owner = "other scene";
        ISound other = service.play(under("music"));
        bench.tick(TICK);
        paused.pause();
        assertEquals(4, service.getUsedVoices());

        service.stopSoundsOf("scene");
        assertState(ESoundState.ENDED, playing);
        assertState(ESoundState.ENDED, paused);
        assertState(ESoundState.ENDED, waiting);
        assertState(ESoundState.PLAYING, music);
        assertState(ESoundState.PLAYING, other);
        assertEquals(2, service.getUsedVoices(), "at once, the sound played once too");
        bench.tick(TICK);
        assertEquals(List.of(music, other), service.getSounds());

        // Played again: it belongs to the scene of this launch
        playing.play();
        service.stopSoundsOf("scene");
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, playing);
        service.stopSoundsOf("other scene");
        assertState(ESoundState.ENDED, playing);
        assertThrows(NullPointerException.class, () -> service.stopSoundsOf(null));
    }

    @Test
    void aSoundAcrossScenesKeepsItsFileUntilItsEnd() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(SECOND);
        ISound music = service.play(settings(SECOND).acrossScenes());
        ISound twice = service.play(settings(SECOND).acrossScenes());
        bench.tick(TICK);
        SoundData data = bench.data(SECOND);

        // The batch of its scene goes
        service.stopSoundsOf("scene");
        bench.unloadNow(SECOND);
        assertTrue(data.isLoaded());
        bench.tick(0.5f);
        assertEquals(0.5f, music.playedSeconds());
        twice.stop();
        bench.pump();
        assertTrue(data.isLoaded(), "one owner per sound");

        music.restart();
        bench.tick(TICK);
        bench.tick(1);
        bench.pump();
        assertState(ESoundState.ENDED, music);
        assertFalse(data.isLoaded());

        // Loads its file itself
        music.play();
        bench.pump();
        bench.tick(TICK);
        assertState(ESoundState.PLAYING, music);
        service.unload();
        bench.pump();
        assertFalse(data.isLoaded());
        assertEquals(List.of(), service.getSounds());
        noProblem();
    }

    // ---- The file ----

    @Test
    void aSoundWaitsForItsFileThenStartsAtItsStart() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        ISound sound = service.play(settings(SECOND));
        service.playOnce(bench.data(SECOND), PLAIN, 1);
        bench.resources.reference(SoundData.class, SECOND, "test");
        bench.tick(0.5f);
        assertState(ESoundState.WAITING, sound);
        assertFalse(sound.playsFallback());
        noProblem();
        bench.pump();
        bench.tick(0.5f);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0, sound.playedSeconds());
        assertEquals(1, service.getUsedVoices(), "the sound played once is not waited for");
    }

    @Test
    void aSoundPlayedOnceWhoseFileIsUnloadedBeforeTheTickIsForgotten() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(SECOND);
        service.playOnce(bench.data(SECOND), PLAIN, 1);
        bench.unloadNow(SECOND);
        bench.tick(TICK);
        bench.loadNow(SECOND);
        bench.tick(TICK);
        assertEquals(0, service.getUsedVoices());
        noProblem();
    }

    @Test
    void aSoundWhoseFileNothingLoadsIsReported() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        bench.play(3, settings(SECOND));
        bench.tick(TICK);
        bench.tick(TICK);
        assertEquals(1, bench.problems.size());
        assertTrue(bench.problems.get(0).message().contains(SECOND));
    }

    @Test
    void anUnknownNameAndAFileThatFailsPlayTheFallback() throws Exception {
        Files.writeString(folder.resolve("sounds/broken.wav"), "not a sound");
        use(new SoundBench(folder, 4));
        ISound unknown = service.play(settings("absent"));
        ISound broken = service.play(settings("broken").acrossScenes());
        ISound right = service.play(settings(SECOND));
        bench.tick(TICK);
        for (ISound sound : List.of(unknown, broken)) {
            assertState(ESoundState.PLAYING, sound);
            assertTrue(sound.playsFallback());
        }
        assertFalse(right.playsFallback());
        service.playOnce(bench.data("broken"), PLAIN, 1);
        bench.tick(TICK);
        assertEquals(4, service.getUsedVoices(), "the sound played once beeps too");
        // The beep lasts a quarter of a second
        bench.tick(0.25f);
        assertState(ESoundState.ENDED, unknown);
        assertState(ESoundState.PLAYING, right);
        assertEquals(1, service.getUsedVoices());
    }

    @Test
    void aReloadedSoundGoesOnAtItsPositionInTheNewVersion() throws Exception {
        ISound music = service.play(settings(LONG).loop());
        ISound second = service.play(settings(LONG));
        service.playOnce(bench.data(LONG), PLAIN, 1);
        bench.tick(TICK);
        bench.tick(5);
        SoundBench.write(folder, LONG, 4);
        SoundData data = bench.data(LONG);
        int buffer = data.getBufferId();
        bench.resources.reload(data);
        bench.pump();
        assertNotEquals(buffer, data.getBufferId());
        assertEquals(4, data.duration());
        assertEquals(0, service.getUsedVoices(), "the old buffer is let go before its deletion");
        assertState(ESoundState.WAITING, music);

        bench.tick(TICK);
        assertState(ESoundState.PLAYING, music);
        assertEquals(1, music.playedSeconds(), "5 s in a loop of 4 s");
        assertState(ESoundState.ENDED, second);
        assertEquals(1, service.getUsedVoices(), "the sound played once ends");
        noProblem();
    }

    // A room left whose files are unloaded at once, while its loops still fade out
    @Test
    void aSoundUnloadedWhileItFadesEndsWithoutAWarning() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(LONG);
        ISound sound = service.play(loop(1));
        bench.tick(TICK);
        sound.stop(1);
        bench.unloadNow(LONG);
        bench.tick(TICK);
        assertState(ESoundState.ENDED, sound);
        noProblem();
    }

    @Test
    void aSoundUnloadedWhilePlayingWaitsForItsFile() throws Exception {
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(SECOND);
        ISound sound = service.play(settings(SECOND));
        bench.tick(TICK);
        bench.tick(0.25f);
        bench.unloadNow(SECOND);
        bench.tick(5);
        assertState(ESoundState.WAITING, sound);
        bench.loadNow(SECOND);
        bench.tick(5);
        assertState(ESoundState.PLAYING, sound);
        assertEquals(0.25f, sound.playedSeconds());
    }
}
