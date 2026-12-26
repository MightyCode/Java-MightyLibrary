package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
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

/**
 * Which sounds have the voices of the device: the budget, the order in which the voices are given up, the sounds
 * without voice whose time goes on, and what the voices are told. Two voices, on the device without output.
 */
@ExtendWith(BareEngineExtension.class)
class SoundVoicesTest {
    private static final float TICK = 1f / 64;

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

    private static void assertHeard(ISound sound) {
        assertEquals(ESoundState.PLAYING, sound.state());
        assertFalse(sound.isVirtual(), "has a voice");
    }

    private static void assertVirtual(ISound sound) {
        assertEquals(ESoundState.PLAYING, sound.state());
        assertTrue(sound.isVirtual(), "has no voice");
    }

    private void noProblem() {
        assertEquals(List.of(), bench.problems);
    }

    @Test
    void aSoundPlaysFromTheNextTickToItsEnd() {
        ISound sound = service.play(settings(SECOND));
        assertEquals(ESoundState.WAITING, sound.state());
        assertFalse(sound.isVirtual());
        bench.tick(TICK);
        assertHeard(sound);
        assertEquals(0, sound.playedSeconds());
        assertEquals(List.of(sound), service.getSounds());

        bench.tick(0.75f);
        assertEquals(0.75f, sound.playedSeconds());
        bench.tick(0.25f);
        assertEquals(ESoundState.ENDED, sound.state());
        assertEquals(1, sound.playedSeconds());
        assertEquals(0, service.getUsedVoices());
        assertEquals(List.of(), service.getSounds());
        noProblem();
    }

    @Test
    void theVoicesNeverExceedTheBudgetAndTheRestIsVirtual() {
        bench.play(5, loop(1));
        for (int i = 0; i < 6; ++i)
            service.playOnce(bench.data(SHORT), PLAIN, 0.5f);
        bench.tick(TICK);
        assertEquals(2, service.getVoices());
        assertEquals(2, service.getUsedVoices());
        assertEquals(3, service.getVirtualSounds());
        assertEquals(6, service.getDroppedSounds(), "less loud and short");
        assertEquals(5, service.getSounds().size(), "the sounds played once are not listed");
    }

    // The priority, then the volume heard, then the age
    @Test
    void theLeastImportantSoundGivesItsVoice() {
        ISound low = service.play(loop(1).priority(ESoundPriority.LOW));
        ISound quiet = service.play(loop(0.2f));
        bench.tick(TICK);
        assertHeard(low);
        assertHeard(quiet);

        ISound loud = service.play(loop(0.5f));
        bench.tick(TICK);
        assertVirtual(low);
        assertHeard(quiet);
        assertHeard(loud);

        ISound equal = service.play(loop(0.5f));
        bench.tick(TICK);
        assertVirtual(quiet);
        assertHeard(loud);
        assertHeard(equal);

        ISound newest = service.play(loop(0.5f));
        bench.tick(TICK);
        assertVirtual(loud);
        assertHeard(equal);
        assertHeard(newest);

        ISound high = service.play(loop(0.01f).priority(ESoundPriority.HIGH));
        bench.tick(TICK);
        assertVirtual(equal);
        assertHeard(newest);
        assertHeard(high);
    }

    @Test
    void theGainOfTheNodeCountsInTheVolumeHeard() {
        ISound noise = service.play(new SoundSettings(LONG).loop().node("noise").volume(0.8f));
        ISound plain = service.play(loop(0.5f));
        bench.tick(TICK);
        assertEquals(0.8f * 0.7f * 0.7f, noise.finalVolume(), 1e-6);
        ISound newer = service.play(loop(0.45f));
        bench.tick(TICK);
        assertVirtual(noise);
        assertHeard(plain);
        assertHeard(newer);
        assertTrue(service.changeGain("global", 1));
        assertEquals(0.8f * 0.7f, noise.finalVolume(), 1e-6);
        assertFalse(service.changeGain("absent", 1));
    }

    @Test
    void theGainOfANodeStaysFromZeroToOne() {
        assertEquals(4, service.getGainNodes().size());
        assertEquals(1, service.getNodeGain("absent"));
        assertFalse(service.changeGain("noise", 0.7f), "it has this gain");
        assertTrue(service.changeGain("global", 2));
        assertEquals(1, service.getNodeGain("global"));
        assertEquals(0.7f, service.getNodeGain("noise"));
        assertTrue(service.changeGain("global", -1));
        assertEquals(0, service.getNodeGain("noise"));
        assertThrows(IllegalArgumentException.class, () -> service.changeGain("global", Float.NaN));
        assertEquals(0, service.getNodeGain("global"));
    }

