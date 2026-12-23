package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Which sounds are streamed, from their file to their voice: the duration, the loop points, the memory they keep, their
 * reload; then the loop points of a sound with a voice, without, and cut. On the device without output.
 */
@ExtendWith(BareEngineExtension.class)
class SoundStreamLoadingTest {
    private static final String MUSIC = "music";

    @TempDir
    Path folder;

    private SoundBench bench;
    private SoundService service;

    private void open(int voices) throws IOException {
        use(new SoundBench(folder, voices));
    }

    private void use(SoundBench made) {
        bench = made;
        service = made.service;
    }

    @AfterEach
    void close() {
        if (bench != null)
            bench.close();
    }

    private static SoundSettings music() {
        return settings(MUSIC).loop();
    }

    // ---- Which ones ----

    @Test
    void aLongSoundIsStreamedAndAShortOneIsNot() throws IOException {
        ToneDecoder.write(folder, MUSIC, 10, 0, 10);
        ToneDecoder.write(folder, "jingle", 9.9f, 0, 9.9f);
        ToneDecoder.write(folder, "short-loop", 2, 0.5f, 1.5f);
        open(4);

        SoundData music = bench.data(MUSIC);
        assertTrue(music.isStreamed());
        assertEquals(10, music.duration());
        assertEquals(0, music.loopStart());
        assertEquals(10, music.loopEnd());
        assertTrue(music.getBufferId() > 0);
        assertEquals(1000, music.estimatedCpuBytes(), "its file");

        SoundData jingle = bench.data("jingle");
        assertFalse(jingle.isStreamed());
        assertEquals(9.9f, jingle.duration());
        assertEquals(9900 * Short.BYTES, jingle.estimatedCpuBytes(), "its samples");
        assertEquals(9.9f, jingle.loopEnd());

        SoundData loop = bench.data("short-loop");
        assertTrue(loop.isStreamed(), "the only way to follow its loop points");
        assertEquals(0.5f, loop.loopStart());
        assertEquals(1.5f, loop.loopEnd());

        // Kept by the device, or read whole then released
        assertEquals(1, bench.tones.sources.stream().filter(source -> source.released.get() == 1).count());
        assertEquals(0, bench.tones.sources.stream().mapToInt(source -> source.open.get()).sum());
        JSONObject described = details(loop);
        assertTrue(described.getBoolean("streamed"));
        assertEquals(0.5f, described.getFloat("loopStart"));
        assertEquals(1.5f, described.getFloat("loopEnd"));
        assertEquals("{\"streamed\":true}", details(music).toString());
        assertEquals("{}", details(jingle).toString());
        assertEquals(List.of(), bench.problems);
    }

    private static JSONObject details(SoundData sound) {
        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(sound, details);
        return details;
    }

    @Test
    void aSoundWithoutEndNeverEnds() throws IOException, InterruptedException {
        open(1);
        SoundData wind = bench.addEndless("wind");
        assertTrue(wind.isStreamed());
        assertEquals(Float.POSITIVE_INFINITY, wind.duration());
        assertTrue(details(wind).getBoolean("endless"));
        for (boolean loop : new boolean[]{false, true}) {
            ISound sound = service.play(loop ? settings("wind").loop() : settings("wind").resumable(true));
            for (int i = 0; i < 100; ++i)
                bench.tick(100);
            assertEquals(ESoundState.PLAYING, sound.state());
            assertEquals(9900, sound.playedSeconds(), 1);
            // Without voice too
            sound.setVolume(0);
            bench.tick(100);
            bench.tick(100);
            assertTrue(sound.isVirtual());
            assertEquals(10100, sound.playedSeconds(), 1);
            sound.stop();
        }
        assertThrows(IllegalArgumentException.class,
                () -> SoundLoadInfo.Read(new ToneSource(1, 1000, 1000).endless(), () -> {}));
        assertEquals(List.of(), bench.problems);
    }

