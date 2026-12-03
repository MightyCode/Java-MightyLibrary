package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector3f;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The OpenAL sound service on a real device: the null output of OpenAL Soft (ALSOFT_DRIVERS=null, set by Surefire in
 * the pom of the module), which plays without a sound card or a sound server. A sound of the test files is loaded into
 * an OpenAL buffer; the sources wait for their delay, keep their own settings, follow the gain tree; no ERROR.
 */
@ExtendWith(BareEngineExtension.class)
class OpenALSoundServiceTest {
    // The time of one tick, given to the services
    private static final float TICK = 1f / 60f;

    private static final String SOUND = "select";

    @TempDir
    Path folder;

    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };

    private Resources resources;
    private OpenALSoundService service;

    @BeforeEach
    void open() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        Logger.AddListener(listener);

        Files.createDirectories(folder.resolve("sounds"));
        Files.copy(TestFiles.path("sounds/selectogg.ogg"), folder.resolve("sounds/" + SOUND + ".ogg"));
        resources = new Resources(new Resources.AllResourcesMethod(), 2, LoaderTestAccess.sources(folder),
                List.of(new SoundLoader()));
        service = OpenALSoundService.Open(resources,
                new JSONObject(Files.readString(TestFiles.path("sounds/sounds.gaintree"))));
        resources.setSoundBuffers(service);
        resources.init();
        resources.load();
    }

    // In the order of the engine: the sources, then the buffers, then the device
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

    private static SoundSourceCreationInfo info(String name, boolean owned) {
        SoundSourceCreationInfo info = new SoundSourceCreationInfo();
        info.name = name;
        info.owned = owned;
        info.gain = 0.5f;
        info.gainNode = "noise";
        return info;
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
    void aSourceWaitsForTheUpdateThenPlaysWithItsSettings() {
        SoundSourceCreationInfo info = info(SOUND, true);
        info.position = new Vector3f(1, 2, 3);
        info.loop = true;
        ISoundSource source = service.createSoundSource(info);
        assertEquals("waiting", source.state());
        assertFalse(source.isReady());

        service.lateUpdate(TICK);
        assertTrue(source.isReady());
        assertEquals("playing", source.state());
        assertEquals(new Vector3f(1, 2, 3), source.getPosition());
        // 0.5 * noise 0.7 * global 0.7
        assertEquals(0.5f * 0.7f * 0.7f, source.getFinalGain(), 1e-6);

        source.pause();
        assertEquals("paused", source.state());
        source.stop();
        assertEquals("stopped", source.state());
    }

    // Each waiting source keeps its own settings, whatever the sources created, started or removed around it
    @Test
    void theWaitingSourcesKeepTheirOwnSettings() {
        SoundSourceCreationInfo later = info(SOUND, true);
        later.delay = 60;
        later.position = new Vector3f(7, 8, 9);
        ISoundSource delayed = service.createSoundSource(later);

        ISoundSource released = service.createSoundSource(info(SOUND, true));
        SoundSourceCreationInfo now = info(SOUND, true);
        now.position = new Vector3f(4, 5, 6);
        ISoundSource started = service.createSoundSource(now);
        // Released before its delay ended: never created, removed by the update
        released.release();

        service.lateUpdate(TICK);
        assertEquals(List.of(delayed, started), service.getSources());
        assertEquals("waiting", delayed.state());
        assertEquals("playing", started.state());
        assertEquals(new Vector3f(4, 5, 6), started.getPosition());

        // A scene change: the waiting sources are forgotten (never created), the others stay
        service.clearAwaitedSong();
        assertEquals(List.of(started), service.getSources());
    }

    @Test
    void anOwnedSourceLivesUntilReleased() {
        ISoundSource owned = service.createSoundSource(info(SOUND, true));
        service.lateUpdate(TICK);
        owned.stop();
        service.lateUpdate(TICK);
        assertEquals(List.of(owned), service.getSources(), "an owned source stopped stays");

        owned.release();
        service.lateUpdate(TICK);
        assertTrue(service.getSources().isEmpty());
    }

    @Test
    void changeGainUpdatesThePlayingSources() {
        ISoundSource source = service.createSoundSource(info(SOUND, true));
        service.lateUpdate(TICK);

        assertFalse(service.changeGain("absent", 0.5f));
        assertTrue(service.changeGain("global", 2f));
        assertEquals(1f, service.getNodeGain("global"));
        assertEquals(0.5f * 0.7f, source.getFinalGain(), 1e-6);
    }

    // The sounds unloaded while a source plays one: its buffer detached first (OpenAL refuses to delete it otherwise,
    // an ERROR), the source stopped
    @Test
    void aBufferHeldByASourceIsDetachedBeforeItsDeletion() {
        SoundSourceCreationInfo info = info(SOUND, true);
        info.loop = true;
        ISoundSource source = service.createSoundSource(info);
        service.lateUpdate(TICK);
        assertEquals("playing", source.state());

        resources.unload();
        resources = null;
        assertEquals("stopped", source.state());
    }
}
