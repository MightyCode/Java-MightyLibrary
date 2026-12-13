package io.github.mightycode.mightylib.scenes.camera;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The point on the edge of the screen and the direction of a box out of the view, under a camera of 480 x 270 pixels
class OffscreenIndicator2DTest {
    private Camera2D camera;
    private OffscreenIndicator2D indicator;

    // A window that was never created, with a virtual size of 480 x 270: no GL
    private static WindowInfo windowInfo() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        WindowInfo info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
        return info;
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        camera = new Camera2D(windowInfo(), new Vector2f());
        indicator = new OffscreenIndicator2D().setMargin(8f);
    }

    private void assertLocated(EDirection direction, int x, int y, float minX, float minY, float maxX, float maxY) {
        assertTrue(indicator.locate(camera, minX, minY, maxX, maxY), "out of the view");
        assertEquals(direction, indicator.direction());
        assertEquals(x, indicator.x(), "x");
        assertEquals(y, indicator.y(), "y");
    }

    private void assertInView(float minX, float minY, float maxX, float maxY) {
        assertFalse(indicator.locate(camera, minX, minY, maxX, maxY), "in the view");
        assertEquals(EDirection.None, indicator.direction());
    }

    @Test
    void aBoxInTheViewOrTouchingItsEdgeIsNotLocated() {
        assertLocated(EDirection.Right, 472, 120, 500, 100, 520, 140);
        assertInView(10, 10, 20, 20);
        assertInView(470, 10, 490, 20);
        assertInView(480, 10, 490, 20);
        assertInView(-10, -10, 0, 0);
    }

    @Test
    void oneSidePassedSlidesAlongItsEdgeAtTheCenterOfTheBox() {
        assertLocated(EDirection.Right, 472, 120, 500, 100, 520, 140);
        assertLocated(EDirection.Left, 8, 40, -50, 30, -10, 50);
        assertLocated(EDirection.Up, 210, 8, 200, -60, 220, -20);
        assertLocated(EDirection.Down, 110, 262, 100, 300, 120, 320);
        // A center beyond the corner stays in the inset view
        assertLocated(EDirection.Right, 472, 8, 500, -20, 520, 10);
    }

    @Test
    void twoSidesPassedAreTheCorner() {
        assertLocated(EDirection.RightUp, 472, 8, 500, -60, 520, -20);
        assertLocated(EDirection.LeftUp, 8, 8, -50, -60, -10, -20);
        assertLocated(EDirection.RightDown, 472, 262, 500, 300, 520, 320);
        assertLocated(EDirection.LeftDown, 8, 262, -50, 300, -10, 320);
    }

    @Test
    void eachSideHasItsMargin() {
        indicator.setMargins(4, 20, 6, 30);
        assertLocated(EDirection.Right, 474, 120, 500, 100, 520, 140);
        assertLocated(EDirection.LeftUp, 4, 20, -50, -60, -10, -20);
        assertLocated(EDirection.Down, 110, 240, 100, 300, 120, 320);

        indicator.setMargin(-5);
        assertLocated(EDirection.RightDown, 480, 270, 500, 300, 520, 320);
    }

    @Test
    void marginsThatLeaveNothingBringThePointToTheMiddle() {
        indicator.setMargin(300);
        assertLocated(EDirection.Right, 240, 135, 500, 100, 520, 140);
    }

    @Test
    void thePointIsRoundedToTheNearestPixel() {
        assertLocated(EDirection.Right, 472, 120, 500, 100.4f, 520, 140.4f);
        assertLocated(EDirection.Right, 472, 121, 500, 100.6f, 520, 140.6f);
    }

    @Test
    void theBoxIsInUnitsOfTheCameraAndTheZoomIsApplied() {
        camera.setPixelsPerUnit(16);
        camera.setZoomReference(EDirection.LeftUp);
        camera.setZoomLevel(2);
        // 15 x 8.4375 units are seen: x = 16 is at 512 pixels
        assertLocated(EDirection.Right, 472, 48, 16, 1, 17, 2);
        assertInView(14, 1, 15, 2);
    }

    @Test
    void aTurnedCameraUsesTheBoxOfTheCornersOnTheScreen() {
        camera.setRotation((float) (Math.PI / 2));
        // A quarter turn: (x, y) of the world is (-y, x) on the screen
        assertLocated(EDirection.Up, 210, 8, -60, -220, -20, -200);
        assertInView(100, -300, 120, -200);
    }

    @Test
    void upIsTheTopOfTheScreenUnderAnInvertedView() throws ReflectiveOperationException {
        camera = new Camera2D(windowInfo(), new Vector2f(), true);
        assertLocated(EDirection.Up, 210, 8, 200, 290, 220, 330);
        assertLocated(EDirection.Down, 210, 262, 200, -60, 220, -20);
    }

    @Test
    void minAndMaxMayBeInAnyOrder() {
        assertLocated(EDirection.Right, 472, 120, 520, 140, 500, 100);
    }

    @Test
    void aBoxThatIsNotFiniteIsNotLocated() {
        assertLocated(EDirection.Right, 472, 120, 500, 100, 520, 140);
        assertInView(Float.NaN, 0, 10, 10);
        assertInView(0, 0, Float.POSITIVE_INFINITY, 10);
        // The point of the previous locate is kept
        assertEquals(472, indicator.x());
        assertEquals(120, indicator.y());
    }

    @Test
    void locateAllocatesNothing() {
        camera.setRotation(0.2f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                indicator.locate(camera, 500 + i % 7, -60 + i % 300, 520 + i % 7, -20 + i % 300);
        }, 1000);
    }
}
