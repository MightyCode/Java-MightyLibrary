package io.github.mightycode.mightylib.sounds;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The settings of a sound: default values, copy, refused values
class SoundSettingsTest {
    @Test
    void theDefaultValuesPlayTheSoundAsRecorded() {
        SoundSettings settings = new SoundSettings("chime");
        assertEquals("chime", settings.name());
        assertEquals(SoundSettings.DEFAULT_NODE, settings.node());
        assertEquals(1, settings.volume());
        assertEquals(1, settings.pitch());
        assertEquals(1, settings.referenceDistance());
        assertEquals(0, settings.delay());
        assertEquals(ESoundPriority.NORMAL, settings.priority());
        assertFalse(settings.isLooping());
        assertFalse(settings.isRelative());
        assertFalse(settings.isAcrossScenes());
        assertThrows(NullPointerException.class, () -> new SoundSettings(null));
        assertThrows(NullPointerException.class, () -> settings.priority(null));
    }

    @Test
    void aCopyKeepsEveryValueAndNothingOfTheChangesAfterIt() {
        SoundSettings settings = new SoundSettings("chime").node("music").volume(0.3f).pitch(1.2f).loop()
                .priority(ESoundPriority.HIGH).resumable(false).acrossScenes().delay(2).relative()
                .position(1, 2, 3).speed(new Vector3f(4, 5, 6)).referenceDistance(7);
        SoundSettings copy = settings.copy();
        settings.node(null).volume(1).pitch(1).loop(false).priority(ESoundPriority.LOW).resumable(true)
                .acrossScenes(false).delay(0).relative(false).position(new Vector3f()).speed(new Vector3f())
                .referenceDistance(1);

        assertEquals("music", copy.node());
        assertEquals(0.3f, copy.volume());
        assertEquals(1.2f, copy.pitch());
        assertTrue(copy.isLooping());
        assertEquals(ESoundPriority.HIGH, copy.priority());
        assertFalse(copy.isResumable());
        assertTrue(copy.isAcrossScenes());
        assertEquals(2, copy.delay());
        assertTrue(copy.isRelative());
        assertEquals(new Vector3f(1, 2, 3), copy.position());
        assertEquals(new Vector3f(4, 5, 6), copy.speed());
        assertEquals(7, copy.referenceDistance());

        copy.position().set(9);
        assertEquals(new Vector3f(1, 2, 3), copy.position(), "a copy is given");
    }

    @Test
    void aLoopingSoundIsResumableUnlessTheGameChooses() {
        assertFalse(new SoundSettings("chime").isResumable());
        assertTrue(new SoundSettings("chime").loop().isResumable());
        assertTrue(new SoundSettings("talk").resumable(true).isResumable());
    }

    @Test
    void valuesThatMeanNothingAreRefused() {
        SoundSettings settings = new SoundSettings("chime");
        for (float bad : new float[]{-0.1f, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> settings.volume(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.pitch(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.delay(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.referenceDistance(bad));
        }
        assertThrows(IllegalArgumentException.class, () -> settings.pitch(0));
        assertThrows(IllegalArgumentException.class, () -> settings.referenceDistance(0));
        settings.volume(0);
        assertEquals(1, settings.pitch(), "a refused value changes nothing");
    }
}
