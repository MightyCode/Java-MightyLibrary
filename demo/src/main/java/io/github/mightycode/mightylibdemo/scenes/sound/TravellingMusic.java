package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.sound.MusicData;

/**
 * The music of the game between the two scenes of sounds of the demo, Sound2D and SoundMap2D: it goes on from one to
 * the other without a cut, and stops with any other departure, during the loading too. Each scene makes one: arrive()
 * in its init, travel() before it goes to the other scene, leave() in its release.
 */
public final class TravellingMusic {
    /** The music made by the code (GeneratedTune), there as long as one of the two scenes is. */
    public static final String GENERATED = "generatedtune";

    private final Engine engine;
    private boolean travelling;

    public TravellingMusic(Engine engine) {
        this.engine = engine;
    }

    /** The music of the other scene goes on, with the one made by the code that may be playing. */
    public void arrive() {
        if (!engine.resources().isExistingResource(MusicData.class, GENERATED))
            engine.resources().addResourceAndSetUp(MusicData.class, new MusicData(GENERATED, GeneratedTune.music()));
    }

    /** The next scene is the other one: leave() keeps the music. */
    public void travel() {
        travelling = true;
    }

    /** The music would go on in the next scene: stopped, unless that scene is the other one. */
    public void leave() {
        if (travelling)
            return;
        engine.music().stop(0);
        if (engine.resources().isExistingResource(MusicData.class, GENERATED))
            engine.resources().deleteResource(MusicData.class, GENERATED);
    }
}