    // About as loud: no exchange; clearly louder: the voice comes back
    @Test
    void twoCloseSoundsDoNotExchangeAVoiceAtEachTick() {
        ISound first = service.play(loop(0.5f));
        bench.play(2, loop(0.5f));
        bench.tick(TICK);
        assertVirtual(first);
        int plays = bench.device.plays;
        for (int i = 0; i < 20; ++i) {
            first.setVolume(i % 2 == 0 ? 0.6f : 0.5f);
            bench.tick(TICK);
        }
        assertEquals(plays, bench.device.plays);
        first.setVolume(0.7f);
        bench.tick(TICK);
        assertHeard(first);
    }

    @Test
    void aLoopWithoutVoiceComesBackAtItsPosition() {
        ISound music = service.play(loop(0.5f));
        bench.tick(TICK);
        bench.tick(1);
        List<ISound> louder = bench.play(2, loop(1));
        bench.tick(1);
        assertVirtual(music);
        assertEquals(2, music.playedSeconds());
        bench.tick(9.5f);
        assertEquals(1.5f, music.playedSeconds(), "its end passed in silence");

        louder.get(0).stop();
        bench.tick(0.5f);
        assertHeard(music);
        assertEquals(2, music.playedSeconds());
        bench.tick(0.25f);
        assertEquals(2.25f, music.playedSeconds(), "read on its voice, started at its position");
    }

    @Test
    void aShortSoundWithoutVoiceIsDroppedButEndsOnTime() {
        ISound shot = service.play(settings(SECOND).volume(0.5f));
        bench.tick(TICK);
        bench.tick(0.25f);
        List<ISound> louder = bench.play(2, loop(1));
        bench.tick(0.25f);
        assertVirtual(shot);
        assertEquals(1, service.getDroppedSounds());
        louder.get(0).stop();
        bench.tick(0.25f);
        assertVirtual(shot);
        assertEquals(1, service.getDroppedSounds(), "counted once");
        bench.tick(0.25f);
        assertEquals(ESoundState.ENDED, shot.state());

        shot.play();
        bench.tick(TICK);
        assertHeard(shot);
    }

    @Test
    void theSettingsTurnThisChoiceAround() {
        ISound dialogue = service.play(settings(SECOND).volume(0.5f).resumable(true));
        ISound loop = service.play(loop(0.5f).resumable(false));
        bench.tick(TICK);
        List<ISound> louder = bench.play(2, loop(1));
        bench.tick(0.5f);
        assertVirtual(dialogue);
        assertVirtual(loop);
        for (ISound sound : louder)
            sound.stop();
        bench.tick(0.25f);
        assertHeard(dialogue);
        assertEquals(0.75f, dialogue.playedSeconds());
        assertVirtual(loop);
    }

    @Test
    void aSoundAtZeroNeedsNoVoiceAndComesBackWithItsVolume() {
        ISound shot = service.play(settings(SECOND));
        bench.tick(TICK);
        shot.setVolume(0);
        bench.tick(0.25f);
        assertVirtual(shot);
        assertEquals(0, service.getUsedVoices());
        shot.setVolume(1);
        bench.tick(0.25f);
        assertHeard(shot);
        assertEquals(0.5f, shot.playedSeconds());
        assertEquals(0, service.getDroppedSounds());

        service.playOnce(bench.data(SHORT), PLAIN, 0);
        bench.tick(TICK);
        assertEquals(1, service.getUsedVoices(), "ignored");
        assertEquals(0, service.getVirtualSounds());
    }

    @Test
    void aNodeThePlayerMutesNeedsNoVoice() {
        ISound sound = service.play(loop(1));
        service.setNodeVolume(PLAIN, 0);
        // A gain of the game on its way up changes nothing to it
        service.changeGain(PLAIN, 0);
        service.changeGain(PLAIN, 1, 10);
        service.playOnce(bench.data(SHORT), PLAIN, 1);
        bench.tick(0.25f);
        assertVirtual(sound);
        assertEquals(0, service.getUsedVoices());
        assertEquals(1, service.getVirtualSounds(), "the short one is not played");

        service.setNodeVolume(PLAIN, 0.5f);
        service.changeGain(PLAIN, 1);
        bench.tick(0.25f);
        assertHeard(sound);
        assertEquals(0.5f, sound.finalVolume());
        assertEquals(0.25f, sound.playedSeconds());
    }

    @Test
    void theMasterVolumeCountsForEverySound() {
        ISound free = service.play(loop(1));
        bench.tick(TICK);
        service.setMasterVolume(0.25f);
        assertEquals(0.25f, free.finalVolume());
        bench.tick(TICK);
        assertHeard(free);

        service.setMasterVolume(0);
        service.playOnce(bench.data(SHORT), PLAIN, 1);
        bench.tick(TICK);
        assertVirtual(free);
        assertEquals(1, service.getVirtualSounds());

        service.setMasterVolume(1);
        bench.tick(TICK);
        assertHeard(free);
    }

