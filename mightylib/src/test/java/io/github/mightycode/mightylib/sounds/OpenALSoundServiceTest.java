package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.lwjgl.openal.EXTThreadLocalContext;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The sound service on OpenAL: the null output of OpenAL Soft (ALSOFT_DRIVERS=null, set by Surefire in the pom of the
 * module), which plays without a sound card or a sound server. A sound of the test files is loaded into an OpenAL
 * buffer, played, moved, unloaded and reloaded while it plays; two services on one thread; no WARNING nor ERROR. The
 * rules of the voices are tested without OpenAL (SoundVoicesTest, SoundLifeTest).
 */
@ExtendWith(BareEngineExtension.class)
class OpenALSoundServiceTest {
    // The time of one tick, given to the services
    private static final float TICK = 1f / 60f;

    private static final String SOUND = "select";
    // One second, streamed for its loop points: 11000 and 31000 of 44100 samples
    private static final String STREAM = "looped";

    @TempDir
    Path folder;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };

    private Resources resources;
    private OpenALSoundDevice device;
    private SoundService service;

    @BeforeEach
    void open() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        Logger.AddListener(listener);

        Files.createDirectories(folder.resolve("sounds"));
        Files.copy(TestFiles.path("sounds/selectogg.ogg"), folder.resolve("sounds/" + SOUND + ".ogg"));
        Files.copy(TestFiles.path("sounds/looped.ogg"), folder.resolve("sounds/" + STREAM + ".ogg"));
        resources = new Resources(new Resources.AllResourcesMethod(), 2, LoaderTestAccess.sources(folder),
                List.of(new SoundLoader()));
        device = OpenALSoundDevice.Open();
        service = new SoundService(resources, SoundBench.gainTree(), device, 4);
        resources.setSoundBuffers(service);
        resources.init();
        resources.load();
    }

    // In the order of the engine: the voices, then the buffers, then the device
    @AfterEach
    void close() {
        try {
            if (service != null)
                service.unload();
            if (resources != null)
                resources.unload();
            if (service != null)
                service.terminate();
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems, "no WARNING nor ERROR of the sound");
    }

    // Loops: the sound of the test files lasts 30 ms
    private static SoundSettings loop() {
        return new SoundSettings(SOUND).node("noise").volume(0.5f).loop();
    }

    private static void assertHeard(ISound sound) {
        assertEquals(ESoundState.PLAYING, sound.state());
        assertFalse(sound.isVirtual());
    }

    // Under Maven, the null output: the same device on every machine, sound card or not
    @Test
    void theNullOutputIsOpenedUnderMaven() {
        assumeTrue("null".equals(System.getenv("ALSOFT_DRIVERS")), "ALSOFT_DRIVERS=null not set (run outside Maven)");
        long device = ALC10.alcGetContextsDevice(ALC10.alcGetCurrentContext());
        // "No Output" on Linux, "OpenAL Soft on No Output" on Windows
        String name = ALC10.alcGetString(device, ALC11.ALC_ALL_DEVICES_SPECIFIER);
        assertTrue(name != null && name.endsWith("No Output"), name);
    }

    @Test
    void theSoundIsInAnOpenALBuffer() {
        SoundData sound = resources.getResource(SoundData.class, SOUND);
        assertNotNull(sound);
        assertTrue(sound.isLoaded());
        assertTrue(sound.getBufferId() > 0, "buffer " + sound.getBufferId());
    }

    @Test
    void aSoundPlaysWithItsSettingsThenStops() {
        ISound sound = service.play(loop().position(1, 2).range(100).fullVolumeRadius(10).pitch(1.5f));
        assertEquals(ESoundState.WAITING, sound.state());
        service.tick(false, TICK);
        assertHeard(sound);
        assertTrue(device.isPlaying(0));
        // 0.5 * noise 0.7 * global 0.7
        assertEquals(0.5f * 0.7f * 0.7f, sound.finalVolume(), 1e-6);

        sound.setPosition(-5, 0).setPitch(0.5f).setVolume(1);
        assertTrue(service.changeGain("global", 1));
        service.tick(false, TICK);
        assertHeard(sound);
        assertEquals(0.7f, sound.finalVolume(), 1e-6);
        sound.pause();
        assertFalse(device.isPlaying(0));
        sound.play();
        service.tick(false, TICK);
        assertHeard(sound);
        sound.stop();
        assertFalse(device.isPlaying(0));
    }

    @Test
    void moreSoundsThanVoicesOnlyTakeTheVoices() {
        SoundData sound = resources.getResource(SoundData.class, SOUND);
        for (int i = 0; i < 6; ++i)
            service.play(loop());
        for (int i = 0; i < 6; ++i)
            service.playOnce(sound, "noise", 1);
        service.playOnce(new SoundData("absent", "sounds/absent.ogg"), "noise", 1);
        service.tick(false, TICK);
        assertEquals(4, service.getUsedVoices());
        assertEquals(6, service.getVirtualSounds());
        assertEquals(2, service.getDroppedSounds());
    }

    // The buffer is let go first (OpenAL refuses to delete it otherwise, an ERROR)
    @Test
    void aSoundReloadedWhilePlayingGoesOn() throws InterruptedException {
        ISound sound = service.play(loop());
        service.tick(false, TICK);
        SoundData data = resources.getResource(SoundData.class, SOUND);
        int version = data.getVersion();
        resources.reload(data);
        long end = System.currentTimeMillis() + 10_000;
        while (data.getVersion() == version || !resources.finishedCurrentLoading()) {
            assertTrue(System.currentTimeMillis() < end, "still loading");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        assertFalse(device.isPlaying(0));
        service.tick(false, TICK);
        assertHeard(sound);
    }

    @Test
    void aBufferHeldByAVoiceIsLetGoBeforeItsDeletion() {
        ISound sound = service.play(loop());
        service.tick(false, TICK);
        assertHeard(sound);
        resources.unload();
        resources = null;
        assertFalse(device.isPlaying(0));
        assertEquals(ESoundState.WAITING, sound.state());
    }

    // Two engines on one thread: each service plays in its own context, current while its engine is activated
    @Test
    void twoServicesPlayOnOneThreadEachInItsOwnContext() throws IOException {
        long firstContext = ALC10.alcGetCurrentContext();
        assumeTrue(ALC10.alcIsExtensionPresent(ALC10.alcGetContextsDevice(firstContext),
                "ALC_EXT_thread_local_context"), "no ALC_EXT_thread_local_context");

        // The resources of another engine, with their sound buffers in its own service
        Resources otherResources = new Resources(new Resources.AllResourcesMethod(), 2,
                LoaderTestAccess.sources(folder), List.of(new SoundLoader()));
        OpenALSoundDevice otherDevice = OpenALSoundDevice.Open();
        SoundService other = new SoundService(otherResources, SoundBench.gainTree(), otherDevice, 4);
        try {
            // Opened: its context is the one of the thread
            long otherContext = ALC10.alcGetCurrentContext();
            assertNotEquals(firstContext, otherContext);
            otherResources.setSoundBuffers(other);
            otherResources.init();
            otherResources.load();
            other.play(loop());
            other.tick(false, TICK);
            assertTrue(otherDevice.isPlaying(0));

            // The first engine activated: its own context, its own voices and buffers
            OpenALSoundDevice previous = SoundAccess.openAL().enter(device);
            assertSame(otherDevice, previous);
            assertEquals(firstContext, ALC10.alcGetCurrentContext());
            service.play(loop());
            service.tick(false, TICK);
            assertTrue(device.isPlaying(0));
            SoundAccess.openAL().restore(previous);
            assertEquals(otherContext, ALC10.alcGetCurrentContext());
            assertTrue(otherDevice.isPlaying(0));

            // The other engine stops: the first one still plays
            other.unload();
            otherResources.unload();
            otherResources = null;
            other.terminate();
            other = null;
            assertEquals(0L, ALC10.alcGetCurrentContext());
            assertNull(SoundAccess.openAL().enter(device));
            assertEquals(firstContext, ALC10.alcGetCurrentContext());
            assertTrue(device.isPlaying(0));
        } finally {
            if (other != null) {
                SoundAccess.openAL().enter(otherDevice);
                other.unload();
                if (otherResources != null)
                    otherResources.unload();
                other.terminate();
                SoundAccess.openAL().enter(device);
            }
        }
    }

    // A gain tree that can't be read: the service fails once the context of its device is the one of the thread, and
    // closes it; the thread gets back the one it had
    @Test
    void aServiceThatFailsClosesItsDevice() {
        long before = EXTThreadLocalContext.alcGetThreadContext();
        assertNotEquals(0L, before);
        OpenALSoundDevice failed = OpenALSoundDevice.Open();
        assertThrows(JSONException.class,
                () -> new SoundService(null, new JSONObject("{\"global\": 3}"), failed, 4));
        assertEquals(0L, EXTThreadLocalContext.alcGetThreadContext());
        SoundAccess.openAL().restore(device);
        assertEquals(before, EXTThreadLocalContext.alcGetThreadContext());
    }

    // Without ALC_EXT_thread_local_context: one device has the context of the process, the next one fails (its engine
    // falls back to the silent device), and the context is free again once the first one ends
    @Test
    void withoutThreadContextsOnlyOneDeviceHasTheContextOfTheProcess() {
        OpenALSoundDevice first = OpenALSoundDevice.Open(false);
        try {
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> OpenALSoundDevice.Open(false));
            assertTrue(e.getMessage().contains("ALC_EXT_thread_local_context"), e.getMessage());
        } finally {
            first.terminate();
        }

        OpenALSoundDevice again = OpenALSoundDevice.Open(false);
        again.terminate();
        // alcMakeContextCurrent also cleared the thread context of the device of the test (both ways in one process
        // happen only here): set again
        SoundAccess.openAL().restore(null);
        SoundAccess.openAL().enter(device);
    }

    // ---- Streams ----

    private void tickFor(ISound sound, float seconds) throws InterruptedException {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) {
            Thread.sleep(5);
            service.tick(false, 0.005f);
            float played = sound.playedSeconds();
            assertTrue(played < 31000f / 44100, "in its loop: " + played);
        }
        assertHeard(sound);
    }

    // The file, its thread, its loop, its reload and the positions asked, as a game does
    @Test
    void anOggWithLoopPointsIsStreamed() throws InterruptedException {
        SoundData data = resources.getResource(SoundData.class, STREAM);
        assertTrue(data.isStreamed());
        assertFalse(resources.getResource(SoundData.class, SOUND).isStreamed());

        ISound sound = service.play(new SoundSettings(STREAM).node("noise").volume(0.5f).loop().startAt(0.6f));
        service.tick(false, TICK);
        assertTrue(sound.playedSeconds() >= 0.59f);
        tickFor(sound, 0.3f);
        assertTrue(sound.playedSeconds() >= 10999f / 44100, "back to the start of its loop");
        assertEquals(1, device.streamer.openReadings());

        sound.seek(0.1f);
        assertEquals(0.1f, sound.playedSeconds());
        tickFor(sound, 0.1f);
        assertTrue(sound.playedSeconds() >= 0.1f);

        resources.reload(data);
        for (int i = 0; i < 2000 && !(resources.finishedCurrentLoading() && data.isLoaded()); ++i) {
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
        tickFor(sound, 0.1f);
        assertEquals(2, device.streamer.keptSources() + (data.isStreamed() ? 1 : 0), "the former version is released");

        sound.setLoop(false);
        for (int i = 0; i < 1000 && sound.state() != ESoundState.ENDED; ++i) {
            Thread.sleep(5);
            service.tick(false, 0.005f);
        }
        assertEquals(ESoundState.ENDED, sound.state());
        assertEquals(1, sound.playedSeconds(), 0.001f);
        assertEquals(0, device.streamer.underruns());
    }

    // The same position whatever plays the sound
    @Test
    void aPositionIsAskedInABufferToo() {
        ISound sound = service.play(loop());
        service.tick(false, TICK);
        sound.seek(0.02f);
        float played = sound.playedSeconds();
        assertTrue(played >= 0 && played < 0.05f, played + " s");
        assertHeard(sound);
        sound.setLoop(false).seek(10);
        assertEquals(ESoundState.ENDED, sound.state());
        assertFalse(device.isPlaying(0));
    }
}
