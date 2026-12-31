package io.github.mightycode.mightylib.graphics.game;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowInfoTestAccess;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Where a slice with an offset or a parallax is drawn: a map of 16 pixels per unit in a view of 480 x 270 pixels at 16
// pixels per unit (30 x 16.875 units), the left top corner of the view being the position of the camera
class SlicePlacementTest {
    private static final float EPSILON = 1e-4f;
    private static final float WIDTH = 30, HEIGHT = 16.875f;

    private final SlicePlacement placement = new SlicePlacement();
    private final Vector3f position = new Vector3f();
    private final Vector3f scale = new Vector3f(1, 1, 1);
    private final Vector3f out = new Vector3f();

    private static TileMap map(MapLayer.Attributes attributes) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new TileLayer(new Vector2i(2, 2), attributes)));
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        return map;
    }

    private static TileMap parallax(float factor) {
        return map(new MapLayer.Attributes().parallax(factor, factor));
    }

    private static Camera2D camera(EPixelSnap snap) {
        return camera(snap, WindowInfoTestAccess.create(480, 270));
    }

    private static Camera2D camera(EPixelSnap snap, WindowInfo window) {
        Camera2D camera = new Camera2D(window, new Vector2f());
        camera.setPixelsPerUnit(16);
        camera.setPixelSnap(snap);
        camera.setZoomReference(new Vector2f(0, 0));
        return camera;
    }

    private Vector3f place(TileMap map, Camera2D camera) {
        placement.follow(map);
        return placement.place(map.slices().get(0), camera, position, scale, out);
    }

    private void assertPlaced(float x, float y) {
        assertEquals(x, out.x, EPSILON, "x");
        assertEquals(y, out.y, EPSILON, "y");
    }

    // The place on the screen of the slice placed, in virtual pixels
    private float screenX(Camera2D camera) {
        Matrix4f view = camera.getViewMatrix();
        return (view.m00() * out.x + view.m30()) * camera.getPixelsPerUnit();
    }

    // Shifted by (1 - factor) x (center of the view - origin): 0 fixed on the screen, 1 with the map, 2 twice as fast
    @ParameterizedTest
    @CsvSource({"0, 25, 18.4375", "0.5, 12.5, 9.21875", "1, 0, 0", "2, -25, -18.4375"})
    void theParallaxOfTiled(float factor, float x, float y) {
        Camera2D camera = camera(EPixelSnap.OFF);
        camera.setPos(10, 10);
        place(parallax(factor), camera);
        assertPlaced(x, y);
    }

    @Test
    void theOffsetInPixelsOfTheMapWithItsScale() {
        position.set(3, 4, 5);
        scale.set(2, 4, 1);
        place(map(new MapLayer.Attributes().offset(8, -4)), camera(EPixelSnap.OFF));
        assertPlaced(3 + 1, 4 - 1);
        assertEquals(5, out.z);
    }

    // The origin is a point of the map: the same picture for the same view of a room, wherever the room is
    @Test
    void theOriginFollowsTheMap() {
        TileMap map = parallax(0.5f);
        map.setParallaxOrigin(32, 16);
        Camera2D camera = camera(EPixelSnap.OFF);
        scale.set(2, 2, 1);
        camera.setViewCenter(4, 2);
        place(map, camera);
        assertPlaced(0, 0);

        camera.setViewCenter(6, 2);
        place(map, camera);
        assertPlaced(1, 0);

        position.set(100, 50, 0);
        camera.setViewCenter(106, 52);
        place(map, camera);
        assertPlaced(101, 50);
    }

    @Test
    void theZoomKeepsTheCenterOfTheView() {
        TileMap map = parallax(0.5f);
        Camera2D camera = camera(EPixelSnap.OFF);
        for (float zoom : new float[]{0.5f, 1, 3}) {
            camera.setZoomLevel(zoom);
            camera.setViewCenter(20, 10);
            place(map, camera);
            assertPlaced(10, 5);
        }
    }

    // The view drawn between two ticks, not the position kept
    @Test
    void theDrawnViewOfAnInterpolatedCamera() {
        TileMap map = parallax(0.5f);
        Camera2D camera = camera(EPixelSnap.OFF);
        camera.setViewCenter(20, 10);
        camera.setDrawnViewCenter(24, 12);
        place(map, camera);
        assertPlaced(12, 6);

        camera.clearDrawnPosition();
        place(map, camera);
        assertPlaced(10, 5);
    }

    // Steps under the pixel, a rounded camera: always on the grid of the screen, never back
    @ParameterizedTest
    @ValueSource(floats = {0, 0.1f, 0.5f, 0.75f, 1.5f, 2})
    void onTheGridOfTheScreenAndNeverBack(float factor) {
        TileMap map = parallax(factor);
        map.setParallaxOrigin(5, 0);
        position.set(3.3f, 0, 0);
        for (float zoom : new float[]{1, 2, 3})
            assertNeverBack(map, factor, zoom, 1);
    }

    // The same by window pixels, on a surface 5 times as fine
    @ParameterizedTest
    @ValueSource(floats = {0, 0.1f, 0.5f, 0.75f, 1.5f, 2})
    void onTheGridOfAFinerSurfaceAndNeverBack(float factor) {
        TileMap map = parallax(factor);
        map.setParallaxOrigin(5, 0);
        position.set(3.3f, 0, 0);
        for (float zoom : new float[]{1, 1.5f, 2})
            assertNeverBack(map, factor, zoom, 5);
    }

    private void assertNeverBack(TileMap map, float factor, float zoom, int surfaceScale) {
        // In pixels of the surface
        float stepPixels = factor * 0.0037f * 16 * zoom * surfaceScale;
        Camera2D camera = camera(EPixelSnap.ON, WindowInfoTestAccess.createFine(480, 270, surfaceScale));
        camera.setZoomLevel(zoom);
        float previous = Float.POSITIVE_INFINITY, first = 0;
        for (int step = 0; step < 4000; ++step) {
            float center = 40 + step * 0.0037f;
            if (step % 2 == 0)
                camera.setViewCenter(center, 0);
            else
                camera.setDrawnViewCenter(center, 0);
            place(map, camera);

            float x = screenX(camera) * surfaceScale;
            assertEquals(Math.round(x), x, 5e-3f * surfaceScale, "a whole pixel at the step " + step);
            x = Math.round(x);
            assertTrue(x <= previous, "back from " + previous + " to " + x + " at the step " + step);
            assertTrue(step == 0 || previous - x <= Math.ceil(stepPixels), "a jump from " + previous + " to " + x);
            if (step == 0)
                first = x;
            previous = x;
        }
        assertEquals(stepPixels * 3999, first - previous, 1.01f, "the way made");
    }

    // At the factor 1, exactly where the layers without attributes are, whatever the rounding
    @Test
    void aSliceWithoutParallaxStaysWithTheMap() {
        TileMap map = map(new MapLayer.Attributes().parallax(1, 0.5f));
        position.set(0.31f, 0, 0);
        Camera2D camera = camera(EPixelSnap.ON);
        for (int step = 0; step < 100; ++step) {
            camera.setPos(step * 0.013f, 0);
            assertEquals(0.31f, place(map, camera).x);
        }
    }

    @Test
    void anotherCameraGivesTheOffsetAlone() {
        TileMap map = map(new MapLayer.Attributes().offset(16, 0).parallax(0, 0));
        placement.follow(map);
        placement.place(map.slices().get(0), null, position, scale, out);
        assertPlaced(1, 0);
    }

    // The slices of the previous version are still drawn: the origin of the new one waits for its slices
    @Test
    void aMapNotFollowedKeepsTheOriginItHad() {
        TileMap map = parallax(0.5f);
        Camera2D camera = camera(EPixelSnap.OFF);
        camera.setViewCenter(20, 10);
        place(map, camera);
        map.setParallaxOrigin(160, 0);
        placement.place(map.slices().get(0), camera, position, scale, out);
        assertPlaced(10, 5);
        place(map, camera);
        assertPlaced(5, 5);
    }

    // The place of the slice on the screen, in units: turned around the origin of the world by the camera
    private Vector3f onScreen(TileMap map, Camera2D camera) {
        return camera.getViewMatrix().transformPosition(place(map, camera), new Vector3f());
    }

    // Fixed at 0; at 0.5, half of the way of the world; in place when the origin is at the center of the view
    @ParameterizedTest
    @ValueSource(floats = {0.5f, (float) (Math.PI / 2), -2})
    void theParallaxOfATurnedCamera(float rotation) {
        for (EPixelSnap snap : new EPixelSnap[]{EPixelSnap.OFF, EPixelSnap.ON}) {
            Camera2D camera = camera(snap);
            camera.setZoomLevel(2);
            camera.setRotation(rotation);
            camera.setPos(3, 4);
            Vector3f fixed = onScreen(parallax(0), camera), half = onScreen(parallax(0.5f), camera);
            for (int step = 1; step < 50; ++step) {
                camera.setPos(3 + step * 0.25f, 4 - step * 0.5f);
                Vector3f moved = onScreen(parallax(0), camera);
                assertEquals(fixed.x, moved.x, 1e-3f, snap + ": x at the step " + step);
                assertEquals(fixed.y, moved.y, 1e-3f, snap + ": y at the step " + step);
                moved = onScreen(parallax(0.5f), camera);
                assertEquals(half.x - step * 0.25f, moved.x, 1e-3f, snap + ": half, x at the step " + step);
                assertEquals(half.y + step * 0.5f, moved.y, 1e-3f, snap + ": half, y at the step " + step);
            }

            camera.setPos(-camera.getViewWidth() / 2, -camera.getViewHeight() / 2);
            place(parallax(0.5f), camera);
            assertEquals(0, out.x, 0.05f, snap + ": the origin at the center");
            assertEquals(0, out.y, 0.05f, snap + ": the origin at the center");
        }
    }

    // A view of an odd height: the fixed layer falls on a half pixel of the screen, always rounded to the same side
    @Test
    void aFixedLayerOnAHalfPixelDoesNotMove() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new TileLayer(new Vector2i(2, 2),
                new MapLayer.Attributes().parallax(0, 0))));
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 24).build());
        map.setParallaxOrigin(0, 40);
        Camera2D camera = new Camera2D(WindowInfoTestAccess.create(400, 225), new Vector2f());
        camera.setPixelsPerUnit(24);
        camera.setPixelSnap(EPixelSnap.ON);
        for (int step = 0; step < 5000; ++step) {
            camera.setPos(0, step * 0.0137f);
            place(map, camera);
            float y = (camera.getViewMatrix().m11() * out.y + camera.getViewMatrix().m31()) * 24;
            assertEquals(73, y, 0.02f, "at the step " + step);
        }
    }

    @Test
    void placingAllocatesNothing() {
        TileMap map = parallax(0.5f);
        Camera2D camera = camera(EPixelSnap.ON);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                camera.setPos(i * 0.01f, 0);
                place(map, camera);
            }
        }, 5000);
    }

    @Test
    void theViewOfTheTests() {
        Camera2D camera = camera(EPixelSnap.OFF);
        assertEquals(WIDTH, camera.getViewWidth(), EPSILON);
        assertEquals(HEIGHT, camera.getViewHeight(), EPSILON);
    }
}
