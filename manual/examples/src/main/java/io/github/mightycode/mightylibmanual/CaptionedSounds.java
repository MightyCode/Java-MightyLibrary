package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.ServiceKey;
import io.github.mightycode.mightylib.sounds.ForwardingSoundService;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** The example of what a game puts around the sound: the names of the last sounds launched, for its captions. */
public final class CaptionedSounds {
    private CaptionedSounds() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new CaptionsPlugin());
    }

    // @start region=plugin
    private static final class CaptionsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "harbor";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new SoundLoader());
            registry.services().register(Captions.KEY, engine -> new Captions());
            registry.services().wrap(EngineServices.SOUND, ListenedSounds::new);
        }
    }
    // @end

    // @start region=wrapper
    /** Tells the captions what is launched, and changes nothing else: every other call goes to the service. */
    private static final class ListenedSounds extends ForwardingSoundService {
        private final Engine engine;

        ListenedSounds(Engine engine, ISoundService wrapped) {
            super(wrapped);
            this.engine = engine;
        }

        // Created after the sound: a service that plays a sound as it starts is too early for them
        private void caption(String name) {
            if (engine.hasService(Captions.KEY))
                engine.service(Captions.KEY).add(name);
        }

        @Override
        public ISound play(SoundSettings settings) {
            caption(settings.name());
            return super.play(settings);
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch) {
            caption(sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch);
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan) {
            caption(sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch, pan);
        }

        @Override
        public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y) {
            caption(sound.getDataName());
            super.playOnce(sound, gainNode, volume, pitch, x, y);
        }
    }
    // @end

    // @start region=captions
    /** The last sounds launched, from the oldest: the scene draws them. */
    public static final class Captions implements IEngineService {
        public static final ServiceKey<Captions> KEY =
                ServiceKey.of(Identifier.of("harbor", "captions"), Captions.class);
        private static final int LINES = 3;

        private final Deque<String> names = new ArrayDeque<>();

        void add(String name) {
            if (names.size() == LINES)
                names.removeFirst();
            names.addLast(name);
        }

        public List<String> names() {
            return List.copyOf(names);
        }
    }
    // @end
}
