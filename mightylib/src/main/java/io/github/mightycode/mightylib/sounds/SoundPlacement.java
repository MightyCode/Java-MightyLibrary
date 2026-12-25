package io.github.mightycode.mightylib.sounds;

/** What the place of a sound does to it: the part of its volume left by the distance, the side it is heard from. */
final class SoundPlacement {
    private SoundPlacement() {}

    /**
     * From the listener to the nearest point of a source that has an extent, along one axis, 0 inside it.
     *
     * @param gap  from the listener to the center of the source
     * @param size of the source along this axis, 0 for a point
     */
    static float Gap(float gap, float size) {
        float outside = Math.abs(gap) - size / 2;
        return outside > 0 ? Math.copySign(outside, gap) : 0;
    }

    static float Distance(float gapX, float gapY) {
        return (float) Math.sqrt(gapX * gapX + gapY * gapY);
    }

    /**
     * From 0 to 1: 1 up to the full volume radius, the falloff between it and the range, exactly 0 from the range on (a
     * radius beyond the range: 1 up to the range).
     */
    static float Volume(float distance, float fullVolumeRadius, float range, ISoundFalloff falloff) {
        if (!(distance < range))
            return 0;
        if (distance <= fullVolumeRadius)
            return 1;
        float volume = falloff.volume((distance - fullVolumeRadius) / (range - fullVolumeRadius));
        // NaN too
        if (!(volume > 0))
            return 0;
        return Math.min(volume, 1);
    }

    /**
     * From -1 (left) to 1 (right), 0 in front of the listener; before the strength of the pan.
     *
     * @param gap      from the listener to the sound along x: the vertical distance changes the volume only
     * @param panWidth the gap from which the sound is fully on its side
     */
    static float Side(float gap, float panWidth) {
        return Math.max(-1, Math.min(1, gap / panWidth));
    }
}