    @Test
    void theSoundsGoOnInSilenceWithoutFocus() {
        ISound sound = service.play(loop(1));
        bench.focused = false;
        bench.tick(0.25f);
        assertHeard(sound);

        service.setMutedWithoutFocus(true);
        bench.tick(0.25f);
        assertVirtual(sound);
        assertEquals(0, sound.finalVolume());

        bench.focused = true;
        bench.tick(0.25f);
        assertHeard(sound);
        assertEquals(0.5f, sound.playedSeconds());

        bench.focused = false;
        bench.tick(0.25f);
        assertVirtual(sound);
        service.setMutedWithoutFocus(false);
        bench.tick(0.25f);
        assertHeard(sound);
    }

    @Test
    void aSoundThatAlwaysPlaysKeepsItsVoice() {
        SoundSettings always = loop(0.1f).priority(ESoundPriority.ALWAYS);
        List<ISound> first = bench.play(2, always);
        bench.tick(TICK);
        ISound high = service.play(loop(1).priority(ESoundPriority.HIGH));
        bench.tick(TICK);
        assertHeard(first.get(0));
        assertHeard(first.get(1));
        assertVirtual(high);
        noProblem();

        ISound third = service.play(always.volume(1));
        bench.tick(TICK);
        bench.tick(TICK);
        assertVirtual(third);
        assertEquals(1, bench.problems.size(), "one WARNING");
        first.get(0).stop();
        bench.tick(TICK);
        assertHeard(third);
        assertVirtual(high);
    }

    @Test
    void theVoicesAreToldOnlyWhatChanges() {
        ISound sound = service.play(settings(LONG).pitch(2).position(25, 0));
        bench.tick(TICK);
        assertEquals(0.5f * ISoundService.DEFAULT_PAN_STRENGTH, bench.device.pans[0]);
        assertEquals(0.75f, bench.device.volumes[0]);
        assertEquals(2, bench.device.pitches[0]);
        int changes = bench.device.changes;
        bench.tick(0.5f);
        assertEquals(1, sound.playedSeconds());
        assertEquals(changes, bench.device.changes);

        sound.setPitch(0.5f).setVolume(0.25f).setPosition(-50, 0).setRange(500).setFullVolumeRadius(60)
                .setPanWidth(100).setFalloff(ISoundFalloff.QUADRATIC).setLoop(true);
        bench.tick(0);
        assertEquals(changes + 4, bench.device.changes, "volume, pitch, loop, pan");
        assertEquals(0.25f, bench.device.volumes[0]);
        assertEquals(-0.5f * ISoundService.DEFAULT_PAN_STRENGTH, bench.device.pans[0]);
        bench.tick(1);
        assertEquals(1.5f, sound.playedSeconds());
        assertThrows(IllegalArgumentException.class, () -> sound.setPitch(0));
        assertThrows(IllegalArgumentException.class, () -> sound.setVolume(Float.NaN));
    }

    @Test
    void aDeviceWithFewerVoicesReducesTheBudget() throws IOException {
        RecordingSoundDevice device = new RecordingSoundDevice();
        device.maxVoices = 3;
        SoundService small = new SoundService(bench.resources, null, device, 32);
        assertEquals(3, small.getVoices());
        assertEquals(1, bench.problems.size());
        // Refused: the device given is closed
        RecordingSoundDevice unused = new RecordingSoundDevice();
        assertThrows(IllegalArgumentException.class, () -> new SoundService(bench.resources, null, unused, 0));
        assertTrue(unused.terminated);
    }

    @Test
    void aSoundTheDeviceRefusesEnds() {
        bench.device.refusesToPlay = true;
        ISound sound = service.play(loop(1));
        bench.tick(TICK);
        assertEquals(ESoundState.ENDED, sound.state());
        assertEquals(0, service.getUsedVoices());
    }

    @Test
    void tooManySoundsAreReportedOnce() {
        bench.play(SoundService.MANY_SOUNDS, loop(1));
        noProblem();
        bench.play(2, loop(1));
        assertEquals(1, bench.problems.size());
    }

    // After the first ones, nothing is allocated: neither by a sound played once, nor by a tick of 500 sounds
    @Test
    void playingOnceAndTheTicksAllocateNothing() {
        bench.play(500, loop(0.5f));
        SoundData shot = bench.data(SHORT);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                service.playOnce(shot, "noise", 1);
                bench.tick(TICK);
            }
        }, 1000);
    }
}
