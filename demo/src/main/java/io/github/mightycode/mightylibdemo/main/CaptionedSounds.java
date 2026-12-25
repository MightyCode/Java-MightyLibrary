package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ForwardingSoundService;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;

/**
 * What the demo puts around the sound of the engine (DemoPlugin, registry.services().wrap): every sound launched, by
 * the code, an entity or a script, told to the captions (CaptionsService), and played as it would be without it.
 */
final class CaptionedSounds extends ForwardingSoundService {
    private final Engine engine;

    CaptionedSounds(Engine engine, ISoundService wrapped) {
        super(wrapped);
        this.engine = engine;
    }

    // Read at each use: created after the sound. Null before, and in an engine that has none
    private CaptionsService captions() {
        return engine.hasService(CaptionsService.KEY) ? engine.service(CaptionsService.KEY) : null;
    }

    @Override
    public ISound play(SoundSettings settings) {
        ISound sound = super.play(settings);
        CaptionsService captions = captions();
        if (captions != null)
            captions.launched(sound);
        return sound;
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch) {
        super.playOnce(sound, gainNode, volume, pitch);
        CaptionsService captions = captions();
        if (captions != null)
            captions.played(sound);
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float pan) {
        super.playOnce(sound, gainNode, volume, pitch, pan);
        CaptionsService captions = captions();
        if (captions != null)
            captions.played(sound, pan * getPanStrength());
    }

    @Override
    public void playOnce(SoundData sound, String gainNode, float volume, float pitch, float x, float y) {
        super.playOnce(sound, gainNode, volume, pitch, x, y);
        CaptionsService captions = captions();
        if (captions != null)
            captions.played(sound, x, y, getListener());
    }
}
