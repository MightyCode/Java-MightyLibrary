package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISoundGroup;
import io.github.mightycode.mightylib.sounds.SoundGroupSettings;

/**
 * The zone group of SoundMap2D, without GL: a machine of three floors, a sound each, played together to the sample
 * (ISoundService.playTogether). A group has no place in the world: the volume of each floor is set from the place of
 * the character, the loudest at its floor, silent far from the machine, where the three wait for their next hearing.
 */
public final class LayeredMachine {
    /** From the bottom to the top. */
    public static final int FLOORS = 3;

    private static final String[] SOUNDS = {"cavebass", "cavepad", "cavearpeggio"};
    private static final String NODE = "sfx";
    private static final float VOLUME = 0.7f;
    // Units around the zone over which the machine goes silent
    private static final float FADE = 150;
    // In floors, from the middle of one to where it is no longer heard
    private static final float SPAN = 1.5f;

    private final ISoundGroup group;
    private boolean heard;

    public LayeredMachine(Engine engine) {
        SoundGroupSettings settings = new SoundGroupSettings().node(NODE).loop();
        for (String sound : SOUNDS)
            settings.sound(engine.resources().getResource(SoundData.class, sound), 0);
        group = engine.sound().playTogether(settings);
        group.pause();
    }

    /** The volumes for a character at this place of the world. */
    public void update(float x, float y) {
        boolean near = false;
        for (int floor = 0; floor < FLOORS; ++floor) {
            float volume = VolumeAt(floor, x, y);
            group.setVolume(floor, volume);
            near |= volume > 0;
        }
        if (near == heard)
            return;
        heard = near;
        if (heard)
            group.play();
        else
            group.pause();
    }

    static float VolumeAt(int floor, float x, float y) {
        float[] zone = SoundMapPlaces.GROUP;
        float dx = Math.max(Math.max(zone[0] - x, x - zone[0] - zone[2]), 0);
        float dy = Math.max(Math.max(zone[1] - y, y - zone[1] - zone[3]), 0);
        float around = Math.max(0, 1 - (float) Math.hypot(dx, dy) / FADE);
        float floors = Math.abs(y - (FloorTop(floor) + FloorHeight() / 2)) / FloorHeight();
        return VOLUME * around * Math.max(0, 1 - floors / SPAN);
    }

    static float FloorHeight() {
        return SoundMapPlaces.GROUP[3] / FLOORS;
    }

    static float FloorTop(int floor) {
        return SoundMapPlaces.GROUP[1] + (FLOORS - 1 - floor) * FloorHeight();
    }

    /** The character is near enough to hear it. */
    public boolean isHeard() {
        return heard;
    }

    public float volume(int floor) {
        return group.volume(floor);
    }

    ISoundGroup group() {
        return group;
    }

    public void close() {
        group.stop();
    }
}
