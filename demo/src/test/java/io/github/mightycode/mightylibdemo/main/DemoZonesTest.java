package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.TestCameras;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import io.github.mightycode.mightylibdemo.scenes.Materials2D;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The zones of a scene of the demo, without GL: order, next and previous, names refused, camera framed on a zone,
// frame around a zone on the screen and zones that leave the window refused, points of view of a 3D world, data of a
// zone in the command.
// The zones are those Materials2D declares in DemoScenes, the first scene made of zones.
class DemoZonesTest {
    private static final float EPSILON = 1e-3f;

    private static DemoZoneList declared() {
        return new DemoZoneList(DemoScenes.ZonesOf(Materials2D.class));
    }

    private static Camera2D camera() {
        return TestCameras.camera2D(1280, 720, EScaleMode.FIT);
    }

    @Test
    void zonesKeepTheOrderAndTheLinesOfDemoScenes() {
        DemoZoneList zones = declared();
        List<DemoScenes.Zone> source = DemoScenes.ZonesOf(Materials2D.class);

        assertEquals(List.of("grid", "colors", "mesh", "blend", "custom", "defines"), zones.names());
        assertEquals(source.size(), zones.count());
        for (int i = 0; i < source.size(); ++i) {
            assertEquals(source.get(i).name(), zones.get(i).name());
            assertEquals(source.get(i).line(), zones.get(i).line());
            assertEquals(i, zones.indexOf(source.get(i).name()));
        }
        assertEquals(-1, zones.indexOf("unknown"));
    }

    // "Blend modes: the five modes over the same background": zones side by side have room for "Blend modes" only
    @Test
    void theTitleOfAZoneIsItsLineUpToTheColon() {
        assertEquals("Blend modes", DemoZoneList.TitleOf("Blend modes: the five modes: all of them"));
        assertEquals("A line without colon", DemoZoneList.TitleOf("A line without colon"));
        assertEquals("Blend modes", declared().get(3).title());
    }

    @Test
    void nextAndPreviousLoop() {
        DemoZoneList zones = declared();
        int last = zones.count() - 1;

        // From no zone: the first one, or the last one
        assertEquals(0, zones.next(-1));
        assertEquals(last, zones.previous(-1));
        assertEquals(1, zones.next(0));
        assertEquals(0, zones.next(last));
        assertEquals(last, zones.previous(0));
        assertEquals(last - 1, zones.previous(last));
    }

    @Test
    void aSceneWithoutZonesHasNoNextOne() {
        DemoZoneList none = new DemoZoneList(List.of());

        assertEquals(0, none.count());
        assertEquals(-1, none.next(-1));
        assertEquals(-1, none.previous(-1));
        assertTrue(none.missing().isEmpty());
    }

