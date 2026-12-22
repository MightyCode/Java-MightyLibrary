package io.github.mightycode.mightylib.sounds;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The volume left by the distance and the pan of a placed sound
class SoundPlacementTest {
    private static final float EPSILON = 1e-5f;

    private static float linear(float distance, float radius, float range) {
        return SoundPlacement.Volume(distance, radius, range, ISoundFalloff.LINEAR);
    }

    @Test
    void theVolumeFallsFromTheRadiusToTheRange() {
        assertEquals(1, linear(0, 0, 10));
        assertEquals(0.5f, linear(5, 0, 10), EPSILON);
        assertEquals(1, linear(2, 2, 10));
        assertEquals(0.5f, linear(6, 2, 10), EPSILON);
        assertEquals(0.25f, SoundPlacement.Volume(6, 2, 10, ISoundFalloff.QUADRATIC), EPSILON);
    }

    @Test
    void theVolumeIsExactlyZeroFromTheRangeOn() {
        ISoundFalloff loud = distance -> 1;
        for (float distance : new float[]{10, 10.001f, 1e30f, Float.POSITIVE_INFINITY, Float.NaN}) {
            assertEquals(0, linear(distance, 0, 10));
            assertEquals(0, SoundPlacement.Volume(distance, 0, 10, loud), "whatever the falloff");
        }
        assertEquals(1, SoundPlacement.Volume(9.99f, 0, 10, loud));
    }

    @Test
    void nothingJumpsAtTheRadiusNorAtTheRange() {
        for (ISoundFalloff falloff : new ISoundFalloff[]{ISoundFalloff.LINEAR, ISoundFalloff.QUADRATIC}) {
            assertEquals(1, SoundPlacement.Volume(2.001f, 2, 10, falloff), 0.001f);
            assertEquals(0, SoundPlacement.Volume(9.999f, 2, 10, falloff), 0.001f);
            float previous = 1;
            for (int i = 0; i <= 100; ++i) {
                float volume = SoundPlacement.Volume(i / 10f, 2, 10, falloff);
                assertTrue(volume <= previous, "at " + i / 10f);
                previous = volume;
            }
        }
    }

    @Test
    void aRadiusBeyondTheRangeKeepsTheFullVolumeUpToIt() {
        for (float radius : new float[]{10, 20}) {
            assertEquals(1, linear(9.9f, radius, 10));
            assertEquals(0, linear(10, radius, 10));
        }
    }

    @Test
    void whatAFalloffGivesIsKeptFromZeroToOne() {
        assertEquals(0, SoundPlacement.Volume(5, 0, 10, distance -> Float.NaN));
        assertEquals(0, SoundPlacement.Volume(5, 0, 10, distance -> -1));
        assertEquals(1, SoundPlacement.Volume(5, 0, 10, distance -> 3));
        assertEquals(1, SoundPlacement.Volume(5, 0, 10, distance -> Float.POSITIVE_INFINITY));
    }

    // From a listener at the origin
    private static float distance(float x, float y, float width, float height) {
        return SoundPlacement.Distance(SoundPlacement.Gap(x, width), SoundPlacement.Gap(y, height));
    }

    @Test
    void theDistanceOfABoxIsTheOneOfItsNearestPoint() {
        assertEquals(0, distance(3, -1, 8, 4), "inside");
        assertEquals(0, distance(4, 2, 8, 4), "at its corner");
        assertEquals(6, distance(10, 1, 8, 4), EPSILON, "in front of a side");
        assertEquals(6, distance(-10, 1, 8, 4), EPSILON);
        assertEquals(5, distance(7, -6, 8, 4), EPSILON, "from a corner");
        assertEquals(-6, SoundPlacement.Gap(-10, 8), EPSILON, "on its side");
        assertEquals(0, SoundPlacement.Gap(-3, 8));
    }

    @Test
    void aBoxWithoutSizeIsAPoint() {
        for (float gap : new float[]{0, 0.1f, -7, 1e6f})
            assertEquals(gap, SoundPlacement.Gap(gap, 0));
        assertEquals(5, distance(3, -4, 0, 0), EPSILON);
    }

    @Test
    void nothingJumpsAtTheEdgeOfABox() {
        float previous = SoundPlacement.Gap(-6, 8);
        for (int i = -599; i <= 600; ++i) {
            float gap = SoundPlacement.Gap(i / 100f, 8);
            assertTrue(gap >= previous && gap - previous < 0.011f, "at " + i / 100f);
            previous = gap;
        }
    }

    @Test
    void thePanGrowsWithTheHorizontalGap() {
        assertEquals(0, SoundPlacement.Pan(0, 10, 1));
        assertEquals(0.5f, SoundPlacement.Pan(5, 10, 1), EPSILON);
        for (float gap : new float[]{0.1f, 3, 10, 50, Float.POSITIVE_INFINITY})
            assertEquals(-SoundPlacement.Pan(gap, 10, 0.8f), SoundPlacement.Pan(-gap, 10, 0.8f), "both sides alike");
        assertEquals(1, SoundPlacement.Pan(10, 10, 1));
        assertEquals(1, SoundPlacement.Pan(1000, 10, 1));
    }

    @Test
    void theStrengthBringsThePanToTheCenter() {
        assertEquals(0.4f, SoundPlacement.Pan(5, 10, 0.8f), EPSILON);
        assertEquals(0.8f, SoundPlacement.Pan(1000, 10, 0.8f), EPSILON);
        assertEquals(0, SoundPlacement.Pan(1000, 10, 0));
        assertEquals(0, SoundPlacement.Pan(-1000, 10, 0), EPSILON);
    }
}
