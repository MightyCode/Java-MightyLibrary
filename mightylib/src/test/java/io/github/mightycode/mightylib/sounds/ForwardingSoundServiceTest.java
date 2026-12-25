package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SoundComponent;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.services.IEngineService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The base of the wrappers of the sound: every call reaches the wrapped service with its arguments and its result, a
 * method added to the contract later included; a sound launched by anything goes through the complete methods.
 */
@ExtendWith(BareEngineExtension.class)
class ForwardingSoundServiceTest {
    private static final class Forwarding extends ForwardingSoundService {
        Forwarding(ISoundService wrapped) {
            super(wrapped);
        }
    }

    // A call received by the wrapped service
    private static final class Call {
        final Method method;
        final Object[] arguments;

        Call(Method method, Object[] arguments) {
            this.method = method;
            this.arguments = arguments == null ? new Object[0] : arguments;
        }

        @Override
        public String toString() {
            return method.getName() + Arrays.toString(arguments);
        }
    }

    private final List<Call> calls = new ArrayList<>();
    // What the wrapped service answers to the last call
    private Object answer;

    // Neither the default value of the type nor the same for two calls that take a value
    private static Object value(Class<?> type, int seed) {
        if (type == boolean.class)
            return true;
        if (type == int.class)
            return seed;
        if (type == long.class)
            return (long) seed;
        if (type == float.class)
            return seed + 0.5f;
        if (type == String.class)
            return "text" + seed;
        if (type == Object.class)
            return new Object();
        if (type == List.class)
            return new ArrayList<>();
        if (type == SoundSettings.class)
            return new SoundSettings("sound" + seed);
        if (type.isInterface())
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                    (proxy, method, args) -> "equals".equals(method.getName()) ? proxy == args[0] : null);
        // A class without easy constructor: null goes through as well
        return null;
    }

    private Forwarding forwarding() {
        ISoundService wrapped = (ISoundService) Proxy.newProxyInstance(ISoundService.class.getClassLoader(),
                new Class<?>[]{ISoundService.class}, (proxy, method, args) -> {
                    calls.add(new Call(method, args));
                    answer = method.getReturnType() == void.class ? null : value(method.getReturnType(), 41);
                    return answer;
                });
        return new Forwarding(wrapped);
    }

    private static Object[] arguments(Method method) {
        Class<?>[] types = method.getParameterTypes();
        Object[] arguments = new Object[types.length];
        for (int i = 0; i < types.length; ++i)
            arguments[i] = value(types[i], i + 1);
        return arguments;
    }

    private static List<Method> contract() {
        return Arrays.stream(ISoundService.class.getMethods())
                .filter(method -> !Modifier.isStatic(method.getModifiers()) && !method.isSynthetic())
                .collect(Collectors.toList());
    }

    // The phases have an empty default: one that is not passed on would be lost without a word
    @Test
    void everyMethodAndEveryPhaseReachesTheWrappedService() throws ReflectiveOperationException {
        Forwarding forwarding = forwarding();
        int checked = 0;
        for (Method method : contract()) {
            if (method.isDefault() && method.getDeclaringClass() != IEngineService.class)
                continue;

            calls.clear();
            Object[] arguments = arguments(method);
            Object result = method.invoke(forwarding, arguments);
            assertEquals(1, calls.size(), method + " is not passed on");
            assertEquals(method.getName(), calls.get(0).method.getName());
            assertArrayEquals(method.getParameterTypes(), calls.get(0).method.getParameterTypes());
            assertArrayEquals(arguments, calls.get(0).arguments, method.toString());
            assertEquals(answer, result, method.toString());
            ++checked;
        }
        assertTrue(checked > 30, checked + " methods");
    }

    // Not overridden by the base: a subclass that overrides the complete form sees the short ones
    @Test
    void theShortFormsGoThroughTheCompleteOnes() throws ReflectiveOperationException {
        Forwarding forwarding = forwarding();
        int checked = 0;
        for (Method method : contract()) {
            if (!method.isDefault() || method.getDeclaringClass() == IEngineService.class)
                continue;

            assertThrows(NoSuchMethodException.class, () -> ForwardingSoundService.class.getDeclaredMethod(
                    method.getName(), method.getParameterTypes()), method + " is overridden");
            calls.clear();
            method.invoke(forwarding, arguments(method));
            assertEquals(1, calls.size(), method.toString());
            assertFalse(calls.get(0).method.isDefault(), method + " does not reach a complete form: " + calls);
            ++checked;
        }
        assertTrue(checked >= 5, checked + " short forms");
    }

    @Test
    void aWrapperNeedsAService() {
        assertThrows(NullPointerException.class, () -> new Forwarding(null));
    }

    // ---- In an engine ----

    private static final class Launches extends ForwardingSoundService {
        final List<String> seen = new ArrayList<>();

        Launches(ISoundService wrapped) {
            super(wrapped);
        }

        @Override
        public ISound play(SoundSettings settings) {
            ISound sound = super.play(settings);
            seen.add("play " + sound.name());
            return sound;
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch) {
            seen.add("once " + sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch);
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan) {
            seen.add("side " + pan + " " + sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch, pan);
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y) {
            seen.add("at " + x + " " + sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch, x, y);
        }

        @Override
        public ISoundGroup playTogether(SoundGroupSettings settings) {
            seen.add("together");
            return super.playTogether(settings);
        }
    }

    // An engine as the test kit runs it: its silent sound is wrapped too
    @Test
    void theEntitiesTheScriptsAndTheMusicsGoThroughTheWrapper(@TempDir Path folder) throws Exception {
        SoundBench.write(folder, "bell", 1);
        Files.copy(TestFiles.path("sounds/looped.ogg"), folder.resolve("sounds/looped.ogg"));
        SoundBench.compose(folder, "theme", "{\"layers\": [{\"name\": \"all\", \"sound\": \"looped\"}]}");

        Engine engine = HeadlessEngineTestAccess.start(new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "game";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().add(new SoundLoader());
                registry.resources().add(new MusicLoader());
                registry.services().wrap(EngineServices.SOUND, (started, sound) -> new Launches(sound));
            }
        }), folder, true);
        assertNotNull(engine);
        try {
            HeadlessEngineTestAccess.run(engine, () -> {
                Launches launches = assertInstanceOf(Launches.class, engine.sound());
                assertTrue(launches.isSilent());

                launches.play("bell");
                EntityWorld world = new EntityWorld();
                Entity mill = new Entity("mill").setBox(0, 0, 2, 2);
                mill.add(new SoundComponent(new SoundSettings("bell").loop()));
                world.add(mill);
                engine.scripting().eval("sound.play('bell')");
                engine.scripting().eval("sound.play('bell', 1, 1, nil, 0.5)");
                engine.scripting().eval("sound.playAt('bell', 3, 0)");
                engine.music().play("theme");
                engine.music().update();
                engine.music().lateUpdate();
                assertEquals(List.of("play bell", "play bell", "once bell", "side 0.5 bell", "at 3.0 bell",
                        "together"), launches.seen);

                engine.sound().lateUpdate();
                assertEquals(6, engine.sound().getUsedVoices());
                world.clear();
            });
        } finally {
            assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine));
        }
    }
}
