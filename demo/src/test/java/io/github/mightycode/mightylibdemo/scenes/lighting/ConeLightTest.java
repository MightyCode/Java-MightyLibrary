package io.github.mightycode.mightylibdemo.scenes.lighting;

import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The cone of the zone custom of Lighting2D without GL: the box it gives the lighting (its place, the ends of its arc,
// the axes its arc crosses), the values it refuses
class ConeLightTest {
    private static final float HALF_PI = (float) (Math.PI * 0.5);

    private static Vector4f box(ConeLight cone, float x, float y) {
        Vector4f out = new Vector4f();
        assertTrue(cone.bounds(x, y, out));
        return out;
    }

    private static void assertBox(float left, float top, float right, float bottom, Vector4f box) {
        assertEquals(left, box.x, 1e-3f, "left");
        assertEquals(top, box.y, 1e-3f, "top");
        assertEquals(right, box.z, 1e-3f, "right");
        assertEquals(bottom, box.w, 1e-3f, "bottom");
    }

    @Test
    void theBoxOfANarrowConeHoldsItsPlaceAndItsArc() {
        ConeLight cone = new ConeLight(100f, (float) (Math.PI / 6.0));
        // Along x: its arc crosses the x axis, its ends at 30 degrees on each side
        assertBox(10f, -30f, 110f, 70f, box(cone, 10f, 20f));
    }

    @Test
    void theBoxFollowsTheDirection() {
        ConeLight cone = new ConeLight(100f, (float) (Math.PI / 6.0)).setDirection(HALF_PI);
        // Down the screen (y down)
        assertBox(-50f, 0f, 50f, 100f, box(cone, 0f, 0f));
        // More than a turn is the same direction
        cone.setDirection(HALF_PI + (float) (Math.PI * 6.0));
        assertBox(-50f, 0f, 50f, 100f, box(cone, 0f, 0f));
        // Between two axes: no axis crossed, the ends of the arc and its place only
        cone.setHalfAngle((float) (Math.PI / 12.0)).setDirection((float) (Math.PI / 4.0));
        Vector4f box = box(cone, 0f, 0f);
        assertBox(0f, 0f, 86.603f, 86.603f, box);
    }

    @Test
    void aFullDiscIsTheSquareAroundIt() {
        ConeLight cone = new ConeLight(100f, (float) Math.PI).setDirection(1f);
        assertBox(-100f, -100f, 100f, 100f, box(cone, 0f, 0f));
    }

    @Test
    void valuesOutOfRangeAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new ConeLight(0f, 1f));
        assertThrows(IllegalArgumentException.class, () -> new ConeLight(Float.NaN, 1f));
        assertThrows(IllegalArgumentException.class, () -> new ConeLight(10f, 0f));
        assertThrows(IllegalArgumentException.class, () -> new ConeLight(10f, 3.2f));
    }
}
