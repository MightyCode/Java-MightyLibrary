package io.github.mightycode.mightylib.scenes.camera.internal;

import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;

import static org.junit.jupiter.api.Assertions.*;

// The box of the world a camera shows, read from its matrices: 480 x 270 virtual pixels at 16 pixels per unit, a view
// of 30 x 16.875 units, of a window never created
class ViewBoxTest {
    private static final float EPSILON = 1e-3f;

    private WindowInfo info;
    private final ViewBox box = new ViewBox();

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        info = constructor.newInstance();
        info.getVirtualSizeRef().set(480, 270);
    }

    private static <T extends Camera2D> T prepared(T camera) {
        camera.setPixelSnap(EPixelSnap.OFF);
        camera.setPixelsPerUnit(16);
        return camera;
    }

    private void assertBox(float minX, float minY, float maxX, float maxY) {
        assertEquals(minX, box.minX(), EPSILON, "min x");
        assertEquals(minY, box.minY(), EPSILON, "min y");
        assertEquals(maxX, box.maxX(), EPSILON, "max x");
        assertEquals(maxY, box.maxY(), EPSILON, "max y");
    }

    @Test
    void theViewMovedAndZoomed() {
        Camera2D camera = prepared(new Camera2D(info, new Vector2f()));
        box.viewOf(camera);
        assertBox(0f, 0f, 30f, 16.875f);

        camera.setPos(new Vector2f(10f, -5f));
        box.viewOf(camera);
        assertBox(10f, -5f, 40f, 11.875f);
        assertTrue(box.touches(8f, 0f, 9.5f, 1f, 1f), "within the margin");
        assertFalse(box.touches(8f, 0f, 9.5f, 1f, 0f), "left of the view");

        // Drawn between two ticks: the view drawn, not the position kept
        camera.setDrawnViewCenter(100f, 50f);
        box.viewOf(camera);
        assertBox(85f, 41.5625f, 115f, 58.4375f);

        camera.setZoomLevel(new Vector2f(2f, 2f));
        camera.setViewCenter(0f, 0f);
        box.viewOf(camera);
        assertBox(-7.5f, -4.21875f, 7.5f, 4.21875f);
    }

    @Test
    void theViewTurnedBackAroundTheOriginOfTheWorld() {
        Camera2D camera = prepared(new Camera2D(info, new Vector2f()));
        camera.setRotation((float) (Math.PI / 2));
        camera.setViewCenter(115f, 58f);
        box.viewOf(camera);
        assertBox(58f - 8.4375f, -115f - 15f, 58f + 8.4375f, -115f + 15f);
    }

    // A camera of a game that turns around the middle of its view: the hook writeView redefined
    private static final class CenteredTurn extends Camera2D {
        private float turn;

        CenteredTurn(WindowInfo info) {
            super(info, new Vector2f());
        }

        @Override
        protected void writeView() {
            super.writeView();
            float halfWidth = getViewWidth() * 0.5f;
            float halfHeight = getViewHeight() * 0.5f;
            view.identity().translate(halfWidth, halfHeight, 0f).rotateZ(turn)
                    .translate(-getCamPosRef().x - halfWidth, -getCamPosRef().y - halfHeight, 0f);
        }
    }

    @Test
    void theViewWrittenByACameraOfAGame() {
        CenteredTurn camera = prepared(new CenteredTurn(info));
        camera.turn = (float) (Math.PI / 2);
        camera.setPos(new Vector2f(1000f, 600f));
        box.viewOf(camera);
        // Around the middle of its view, its sides exchanged
        float centerX = 1015f;
        float centerY = 608.4375f;
        assertBox(centerX - 8.4375f, centerY - 15f, centerX + 8.4375f, centerY + 15f);
    }

    // A camera of a game whose projection is no flat one: no box can be read from it
    private static final class PerspectiveCamera extends Camera2D {
        PerspectiveCamera(WindowInfo info) {
            super(info, new Vector2f());
        }

        @Override
        protected void writeProjection() {
            projection.setPerspective(1f, 1.5f, 0.1f, 100f);
        }
    }

    @Test
    void theSizeOfTheViewWhenItsMatricesAreNotFlat() {
        Camera2D camera = prepared(new PerspectiveCamera(info));
        camera.setPos(new Vector2f(10f, 20f));
        box.viewOf(camera);
        assertBox(10f, 20f, 40f, 36.875f);
    }
}
