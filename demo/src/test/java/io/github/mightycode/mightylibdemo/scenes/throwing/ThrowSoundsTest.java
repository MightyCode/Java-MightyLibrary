package io.github.mightycode.mightylibdemo.scenes.throwing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The sides the sounds of Throw2D are heard on
class ThrowSoundsTest {
    @Test
    void theWindIsOnTheSideItBlowsTo() {
        assertEquals(1, ThrowSounds.windPan(ThrowLevel.MAX_WIND));
        assertEquals(-0.5f, ThrowSounds.windPan(-ThrowLevel.MAX_WIND / 2));
        assertEquals(0, ThrowSounds.windPan(0));
    }

    @Test
    void anImpactIsOnItsSideOfTheScreen() {
        assertEquals(-1, ThrowSounds.screenPan(0));
        assertEquals(0, ThrowSounds.screenPan(ThrowField.WIDTH / 2));
        assertEquals(1, ThrowSounds.screenPan(ThrowField.WIDTH));
        assertEquals(1, ThrowSounds.screenPan(ThrowField.WIDTH * 2));
        assertEquals(-1, ThrowSounds.screenPan(-5));
    }
}
