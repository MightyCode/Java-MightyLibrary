package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;

/**
 * The example of a music service of a game: a jukebox that plays a file once, without layers nor mixes. The scenes, the
 * scripts and the rest of the game ask it as they ask the one of the engine.
 */
public final class JukeboxMusic implements IMusicService {
    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new JukeboxPlugin()).setGainTreePath("sounds/harbor.gaintree");
    }

    // @start region=plugin
    private static final class JukeboxPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "harbor";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new SoundLoader());
            registry.services().replace(EngineServices.MUSIC,
                    engine -> new JukeboxMusic(engine.service(EngineServices.SOUND))).requires(EngineServices.SOUND);
        }
    }
    // @end

    // @start region=service
    private static final float FADE = 1;

    private final ISoundService sounds;
    // Null while nothing plays
    private ISound record;

    JukeboxMusic(ISoundService sounds) {
        this.sounds = sounds;
    }

    @Override
    public void play(String name, String mix, float fade) {
        if (name.equals(current())) {
            resume();
            return;
        }
        stop(fade);
        // Under the volume of the music, across the scenes, and never without a voice
        record = sounds.play(new SoundSettings(name).node("music").acrossScenes().priority(ESoundPriority.ALWAYS));
    }

    @Override
    public void stop(float fade) {
        if (record != null)
            record.stop(fade);
        record = null;
    }

    @Override
    public String current() {
        return record == null || record.state() == ESoundState.ENDED ? null : record.name();
    }
    // @end

    @Override
    public void play(String name) { play(name, null, FADE); }

    @Override
    public void play(String name, float fade) { play(name, null, fade); }

    @Override
    public void play(String name, String mix) { play(name, mix, FADE); }

    @Override
    public void stop() { stop(FADE); }

    @Override
    public void pause() {
        if (record != null)
            record.pause();
    }

    @Override
    public void resume() {
        if (isPaused())
            record.play();
    }

    @Override
    public boolean isPaused() { return record != null && record.state() == ESoundState.PAUSED; }

    @Override
    public double position() { return record == null ? 0 : record.playedSeconds(); }

    // No layer, no mix, no beat
    @Override
    public void mix(String mix) {}

    @Override
    public void mix(String mix, float fade) {}

    @Override
    public void setLayerVolume(String layer, float volume, float fade) {}

    @Override
    public float layerVolume(String layer) { return 0; }

    @Override
    public String currentMix() { return null; }

    @Override
    public double beat() { return Double.NaN; }
}
