package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.ForwardingSoundService;
import io.github.mightycode.mightylib.sounds.ISoundService;

import java.util.function.Consumer;

/** The service of sound of an engine under test: tells the sounds asked to it instead of playing them. */
final class HeardSounds extends ForwardingSoundService {
    // Those of the screens, by name: move, validate and back
    static final String SCREEN_SOUNDS = "src/test/resources/screen-sounds";

    private final Consumer<SoundData> heard;

    private HeardSounds(ISoundService wrapped, Consumer<SoundData> heard) {
        super(wrapped);
        this.heard = heard;
    }

    // With the loader of the sounds, which a game adds itself
    static void Wrap(EngineRegistry registry, Consumer<SoundData> heard) {
        registry.resources().add(new SoundLoader());
        registry.services().wrap(EngineServices.SOUND, (engine, sound) -> new HeardSounds(sound, heard));
    }

    static IPlugin Plugin(String namespace, Consumer<SoundData> heard) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { Wrap(registry, heard); }
        };
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch) { heard.accept(sound); }
}
