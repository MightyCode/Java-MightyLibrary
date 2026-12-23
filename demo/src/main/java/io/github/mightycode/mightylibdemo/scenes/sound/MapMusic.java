package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.sounds.IMusicService;

import java.util.List;

/**
 * The music of SoundMap2D: the one that comes from Sound2D goes on, else the music in layers; its mood changes, and it
 * waits while the machine (LayeredMachine), that plays the same files, is heard. Without GL.
 */
public final class MapMusic {
    /** The music in layers. */
    public static final String MUSIC = "cave";

    private final Engine engine;
    private final IMusicService service;
    // Paused by this class, near the machine
    private boolean held;

    public MapMusic(Engine engine) {
        this.engine = engine;
        service = engine.music();
    }

    /** A music paused in Sound2D is heard again: no key of the map would resume it. */
    public void launch() {
        service.resume();
        if (service.current() == null)
            service.play(MUSIC);
    }

    /** Two times of the same music at once would be noise: at each tick, whether the machine is heard. */
    public void holdNear(boolean machineHeard) {
        if (machineHeard == held)
            return;
        if (held) {
            held = false;
            service.resume();
        } else if (!service.isPaused()) {
            held = true;
            service.pause();
        }
    }

    /** The next mix of the music in layers, played again if another one is. */
    public void nextMood() {
        if (!MUSIC.equals(service.current())) {
            service.play(MUSIC);
            // The launch of a music ends the pause: the next holdNear pauses it again
            held = false;
            return;
        }
        Music described = engine.resources().getResource(MusicData.class, MUSIC).music();
        if (described == null || described.mixes().isEmpty())
            return;
        List<String> mixes = described.mixes();
        service.mix(mixes.get((mixes.indexOf(service.currentMix()) + 1) % mixes.size()));
    }

    /** The music goes on in the next scene, if it goes there. */
    public void close() {
        holdNear(false);
    }
}
