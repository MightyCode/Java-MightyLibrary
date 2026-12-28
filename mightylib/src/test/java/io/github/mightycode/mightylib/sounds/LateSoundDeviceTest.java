package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.BufferUtils;

import java.io.IOException;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** An engine started without any sound output, and the first output that comes. */
@ExtendWith(BareEngineExtension.class)
class LateSoundDeviceTest {
    private static final float TICK = 1f / 64;
    private static final int RATE = 1000;

    @TempDir
    Path folder;

    private final List<LogEntry> warnings = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            warnings.add(entry);
    };

    private static final class FakeHook implements OutputEvents.IHook {
        OutputEvents.IDispatcher dispatcher;

        @Override
        public void install(OutputEvents.IDispatcher dispatcher) { this.dispatcher = dispatcher; }

        @Override
        public void uninstall() { dispatcher = null; }
    }

    private final FakeHook hook = new FakeHook();
    private final OutputEvents events = new OutputEvents(hook);
    private final RecordingSoundDevice real = new RecordingSoundDevice();
    private boolean plugged;
    private int openings;

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
    }

    private ISoundDevice open() {
        ++openings;
        return plugged ? real : null;
    }

    private static SoundService service(ISoundDevice device, int voices) {
        return new SoundService(null, null, device, voices);
    }

    private static SoundLoadInfo samples(int frames) {
        ShortBuffer samples = BufferUtils.createShortBuffer(frames);
        return new SoundLoadInfo(1, RATE, samples, false);
    }

    // ---- When the output is looked for ----

    @Test
    void withEventsTheOutputIsOpenedAtTheEventOnly() {
        LateSoundDevice device = new LateSoundDevice(this::open, events);
        device.openVoices(4);
        for (int second = 0; second < 5; ++second)
            device.update(OutputFollower.CHECK_PERIOD);
        assertEquals(0, openings, "nothing changed");
        assertTrue(device.isSilent());
        assertFalse(device.isConnected());

        hook.dispatcher.changed(false);
        device.update(TICK);
        device.update(TICK);
        assertEquals(1, openings, "an output that can't be opened");
        plugged = true;
        hook.dispatcher.changed(true);
        device.update(TICK);
        assertEquals(2, openings);
        assertTrue(device.isConnected());

        hook.dispatcher.changed(true);
        device.update(OutputFollower.CHECK_PERIOD);
        assertEquals(2, openings, "the real device follows the outputs itself");
        assertEquals(List.of(), warnings);
        device.terminate();
        assertTrue(real.terminated);
        assertNull(hook.dispatcher, "the events are left");
    }

    @Test
    void withoutEventsTheOutputIsLookedForAtEachCheck() {
        LateSoundDevice device = new LateSoundDevice(this::open, null);
        device.openVoices(4);
        for (int tick = 0; tick < 64; ++tick)
            device.update(TICK);
        assertEquals(1, openings, "once per period, not per tick");
        plugged = true;
        device.update(OutputFollower.CHECK_PERIOD);
        assertEquals(2, openings);
        assertTrue(device.isConnected());
        assertEquals(List.of(), warnings);
    }

    @Test
    void anOutputThatCanNotBeUsedIsReportedOnceAndNotTriedAgain() {
        LateSoundDevice device = new LateSoundDevice(() -> {
            ++openings;
            throw new IllegalStateException("no context");
        }, null);
        device.openVoices(4);
        for (int check = 0; check < 3; ++check)
            device.update(OutputFollower.CHECK_PERIOD);
        assertEquals(1, openings);
        assertTrue(device.isSilent());
        assertEquals(1, warnings.stream().filter(entry -> entry.message().contains("no context")).count(),
                warnings.toString());
    }

    // ---- What was loaded before ----

    @Test
    void theSoundsLoadedBeforeAndAfterKeepTheirNumbers() {
        LateSoundDevice device = new LateSoundDevice(this::open, events);
        device.openVoices(4);
        int half = device.createBuffer(samples(RATE / 2));
        int deleted = device.createBuffer(samples(RATE));
        int stream = device.createStream(new ToneSource(1, RATE, RATE));
        assertEquals(1, device.keptStreams());
        device.deleteBuffer(deleted);

        plugged = true;
        hook.dispatcher.changed(true);
        device.update(TICK);
        assertEquals(1, device.keptStreams());
        int after = device.createBuffer(samples(2 * RATE));
        assertEquals(3, List.of(half, stream, after).stream().distinct().count());
        assertTrue(device.play(0, half, 0, false, 1, 1));
        assertTrue(device.play(1, stream, 0, false, 1, 1));
        assertTrue(device.play(2, after, 0, false, 1, 1));
        device.update(0.75f);
        assertFalse(device.isPlaying(0), "half a second");
        assertTrue(device.isPlaying(1), "a second");
        device.update(0.5f);
        assertFalse(device.isPlaying(1));
        assertTrue(device.isPlaying(2), "two seconds");

        device.stop(1);
        device.deleteBuffer(stream);
        assertEquals(0, device.keptStreams());
        device.terminate();
    }

    @Test
    void fewerVoicesThanWantedAreFollowedByTheService() {
        real.maxVoices = 2;
        LateSoundDevice device = new LateSoundDevice(this::open, events);
        SoundService service = service(device, 4);
        assertEquals(4, service.getVoices());
        plugged = true;
        hook.dispatcher.changed(true);
        service.tick(false, TICK);
        assertEquals(2, service.getVoices());
        assertEquals(1, warnings.size(), warnings.toString());
        service.unload();
        service.terminate();
    }

    // ---- In an engine, up to OpenAL (its null output) ----

    @Test
    void theSoundsOfTheGameAreHeardOnceAnOutputComes() throws IOException {
        assumeTrue("null".equals(System.getenv("ALSOFT_DRIVERS")), "ALSOFT_DRIVERS=null not set (run outside Maven)");
        Files.createDirectories(folder.resolve("sounds"));
        Files.copy(TestFiles.path("sounds/selectogg.ogg"), folder.resolve("sounds/select.ogg"));
        Engine engine = HeadlessEngineTestAccess.startWithItsSound(new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() { return "late"; }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().add(new SoundLoader());
                registry.services().replace(EngineServices.SOUND, started -> new SoundService(started.resources(),
                        null, new LateSoundDevice(() -> plugged ? OpenALSoundDevice.Open() : null, events), 4));
            }
        }), folder);
        assertNotNull(engine);
        try {
            ISound[] music = new ISound[1];
            HeadlessEngineTestAccess.run(engine, () -> {
                music[0] = engine.sound().play(new SoundSettings("select").loop());
                engine.sound().lateUpdate();
                assertEquals(ESoundState.PLAYING, music[0].state());
                assertTrue(music[0].isVirtual());
                assertTrue(engine.sound().isSilent());
            });
            plugged = true;
            hook.dispatcher.changed(true);
            HeadlessEngineTestAccess.run(engine, () -> {
                engine.sound().lateUpdate();
                assertFalse(music[0].isVirtual(), "never launched again");
                assertFalse(engine.sound().isSilent());
                assertEquals(1, engine.sound().getUsedVoices());
            });
            // The next steps have the context of the device opened meanwhile
            HeadlessEngineTestAccess.run(engine, () -> {
                engine.sound().lateUpdate();
                assertEquals(1, engine.sound().getUsedVoices());
            });
            assertEquals(List.of(), warnings);
        } finally {
            assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine));
        }
        assertNull(hook.dispatcher, "the events are left");
    }
}
