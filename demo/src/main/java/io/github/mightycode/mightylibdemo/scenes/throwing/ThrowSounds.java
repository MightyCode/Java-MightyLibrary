package io.github.mightycode.mightylibdemo.scenes.throwing;

import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;

/**
 * What Throw2D lets hear of its level: the wind of the turn while the player aims and the projectile flies, louder when
 * it is stronger and on the side it blows to, held by a pause of the game, and the impact on its side of the screen. It
 * reads the level and changes nothing of it.
 */
public final class ThrowSounds {
    private static final float FADE_SECONDS = 0.3f;

    private final ISoundService sounds;
    private final SoundData impact;
    // One for the scene, started again at each turn; null before the first one
    private ISound wind;
    private boolean held;
    private EThrowPhase phase = EThrowPhase.MENU;

    /** The sounds of the batch "throw" are loaded. */
    public ThrowSounds(ISoundService sounds, Resources resources) {
        this.sounds = sounds;
        impact = resources.getResource(SoundData.class, "throwimpact");
    }

    /** After the tick of the level and of the field, which gives the place of the impact on the screen. */
    public void update(ThrowLevel level, ThrowField field, boolean paused) {
        EThrowPhase before = phase;
        phase = level.phase();
        boolean blew = isWindy(before), blows = isWindy(phase);
        if (blows && !blew) {
            if (wind == null)
                wind = sounds.play(new SoundSettings("throwwind").node("sfx").loop());
            wind.setPan(windPan(level.wind())).setVolume(Math.abs(level.wind()) / ThrowLevel.MAX_WIND).play();
            held = false;
        } else if (!blows && blew) {
            wind.stop(FADE_SECONDS);
        }
        if (blows && paused != held) {
            held = paused;
            if (paused)
                wind.pause();
            else
                wind.play();
        }

        if (phase == EThrowPhase.LANDED && before != EThrowPhase.LANDED && !level.isPassed())
            sounds.playOnce(impact, null, level.isHeavy() ? 1 : 0.6f, 1, screenPan(field.screenX(level.x())));
    }

    private static boolean isWindy(EThrowPhase phase) {
        return phase == EThrowPhase.AIM || phase == EThrowPhase.FLIGHT;
    }

    /** The side this wind blows to: -1 for the strongest one to the left, 1 to the right. */
    static float windPan(float wind) {
        return Math.max(-1, Math.min(1, wind / ThrowLevel.MAX_WIND));
    }

    /** The side of this place of the screen, in units from its left side. */
    static float screenPan(float x) {
        return Math.max(-1, Math.min(1, 2 * x / ThrowField.WIDTH - 1));
    }

    /** Silent at once. */
    public void stop() {
        if (wind != null)
            wind.stop();
    }

    /** The loop of the wind, null before the first aim. */
    public ISound wind() {
        return wind;
    }
}
