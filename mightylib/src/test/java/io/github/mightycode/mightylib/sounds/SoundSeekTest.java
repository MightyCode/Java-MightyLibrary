package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.sound.SoundData;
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

/** A position in a sound asked by the game (seek, startAt), in each state of its life; on the device without output. */
@ExtendWith(BareEngineExtension.class)
class SoundSeekTest {
    private static final float TICK = 1f / 64;
    // 20 s, a loop from 5 to 15
    private static final String MUSIC = "music";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    @BeforeEach
    void open() throws IOException {
        ToneDecoder.write(folder, MUSIC, 20, 5, 15);
        SoundBench.describe(folder, "described", "{\"variants\": [\"" + LONG + "\"]}");
        use(new SoundBench(folder, 2));
    }

    private void use(SoundBench made) {
        if (bench != null)
            bench.close();
        bench = made;
        service = made.service;
    }

    @AfterEach
    void close() {
        bench.close();
        assertEquals(List.of(), bench.problems);
    }

    private ISound playing(SoundSettings settings) {
        ISound sound = service.play(settings);
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, sound.state());
        return sound;
    }

    private static void assertAt(float seconds, ISound sound) {
        assertEquals(seconds, sound.playedSeconds(), 1e-5);
    }

    @Test
    void aSoundThatPlaysGoesOnFromThere() {
        for (String name : List.of(LONG, MUSIC)) {
            ISound sound = playing(settings(name).volume(0.5f).pitch(2));
            int plays = bench.device.plays;
            assertSame(sound, sound.seek(7));
            assertAt(7, sound);
            assertEquals(plays + 1, bench.device.plays);
            assertEquals(0.5f, bench.device.volumes[0]);
            assertEquals(2, bench.device.pitches[0]);
            bench.tick(1);
            assertAt(9, sound);
            sound.seek(1);
            bench.tick(0.5f);
            assertAt(2, sound);
            assertEquals(1, service.getUsedVoices(), "the same voice");
            sound.stop();
            bench.tick(TICK);
        }
    }

    @Test
    void pastTheEndALoopGoesOnAndAnotherSoundEnds() {
        ISound loop = playing(settings(LONG).loop());
        loop.seek(23);
        assertAt(3, loop);
        ISound music = playing(settings(MUSIC).loop());
        music.seek(18);
        assertAt(8, music);
        music.seek(15);
        assertAt(5, music);
        // What follows its loop, once it no longer loops
        music.setLoop(false);
        music.seek(18);
        assertAt(18, music);
        bench.tick(1);
        assertAt(19, music);
        assertEquals(ESoundState.PLAYING, music.state());

        music.seek(20);
        assertEquals(ESoundState.ENDED, music.state());
        assertAt(20, music);
        assertEquals(1, service.getUsedVoices());
        bench.tick(TICK);
        music.seek(3);
        assertEquals(ESoundState.ENDED, music.state(), "nothing on an ended sound");
        assertAt(20, music);
    }

    // The loop just asked, and the position in it, before the tick that sends it to the voice
    @Test
    void theLoopChangedInTheSameTickCounts() {
        ISound sound = playing(settings(LONG));
        sound.setLoop(true).seek(12);
        assertAt(2, sound);
        bench.tick(9);
        assertAt(1, sound);
        assertEquals(ESoundState.PLAYING, sound.state());
    }

    @Test
    void aPausedSoundGoesOnFromThereWhenItPlays() {
        ISound sound = playing(settings(LONG));
        sound.pause();
        sound.seek(4);
        bench.tick(1);
        assertAt(4, sound);
        assertEquals(ESoundState.PAUSED, sound.state());
        assertEquals(0, service.getUsedVoices());
        sound.play();
        bench.tick(1);
        assertAt(4, sound);
        bench.tick(0.5f);
        assertAt(4.5f, sound);

        sound.pause();
        sound.seek(10);
        assertEquals(ESoundState.ENDED, sound.state());
    }

    @Test
    void aSoundHeldByThePauseOfTheGameDoesTheSame() {
        service.setNodeFollowsGameTime(PLAIN, true);
        ISound sound = playing(settings(LONG));
        bench.tick(true, 1);
        sound.seek(6);
        bench.tick(true, 1);
        assertAt(6, sound);
        bench.tick(false, 1);
        assertAt(6, sound);
        bench.tick(false, 1);
        assertAt(7, sound);
    }

    @Test
    void aSoundThatWaitsStartsThere() throws IOException, InterruptedException {
        ISound delayed = service.play(settings(LONG).delay(1));
        delayed.seek(3);
        assertAt(3, delayed);
        bench.tick(0.5f);
        assertEquals(ESoundState.WAITING, delayed.state());
        bench.tick(0.5f);
        assertEquals(ESoundState.PLAYING, delayed.state());
        assertAt(3, delayed);
        bench.tick(1);
        assertAt(4, delayed);

        use(SoundBench.unloaded(folder, 2));
        bench.resources.reference(SoundData.class, LONG, "test");
        ISound sound = service.play(settings(LONG));
        bench.tick(TICK);
        sound.seek(8);
        bench.tick(TICK);
        assertAt(8, sound);
        bench.pump();
        bench.tick(TICK);
        assertEquals(ESoundState.PLAYING, sound.state());
        assertAt(8, sound);

        // Its file is read again
        bench.unloadNow(LONG);
        assertEquals(ESoundState.WAITING, sound.state());
        sound.seek(2);
        bench.loadNow(LONG);
        bench.tick(TICK);
        assertAt(2, sound);
        sound.stop();
    }

    // Its variant is drawn when it starts: the position is the one in the variant
    @Test
    void aDescribedSoundStartsAtThePositionAsked() {
        ISound sound = service.play(settings("described").startAt(6));
        assertAt(6, sound);
        bench.tick(TICK);
        assertEquals(LONG, sound.variant());
        assertAt(6, sound);
        sound.seek(1);
        bench.tick(1);
        assertAt(2, sound);
    }

    @Test
    void aVirtualSoundComesBackAtThePositionAsked() {
        ISound sound = playing(settings(MUSIC).loop());
        sound.setVolume(0);
        bench.tick(1);
        assertTrue(sound.isVirtual());
        sound.seek(14);
        bench.tick(0.5f);
        assertAt(14.5f, sound);
        bench.tick(1);
        assertAt(5.5f, sound);
        sound.setVolume(1);
        bench.tick(0.5f);
        assertAt(6, sound);
        assertFalse(sound.isVirtual());
        bench.tick(1);
        assertAt(7, sound);
    }

    @Test
    void aFadeOutGoesOn() {
        ISound sound = playing(settings(LONG));
        sound.stop(1);
        bench.tick(0.5f);
        sound.seek(8);
        bench.tick(0.25f);
        assertAt(8.25f, sound);
        assertEquals(0.25f, sound.finalVolume(), 1e-5);
        bench.tick(0.25f);
        assertEquals(ESoundState.ENDED, sound.state());
    }

    // As the delay: the first time only
    @Test
    void theStartOfTheSettingsIsForTheFirstTime() {
        SoundSettings settings = settings(LONG).startAt(9);
        ISound sound = service.play(settings);
        bench.tick(TICK);
        assertAt(9, sound);
        bench.tick(0.5f);
        assertAt(9.5f, sound);
        bench.tick(1);
        assertEquals(ESoundState.ENDED, sound.state());
        sound.play();
        bench.tick(TICK);
        assertAt(0, sound);
        sound.seek(4);
        sound.restart();
        assertAt(0, sound);
        bench.tick(TICK);
        assertAt(0, sound);

        ISound loop = service.play(settings(MUSIC).loop().startAt(17).delay(1));
        bench.tick(1);
        assertAt(7, loop);
        ISound over = service.play(settings(LONG).startAt(11));
        bench.tick(TICK);
        assertEquals(ESoundState.ENDED, over.state());
        // The settings are used again as they are
        ISound again = service.play(settings);
        bench.tick(TICK);
        assertAt(9, again);
    }

    // It can't go unnoticed
    @Test
    void theBeepOfASoundThatFailedIsHeardFromItsStart() {
        ISound sound = service.play(settings("unknown").startAt(5));
        bench.tick(TICK);
        assertTrue(sound.playsFallback());
        assertEquals(ESoundState.PLAYING, sound.state());
        assertAt(0, sound);
    }

    @Test
    void aSoundTheDeviceRefusesEnds() {
        ISound sound = playing(settings(LONG));
        bench.device.refusesToPlay = true;
        sound.seek(3);
        assertEquals(ESoundState.ENDED, sound.state());
        assertEquals(0, service.getUsedVoices());
    }

    @Test
    void aPositionThatMeansNothingIsRefused() {
        ISound sound = playing(settings(LONG));
        for (float bad : new float[]{-0.1f, Float.NaN, Float.POSITIVE_INFINITY})
            assertThrows(IllegalArgumentException.class, () -> sound.seek(bad));
        assertEquals(ESoundState.PLAYING, sound.state());
    }
}