    @Test
    void aNameNotDeclaredIsRefused() {
        DemoZoneList zones = declared();

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> zones.place("unknown", 0, 0, 10, 10));
        assertTrue(error.getMessage().contains("unknown"), error.getMessage());
        assertTrue(error.getMessage().contains("grid"), error.getMessage());
    }

    @Test
    void aZonePlacedTwiceOrWithoutSizeIsRefused() {
        DemoZoneList zones = declared();
        zones.place("grid", 0, 0, 10, 10);

        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", 0, 0, 10, 10));
        assertThrows(IllegalArgumentException.class, () -> zones.place("colors", 0, 0, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> zones.place("colors", 0, 0, 10, -1));
        assertThrows(IllegalArgumentException.class, () -> zones.place("colors", 0, 0, Float.NaN, 10));
    }

    @Test
    void theZonesNeverPlacedAreMissing() {
        DemoZoneList zones = declared();
        assertEquals(zones.names(), zones.missing());

        zones.place("grid", 0, 0, 10, 10);
        zones.place("blend", 0, 0, 10, 10);
        assertEquals(List.of("colors", "mesh", "custom", "defines"), zones.missing());

        zones.place("colors", 0, 0, 10, 10);
        zones.place("mesh", 0, 0, 10, 10);
        zones.place("custom", 0, 0, 10, 10);
        zones.place("defines", 0, 0, 10, 10);
        assertTrue(zones.missing().isEmpty());
    }

    @Test
    void theCameraIsFramedOnAWideZone() {
        DemoZoneList zones = declared();
        DemoZoneList.Zone zone = zones.place("grid", 100, 200, 640, 90);
        Camera2D camera = camera();
        camera.setPos(-3000, 5000);
        camera.setZoomLevel(0.3f);
        camera.setRotation(1.2f);

        DemoZoneList.Frame(camera, zone);

        // Straight, the zone in the middle
        assertEquals(0f, camera.getRotation(), EPSILON);
        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(100 + 320, center.x, EPSILON);
        assertEquals(200 + 45, center.y, EPSILON);
        // The same zoom on both axes; the width is the tight side: the zone and a margin on each side
        assertEquals(camera.getZoomLevelX(), camera.getZoomLevelY(), EPSILON);
        assertEquals(640 / (1f - 2f * DemoZoneList.MARGIN), camera.getViewWidth(), 0.01f);
        assertTrue(camera.getViewHeight() > 90, "view height " + camera.getViewHeight());
    }

    @Test
    void theCameraIsFramedOnATallZone() {
        DemoZoneList zones = declared();
        DemoZoneList.Zone zone = zones.place("mesh", -50, -400, 60, 300);
        Camera2D camera = camera();

        DemoZoneList.Frame(camera, zone);

        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(-20, center.x, EPSILON);
        assertEquals(-250, center.y, EPSILON);
        assertEquals(300 / (1f - 2f * DemoZoneList.MARGIN), camera.getViewHeight(), 0.01f);
        assertTrue(camera.getViewWidth() > 60, "view width " + camera.getViewWidth());
    }

    @Test
    void theRoomOfTheTitleIsFramedWithTheZone() {
        DemoZoneList zones = declared();
        DemoZoneList.Zone zone = zones.place("mesh", 0, 100, 10, 80);
        Camera2D camera = camera();

        DemoZoneList.Frame(camera, zone, 20);

        // 20 units above the zone: the view is centered on the zone and that room together
        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(5, center.x, EPSILON);
        assertEquals(80 + 50, center.y, EPSILON);
        assertEquals(100 / (1f - 2f * DemoZoneList.MARGIN), camera.getViewHeight(), 0.01f);
        // The top of that room is in the view
        assertTrue(center.y - camera.getViewHeight() * 0.5f < 80);
    }

    @Test
    void theZoomStaysWithinTheLevelsOfTheCamera() {
        DemoZoneList zones = declared();
        // So small that the zoom asked is over the highest level of the camera
        DemoZoneList.Zone zone = zones.place("mesh", 10, 10, 0.001f, 0.001f);
        Camera2D camera = camera();

        DemoZoneList.Frame(camera, zone);

        assertFalse(Float.isInfinite(camera.getZoomLevelX()));
        assertTrue(camera.getZoomLevelX() <= 1000f, "zoom " + camera.getZoomLevelX());
        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(10, center.x, 0.01f);
        assertEquals(10, center.y, 0.01f);
    }

    // The frame of a zone on the screen goes around the zone and the room of its title, outside both
    @Test
    void theFrameGoesAroundTheZoneAndItsTitle() {
        DemoZoneList.Zone zone = declared().place("grid", 100, 200, 300, 150);

        assertArrayEquals(new float[] {98, 162, 304, 190}, DemoZoneList.BoundsOf(zone, 36, 2), EPSILON);
        float[][] sides = DemoZoneList.OutlineOf(zone, 36, 2);
        assertEquals(4, sides.length);
        // Top and bottom over the whole width, corners included; left and right between them
        assertArrayEquals(new float[] {98, 162, 304, 2}, sides[0], EPSILON);
        assertArrayEquals(new float[] {98, 350, 304, 2}, sides[1], EPSILON);
        assertArrayEquals(new float[] {98, 164, 2, 186}, sides[2], EPSILON);
        assertArrayEquals(new float[] {400, 164, 2, 186}, sides[3], EPSILON);
    }

    @Test
    void aZoneThatLeavesTheWindowIsRefused() {
        // 1280 x 720, 36 pixels of title above each zone, a frame of 2
        DemoZoneList zones = declared().limitTo(1280, 720, 36, 2);

        // The zone fits, its title above the top of the window: refused
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> zones.place("grid", 10, 20, 100, 100));
        assertTrue(error.getMessage().contains("grid"), error.getMessage());
        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", 1, 50, 100, 100));
        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", 1200, 50, 100, 100));
        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", 10, 650, 100, 100));
        assertEquals(zones.names(), zones.missing());

        // Exactly the window, the title and the frame included
        zones.place("grid", 2, 38, 1276, 680);
        assertEquals(List.of("colors", "mesh", "blend", "custom", "defines"), zones.missing());
    }

    @Test
    void theZonesOfAWorldHaveNoLimit() {
        DemoZoneList zones = declared();

        zones.place("grid", -5000, -5000, 100000, 100000);
        assertEquals(-5000, zones.get(0).x(), EPSILON);
    }

    // A zone of a 3D world: the eye of the camera and the point it looks at, copied
    @Test
    void aZoneOfA3DWorldIsAPointOfView() {
        DemoZoneList zones = declared();
        assertFalse(zones.pointsOfView());
        Vector3f eye = new Vector3f(1, 2, 3);
        Vector3f target = new Vector3f(4, 0, -6);

        DemoZoneList.Zone zone = zones.place("blend", eye, target);
        eye.set(0);
        target.set(0);

        assertTrue(zones.pointsOfView());
        assertEquals(new Vector3f(1, 2, 3), new Vector3f(zone.eye()));
        assertEquals(new Vector3f(4, 0, -6), new Vector3f(zone.target()));
        assertEquals("Blend modes", zone.title());
        assertEquals(List.of("grid", "colors", "mesh", "custom", "defines"), zones.missing());
    }

    @Test
    void aPointOfViewNotDeclaredPlacedTwiceOrWithoutDirectionIsRefused() {
        DemoZoneList zones = declared();
        Vector3f origin = new Vector3f();
        Vector3f ahead = new Vector3f(0, 0, -1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> zones.place("unknown", origin, ahead));
        assertTrue(error.getMessage().contains("grid"), error.getMessage());
        // The eye on the target: no direction to look at
        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", ahead, new Vector3f(ahead)));
        assertThrows(IllegalArgumentException.class,
                () -> zones.place("grid", new Vector3f(Float.NaN, 0, 0), ahead));
        assertThrows(IllegalArgumentException.class,
                () -> zones.place("grid", origin, new Vector3f(0, Float.POSITIVE_INFINITY, 0)));
        assertEquals(zones.names(), zones.missing());

        zones.place("grid", origin, ahead);
        assertThrows(IllegalArgumentException.class, () -> zones.place("grid", origin, ahead));
    }

    // The zones of a list are all rectangles or all points of view
    @Test
    void rectanglesAndPointsOfViewDoNotMix() {
        DemoZoneList points = declared();
        points.place("grid", new Vector3f(), new Vector3f(1, 0, 0));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> points.place("colors", 0, 0, 10, 10));
        assertTrue(error.getMessage().contains("colors"), error.getMessage());

        DemoZoneList rectangles = declared();
        rectangles.place("grid", 0, 0, 10, 10);
        assertThrows(IllegalArgumentException.class,
                () -> rectangles.place("colors", new Vector3f(), new Vector3f(1, 0, 0)));
        assertFalse(rectangles.pointsOfView());
        assertEquals(List.of("colors", "mesh", "blend", "custom", "defines"), rectangles.missing());
    }

    @Test
    void nextAndPreviousLoopOverPointsOfView() {
        DemoZoneList zones = declared();
        for (int i = 0; i < zones.count(); ++i)
            zones.place(zones.get(i).name(), new Vector3f(i, 0, 0), new Vector3f(i, 0, -1));

        assertTrue(zones.missing().isEmpty());
        int last = zones.count() - 1;
        assertEquals(0, zones.next(-1));
        assertEquals(0, zones.next(last));
        assertEquals(last, zones.previous(0));
        assertEquals(new Vector3f(2, 0, 0), new Vector3f(zones.get(zones.next(1)).eye()));
    }

    @Test
    void theDataOfAZoneInTheCommandIsItsPointOfViewOrItsRectangle() {
        DemoZoneList.Zone view = declared().place("grid", new Vector3f(1, 2, 3), new Vector3f(4, 5, 6));
        JSONObject data = DemoZoneList.Describe(view, true, "world3d");
        assertEquals("grid", data.getString("name"));
        assertEquals(view.title(), data.getString("title"));
        assertEquals(view.line(), data.getString("line"));
        assertEquals("world3d", data.getString("mode"));
        assertEquals("[1,2,3]", data.getJSONArray("eye").toString());
        assertEquals("[4,5,6]", data.getJSONArray("target").toString());
        assertFalse(data.has("x"));

        DemoZoneList.Zone rectangle = declared().place("grid", 10, 20, 30, 40);
        JSONObject world = DemoZoneList.Describe(rectangle, false, "world");
        assertEquals("world", world.getString("mode"));
        assertEquals(10, world.getFloat("x"), EPSILON);
        assertEquals(20, world.getFloat("y"), EPSILON);
        assertEquals(30, world.getFloat("width"), EPSILON);
        assertEquals(40, world.getFloat("height"), EPSILON);
        assertFalse(world.has("eye"));
    }
}
