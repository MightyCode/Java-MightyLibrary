package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The settings of a sound: default values, copy, refused values
class SoundSettingsTest {
    @Test
    void theDefaultValuesPlayTheSoundAsRecorded() {
        SoundSettings settings = new SoundSettings("chime");
        assertEquals("chime", settings.name());
        assertNull(settings.node(), "not given");
        assertEquals(1, settings.volume());
        assertEquals(1, settings.pitch());
        assertEquals(0, settings.fullVolumeRadius());
        assertEquals(0, settings.width(), "a point");
        assertEquals(0, settings.height(), "a point");
        assertEquals(0, settings.range(), "from the view");
        assertEquals(0, settings.panWidth(), "from the view");
        assertSame(ISoundFalloff.LINEAR, settings.falloff());
        assertEquals(0, settings.delay());
        assertEquals(0, settings.startAt());
        assertNull(settings.priority(), "not given");
        assertFalse(settings.isLooping());
        assertFalse(settings.isPlaced());
        assertFalse(settings.isPanned());
        assertEquals(0, settings.pan());
        assertFalse(settings.isAcrossScenes());
        assertThrows(NullPointerException.class, () -> new SoundSettings(null));
        assertThrows(NullPointerException.class, () -> settings.falloff(null));
    }

    @Test
    void aCopyKeepsEveryValueAndNothingOfTheChangesAfterIt() {
        SoundSettings settings = new SoundSettings("chime").node("music").volume(0.3f).pitch(1.2f).loop()
                .priority(ESoundPriority.HIGH).resumable(false).acrossScenes().delay(2).startAt(8)
                .position(1, 2).size(3, 4).range(5).fullVolumeRadius(6).panWidth(7).falloff(ISoundFalloff.QUADRATIC);
        SoundSettings copy = settings.copy();
        settings.node(null).volume(1).pitch(1).loop(false).priority(ESoundPriority.LOW).resumable(true)
                .acrossScenes(false).delay(0).startAt(0).position(0, 0).size(0, 0).range(1).fullVolumeRadius(0).panWidth(1)
                .falloff(ISoundFalloff.LINEAR);

        assertEquals("music", copy.node());
        assertEquals(0.3f, copy.volume());
        assertEquals(1.2f, copy.pitch());
        assertTrue(copy.isLooping());
        assertEquals(ESoundPriority.HIGH, copy.priority());
        assertFalse(copy.isResumable());
        assertTrue(copy.isAcrossScenes());
        assertEquals(2, copy.delay());
        assertEquals(8, copy.startAt());
        assertTrue(copy.isPlaced());
        assertEquals(1, copy.x());
        assertEquals(2, copy.y());
        assertEquals(3, copy.width());
        assertEquals(4, copy.height());
        assertEquals(5, copy.range());
        assertEquals(6, copy.fullVolumeRadius());
        assertEquals(7, copy.panWidth());
        assertSame(ISoundFalloff.QUADRATIC, copy.falloff());
    }

    @Test
    void aTargetAndAPositionReplaceEachOther() {
        ITarget2D target = out -> out.set(1, 2);
        SoundSettings settings = new SoundSettings("chime").follow(target);
        assertTrue(settings.isPlaced());
        assertSame(target, settings.copy().target());
        settings.position(3, 4);
        assertNull(settings.target());
        assertEquals(0, settings.follow(target).x());
    }

    @Test
    void aSideAndAPlaceReplaceEachOther() {
        SoundSettings settings = new SoundSettings("chime").position(3, 4).pan(-0.7f);
        assertFalse(settings.isPlaced());
        assertEquals(0, settings.x());
        SoundSettings copy = settings.copy();
        assertTrue(settings.position(3, 4).isPlaced());
        assertFalse(settings.isPanned());
        assertEquals(0, settings.pan());
        assertTrue(copy.isPanned());
        assertEquals(-0.7f, copy.pan());

        settings.follow(out -> out.set(1, 2)).pan(0);
        assertNull(settings.target());
        assertTrue(settings.isPanned(), "in the middle, but given");
        assertFalse(settings.follow(out -> out.set(1, 2)).isPanned());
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
            assertThrows(IllegalArgumentException.class, () -> settings.startAt(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.range(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.fullVolumeRadius(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.panWidth(bad));
            assertThrows(IllegalArgumentException.class, () -> settings.size(bad, 1));
            assertThrows(IllegalArgumentException.class, () -> settings.size(1, bad));
        }
        assertThrows(IllegalArgumentException.class, () -> settings.pitch(0));
        assertThrows(IllegalArgumentException.class, () -> settings.range(0));
        assertThrows(IllegalArgumentException.class, () -> settings.panWidth(0));
        assertThrows(IllegalArgumentException.class, () -> settings.position(Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> settings.position(0, Float.NEGATIVE_INFINITY));
        assertThrows(NullPointerException.class, () -> settings.follow(null));
        for (float bad : new float[]{-1.1f, 1.1f, Float.NaN})
            assertThrows(IllegalArgumentException.class, () -> settings.pan(bad));
        assertFalse(settings.isPanned());
        assertFalse(settings.isPlaced());
        settings.volume(0);
        assertEquals(1, settings.pitch(), "a refused value changes nothing");
    }
}
