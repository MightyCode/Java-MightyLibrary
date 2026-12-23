package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.services.IServiceFactory;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.EXTThreadLocalContext;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Engines whose sound is on OpenAL (the null output of OpenAL Soft) behind an object of the game: the service, or its
 * device, wrapped by another one. Each step of the engine has the context of its device, as without the wrapper.
 */
@ExtendWith(BareEngineExtension.class)
class OpenALWrappedEngineTest {
    private static final String SOUND = "select";

    @TempDir
    Path folder;

    private final List<Engine> engines = new ArrayList<>();
    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };

    @BeforeEach
    void listen() {
        assumeTrue("null".equals(System.getenv("ALSOFT_DRIVERS")), "ALSOFT_DRIVERS=null not set (run outside Maven)");
        Logger.AddListener(listener);
    }

    @AfterEach
    void stop() {
        try {
            for (Engine engine : engines)
                assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine));
            assertEquals(0L, EXTThreadLocalContext.alcGetThreadContext());
        } finally {
            Logger.RemoveListener(listener);
        }
    }

    // Every call goes to the wrapped object, which is none of the classes of the engine
    private static <T> T wrapped(Class<T> type, T inner) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            try {
                return method.invoke(inner, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }

    private Engine start(String name, IServiceFactory<ISoundService> sound, boolean silentFallback) throws IOException {
        Path resources = folder.resolve(name);
        Files.createDirectories(resources.resolve("sounds"));
        Files.copy(TestFiles.path("sounds/selectogg.ogg"), resources.resolve("sounds/" + SOUND + ".ogg"));
        Engine engine = HeadlessEngineTestAccess.startWithItsSound(new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "wrapped";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().add(new SoundLoader());
                var declaration = registry.services().replace(EngineServices.SOUND, sound);
                if (silentFallback)
                    declaration.fallback(engine ->
                            new SoundService(engine.resources(), null, new SilentSoundDevice(), 4));
            }
        }), resources);
        assertNotNull(engine);
        engines.add(engine);
        return engine;
    }

    private static IServiceFactory<ISoundService> wrappedService() {
        return engine -> wrapped(ISoundService.class,
                new SoundService(engine.resources(), null, OpenALSoundDevice.Open(), 4));
    }

    private static IServiceFactory<ISoundService> wrappedDevice() {
        return engine -> new SoundService(engine.resources(), null,
                wrapped(ISoundDevice.class, OpenALSoundDevice.Open()), 4);
    }

    // One step of the engine: a sound started then heard; the context it ran with
    private static long play(Engine engine) {
        AtomicReference<Long> context = new AtomicReference<>();
        HeadlessEngineTestAccess.run(engine, () -> {
            context.set(EXTThreadLocalContext.alcGetThreadContext());
            assertNotEquals(0L, context.get(), "the context of its device");
            ISound sound = engine.sound().play(new SoundSettings(SOUND).loop());
            engine.sound().lateUpdate();
            assertEquals(ESoundState.PLAYING, sound.state());
            assertFalse(sound.isVirtual());
            engine.sound().lateUpdate();
            assertEquals(ESoundState.PLAYING, sound.state());
            assertEquals(1, engine.sound().getUsedVoices());
        });
        return context.get();
    }

    private static String soundOf(Engine engine) {
        return MainAccess.engine().describe(engine).getString("sound");
    }

    @Test
    void aWrappedServiceKeepsItsContext() throws IOException {
        Engine engine = start("service", wrappedService(), false);
        assertFalse(engine.sound() instanceof SoundService);
        assertEquals("openal", soundOf(engine));
        play(engine);
        assertEquals(0L, EXTThreadLocalContext.alcGetThreadContext());
        assertEquals(List.of(), problems);
    }

    @Test
    void aWrappedDeviceKeepsItsContext() throws IOException {
        Engine engine = start("device", wrappedDevice(), false);
        assertEquals("openal", soundOf(engine));
        play(engine);
        assertEquals(List.of(), problems);
    }

    @Test
    void twoEnginesOfOneThreadKeepTheirOwnContext() throws IOException {
        Engine first = start("first", wrappedService(), false);
        Engine second = start("second", wrappedDevice(), false);

        long context = play(first);
        assertNotEquals(context, play(second));
        // One within a step of the other: the context comes back with it
        HeadlessEngineTestAccess.run(first, () -> {
            HeadlessEngineTestAccess.run(second,
                    () -> assertNotEquals(context, EXTThreadLocalContext.alcGetThreadContext()));
            assertEquals(context, EXTThreadLocalContext.alcGetThreadContext());
        });

        assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(second));
        assertEquals(JSONObject.NULL, MainAccess.engine().describe(second).get("sound"));
        HeadlessEngineTestAccess.run(first, () -> {
            assertEquals(context, ALC10.alcGetCurrentContext());
            engineTicks(first);
        });
        assertEquals(List.of(), problems);
    }

    private static void engineTicks(Engine engine) {
        engine.sound().lateUpdate();
        assertEquals(1, engine.sound().getUsedVoices());
    }

    // Opened by the game (a test of the output): the sound service keeps its context while it is open and after its end
    @Test
    void aSecondDeviceOfTheGameLeavesTheServiceItsContext() throws IOException {
        Engine engine = start("second", wrappedService(), false);
        long context = play(engine);
        AtomicReference<OpenALSoundDevice> second = new AtomicReference<>();
        HeadlessEngineTestAccess.run(engine, () -> second.set(OpenALSoundDevice.Open()));
        assertHeardWith(context, engine);

        HeadlessEngineTestAccess.run(engine, () -> second.get().terminate());
        assertHeardWith(context, engine);
        assertEquals(List.of(), problems);
    }

    // A step with this context, the sound launched before still heard
    private static void assertHeardWith(long context, Engine engine) {
        HeadlessEngineTestAccess.run(engine, () -> {
            assertEquals(context, EXTThreadLocalContext.alcGetThreadContext());
            engineTicks(engine);
        });
    }

    // The device is open when the service fails (its gain tree), which closes it: the silent fallback has no context
    @Test
    void theFallbackOfAServiceThatFailedHasNoContext() throws IOException {
        Engine engine = start("fallback", started -> new SoundService(started.resources(),
                new JSONObject("{\"global\": 3}"), OpenALSoundDevice.Open(), 4), true);
        assertTrue(engine.sound().isSilent());
        assertEquals("silent", soundOf(engine));
        HeadlessEngineTestAccess.run(engine, () -> {
            assertEquals(0L, EXTThreadLocalContext.alcGetThreadContext());
            engine.sound().play(new SoundSettings(SOUND).loop());
            engineTicks(engine);
        });
    }
}
