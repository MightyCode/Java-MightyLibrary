package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundFalloff;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;

/**
 * The example of the sounds: a harbor (assets/harbor/sounds), its waves heard along the quay, a gull, the steps of the
 * player. The world is counted in tiles.
 */
public final class HarborSounds {
    private HarborSounds() {}

    // @start region=config
    /** The settings of the game: its volumes are in assets/harbor/sounds/harbor.gaintree. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new HarborPlugin()).setGainTreePath("sounds/harbor.gaintree");
    }

    private static final class HarborPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "harbor";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new SoundLoader());
            registry.options().register(AMBIENCE_VOLUME, SoundOptions.nodeVolume("ambience"));
        }
    }
    // @end

    // @start region=play
    /** A sound heard once, everywhere, by the name of its file: sounds/gull.wav. */
    public static void cry(Engine engine) {
        engine.sound().play("gull");
    }
    // @end

    // @start region=place
    /** The water along the quay, a box of 40 x 2 tiles: its nearest side is heard. */
    public static ISound waves(Engine engine, float x, float y) {
        return engine.sound().play(new SoundSettings("waves").loop().node("ambience").volume(0.8f)
                .position(x, y).size(40, 2).range(15).fullVolumeRadius(2));
    }

    /** The player hears, not the camera. */
    public static void listenFrom(Engine engine, ITarget2D player) {
        engine.sound().getListener().follow(player);
    }
    // @end

    // @start region=once
    /** One step: nothing to keep, nothing allocated. */
    public static void step(Engine engine, float x, float y) {
        engine.sound().playOnce(engine.resources().getResource(SoundData.class, "step"), x, y);
    }
    // @end

    // @start region=pan
    /** A gull out of the screen, on its left or on its right: it has no place in the world. */
    public static ISound cryFrom(Engine engine, boolean left) {
        return engine.sound().play(new SoundSettings("gull").pan(left ? -0.7f : 0.7f));
    }
    // @end

    // @start region=volumes
    /** What the player sets, kept by the engine: every sound of the ambience, at once. */
    public static final Option<Float> AMBIENCE_VOLUME = SoundOptions.volume("harbor:sound.ambience").label("Ambience");

    /** What the game does: under water, everything but the music is far away, in half a second. */
    public static void dive(Engine engine, boolean under) {
        engine.sound().changeGain("sfx", under ? 0.2f : 1, 0.5f);
    }
    // @end

    // @start region=description
    /** The same thing as a file sounds/gulls.sound: cries that never sound alike, three at once at most. */
    public static void describeGulls(Engine engine) {
        SoundData gulls = new SoundData("gulls", null);
        gulls.setDescription(SoundDescription.builder()
                .variant("gull")
                .volume(0.7f, 1).pitch(0.85f, 1.2f)
                .priority(ESoundPriority.LOW).range(25).maxVoices(3).build());
        engine.resources().addResourceAndSetUp(SoundData.class, gulls);
    }
    // @end

    // @start region=falloff
    /** Whole in the tavern, then gone in a few steps: a room without walls. */
    public static final ISoundFalloff ROOM = distance -> distance < 0.7f ? 1 : (1 - distance) / 0.3f;

    public static ISound tavern(Engine engine, float x, float y) {
        return engine.sound().play(new SoundSettings("waves").loop().position(x, y).range(10).falloff(ROOM));
    }
    // @end
}