    @Test
    void theDurationOfTheStreamsIsASetting() throws IOException, InterruptedException {
        ToneDecoder.write(folder, MUSIC, 60, 0, 60);
        ToneDecoder.write(folder, "short-loop", 2, 0.5f, 1.5f);
        use(SoundBench.unloaded(folder, 4));
        bench.resources.setSoundStreamSeconds(Float.POSITIVE_INFINITY);
        bench.loadNow(MUSIC);
        bench.loadNow("short-loop");
        assertFalse(bench.data(MUSIC).isStreamed());
        assertTrue(bench.data("short-loop").isStreamed());

        bench.resources.setSoundStreamSeconds(0.1f);
        bench.reload(MUSIC);
        assertTrue(bench.data(MUSIC).isStreamed());
    }

    // The only format the engine streams is Ogg
    @Test
    void aLongWavIsDecodedWholeAndSaidInTheLog() throws IOException {
        List<String> lines = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.message().contains("decoded whole"))
                lines.add(entry.message());
        };
        Engine.current().log().setLevel(Logger.CATEGORY_RESOURCES, ELogLevel.DEBUG);
        Logger.AddListener(listener);
        try {
            open(4);
        } finally {
            Logger.RemoveListener(listener);
        }
        assertFalse(bench.data(LONG).isStreamed());
        assertEquals(1, lines.size(), lines.toString());
        assertTrue(lines.get(0).contains(LONG));
    }

    @Test
    void aStreamThatCannotBeUsedIsReleasedAndFails() throws IOException, InterruptedException {
        ToneDecoder.write(folder, "three", "20000 0 20000 3");
        ToneDecoder.write(folder, "wrong-loop", "20000 500 400 1");
        ToneDecoder.write(folder, "broken", "500 0 500 1");
        use(SoundBench.unloaded(folder, 4));
        bench.tones.failsAt = 0;
        for (String name : List.of("three", "wrong-loop", "broken")) {
            bench.loadNow(name);
            assertTrue(bench.data(name).hasFailed(), name);
            assertEquals(1, bench.tones.last().released.get(), name);
            assertEquals(0, bench.tones.last().open.get(), name);
        }
    }

    @Test
    void aLoadingGivenUpReleasesItsSource() {
        SoundData sound = new SoundData(MUSIC, "sounds/music.tone");
        ToneSource first = new ToneSource(1, 1000, 20000);
        ToneSource second = new ToneSource(1, 1000, 30000);
        sound.setStreamSource(first);
        // Read again before it is loaded
        sound.setStreamSource(second);
        assertEquals(1, first.released.get());
        assertEquals(30, sound.duration());
        sound.setSoundLoadInfo(first.heard(0, 500, false));
        assertEquals(1, second.released.get());
        assertFalse(sound.isStreamed());
        assertEquals(0.5f, sound.duration());
        assertEquals(0.5f, sound.loopEnd());
    }

    // The loader releases what it could not give
    @Test
    void aSourceThatThrowsStaysToItsCaller() {
        SoundData sound = new SoundData(MUSIC, "sounds/music.tone");
        ToneSource wrong = new ToneSource(1, 1000, 20000);
        wrong.sizeFails = true;
        assertThrows(IllegalStateException.class, () -> sound.setStreamSource(wrong));
        sound.setStreamSource(new ToneSource(1, 1000, 30000));
        assertEquals(0, wrong.released.get());
    }

    // ---- Reload ----

    @Test
    void aStreamReloadedWhileItPlaysGoesOnAtItsPosition() throws IOException, InterruptedException {
        ToneDecoder.write(folder, MUSIC, 20, 5, 15);
        use(SoundBench.unloaded(folder, 4));
        bench.loadNow(MUSIC);
        ISound sound = service.play(music());
        bench.tick(0.5f);
        bench.tick(4);
        assertEquals(4, sound.playedSeconds());
        ToneSource former = bench.tones.last();

        ToneDecoder.write(folder, MUSIC, 30, 6, 18);
        bench.reload(MUSIC);
        bench.tick(0.25f);
        assertEquals(1, former.released.get());
        assertEquals(ESoundState.PLAYING, sound.state());
        assertEquals(4, sound.playedSeconds());
        assertEquals(18, bench.data(MUSIC).loopEnd());

        // Now too short to be streamed, then streamed again
        ToneDecoder.write(folder, MUSIC, 8, 0, 8);
        bench.reload(MUSIC);
        assertFalse(bench.data(MUSIC).isStreamed());
        bench.tick(0.25f);
        assertEquals(4, sound.playedSeconds());
        bench.tick(5);
        assertEquals(1, sound.playedSeconds());
        ToneDecoder.write(folder, MUSIC, 40, 0, 40);
        bench.reload(MUSIC);
        bench.tick(0.25f);
        assertTrue(bench.data(MUSIC).isStreamed());
        assertEquals(1, sound.playedSeconds());
        assertFalse(sound.isVirtual());

        sound.stop();
        bench.unloadNow(MUSIC);
        for (ToneSource source : bench.tones.sources)
            assertEquals(1, source.released.get());
        assertEquals(List.of(), bench.problems);
    }

    // ---- Loop points, whatever plays them ----

    // Without voice, the time of the sound follows the same loop as with one
    @Test
    void aVirtualLoopStaysInItsLoopPoints() throws IOException {
        ToneDecoder.write(folder, MUSIC, 20, 5, 15);
        open(1);
        ISound heard = service.play(music());
        bench.tick(0.5f);
        ISound silent = service.play(music().volume(0));
        bench.tick(0.5f);
        float ahead = heard.playedSeconds() - silent.playedSeconds();
        assertTrue(silent.isVirtual());
        assertFalse(heard.isVirtual());
        for (int i = 0; i < 60; ++i) {
            bench.tick(0.75f);
            float expected = heard.playedSeconds() - ahead;
            // In the loop, or not yet past it
            if (expected < 5 && silent.playedSeconds() > 5)
                expected += 10;
            assertEquals(expected, silent.playedSeconds(), 1e-3);
            assertTrue(silent.playedSeconds() < 15);
        }
        assertEquals(ESoundState.PLAYING, silent.state());
    }

    @Test
    void aLoopThatIsCutGoesToTheEndOfItsFile() throws IOException {
        ToneDecoder.write(folder, MUSIC, 20, 5, 15);
        open(1);
        for (float volume : new float[]{1, 0}) {
            ISound sound = service.play(music().volume(volume));
            bench.tick(0.5f);
            bench.tick(14);
            sound.setLoop(false);
            bench.tick(0);
            bench.tick(3);
            assertEquals(17, sound.playedSeconds());
            assertEquals(ESoundState.PLAYING, sound.state());
            bench.tick(3.5f);
            assertEquals(ESoundState.ENDED, sound.state());
            assertEquals(20, sound.playedSeconds());
        }
    }

    @Test
    void theTicksOfStreamsAllocateNothing() throws IOException {
        ToneDecoder.write(folder, MUSIC, 20, 5, 15);
        open(2);
        for (int i = 0; i < 4; ++i)
            service.play(music());
        bench.tick(0.5f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                bench.tick(0.1f);
        }, 1000);
    }

    // The memory guessed before the file is read
    @Test
    void anOggSurelyStreamedIsNotCountedAsDecoded() throws IOException, InterruptedException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.write(folder.resolve("sounds/big.ogg"), new byte[700_000]);
        Files.write(folder.resolve("sounds/small.ogg"), new byte[100_000]);
        use(SoundBench.unloaded(folder, 1));
        assertEquals(700_000, bench.data("big").estimatedCpuBytes());
        assertEquals(1_000_000, bench.data("small").estimatedCpuBytes());
        bench.resources.setSoundStreamSeconds(Float.POSITIVE_INFINITY);
        assertEquals(7_000_000, bench.data("big").estimatedCpuBytes());
    }
}
