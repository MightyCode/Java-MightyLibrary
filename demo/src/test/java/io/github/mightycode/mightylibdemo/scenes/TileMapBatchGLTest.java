package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.game.TileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.CapturedDrawing;
import io.github.mightycode.mightylib.test.ImageComparison;
import io.github.mightycode.mightylib.test.ImageTolerance;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tile map of Scene2D in the 2D batch (only its visible tiles written): the same picture as drawn alone, whatever
 * the place, zoom and rotation of the camera.
 */
@MightySceneTest(config = DemoTestConfig.class)
class TileMapBatchGLTest {
    // The same picture drawn two ways: no channel differs by more than 1 (the rounding of the vertices may differ)
    static final ImageTolerance SAME_PICTURE = ImageTolerance.STRICT.withChannelDifference(1);
    // A batched draw against the same draw alone: a few pixels of the edges may differ (also BatchStress2DGLTest)
    static final ImageTolerance BATCHED_PICTURE = SAME_PICTURE.withDifferentFraction(1 / 2000.0)
            .withReason("the vertices of a batched draw may be rounded otherwise than alone, at the edges");

    // Two drawings within the tolerance, their colors and their alpha; the comparison of the colors (also
    // BatchStress2DGLTest)
    static ImageComparison assertSamePicture(CapturedDrawing expected, CapturedDrawing actual, ImageTolerance tolerance,
                                             String what) {
        return actual.assertMatches(expected, tolerance, what);
    }

    // Puts the point of the map (in parts of its size) at the center of the screen, with this zoom and rotation
    private static void look(Camera2D camera, Vector2i screen, Vector2f mapSize, float[] view) {
        // screen = zoom * (rotation * world - position): the point at the center of the screen
        camera.setRotation(view[3]);
        camera.setZoomLevel(view[2]);
        float x = view[0] * mapSize.x, y = view[1] * mapSize.y;
        float cos = (float) Math.cos(view[3]), sin = (float) Math.sin(view[3]);
        camera.setPos(new Vector2f(cos * x - sin * y - screen.x * 0.5f / view[2],
                sin * x + cos * y - screen.y * 0.5f / view[2]));
    }

    private static void place(LayersTileMapRenderer map, EDirection reference, Vector2f position) {
        for (String category : map.getCategories()) {
            TileMapRenderer renderer = map.getTileMapRenderer(category);
            renderer.setReference(reference);
            renderer.setPosition(new Vector3f(position, 0));
        }
    }

    /*
     * A map of reference None at the center of the map of reference LeftUp: the same picture, alone and batched, and
     * the same tiles written (the culling follows the offset), seen whole or in part.
     */
    @Test
    void aMapOfReferenceNoneIsTheMapMovedByHalfItsSize(SceneRunner runner) {
        runner.start("Scene2D").untilLoaded();
        runner.frames(5);
        Scene scene = runner.scene();

        try (Views.Scope ignored = Views.enter(scene)) {
            TileMap tileMap = Views.engine().resources().getResource(TileMap.class, "map");
            LayersTileMapRenderer leftUp = new LayersTileMapRenderer("texture2D", false);
            LayersTileMapRenderer centered = new LayersTileMapRenderer("texture2D", false);
            leftUp.setTileMap(tileMap);
            centered.setTileMap(tileMap);
            Vector2i tile = tileMap.tileSetAtlas().getTileSize();
            Vector2f mapSize = new Vector2f(tileMap.mapWidth() * tile.x, tileMap.mapHeight() * tile.y);
            // The offset of a reference is in whole pixels
            place(centered, EDirection.None, new Vector2f((int) (mapSize.x / 2), (int) (mapSize.y / 2)));
            Vector2i screen = scene.context().getWindow().getInfo().getVirtualSizeCopy();
            Camera2D camera = scene.camera2D();
            Vector2f position = camera.getCamPosCopy();
            Vector2f zoom = camera.getZoomLevel();
            float rotation = camera.getRotation();
            try {
                // The whole map, a part zoomed in, a turned corner
                float[][] views = {{0.5f, 0.5f, 0.5f, 0}, {0.3f, 0.6f, 10f, 0}, {0f, 1f, 8f, -0.3f}};
                for (float[] view : views) {
                    look(camera, screen, mapSize, view);
                    String at = "at " + view[0] + ", " + view[1] + " zoom " + view[2];

                    Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                    CapturedDrawing expected = runner.captureDrawing(leftUp::display);
                    assertTrue(expected.drawnPixels() > 1000, at);
                    assertSamePicture(expected, runner.captureDrawing(centered::display), SAME_PICTURE, at + " alone");

                    Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                    EngineStats.endSecond(1, 1, 0, 0);
                    runner.captureDrawing(leftUp::display);
                    EngineStats.endSecond(1, 1, 0, 0);
                    double leftUpDrawn = EngineStats.toJson().getDouble("tilesDrawnPerFrame");
                    CapturedDrawing batched = runner.captureDrawing(centered::display);
                    EngineStats.endSecond(1, 1, 0, 0);
                    JSONObject stats = EngineStats.toJson();
                    assertEquals(leftUpDrawn, stats.getDouble("tilesDrawnPerFrame"), 0.0, at + ": tiles written");
                    assertSamePicture(expected, batched, BATCHED_PICTURE, at + " batched");
                }
                // Zoomed in: tiles left out, others written
                look(camera, screen, mapSize, views[1]);
                EngineStats.endSecond(1, 1, 0, 0);
                runner.captureDrawing(centered::display);
                EngineStats.endSecond(1, 1, 0, 0);
                JSONObject stats = EngineStats.toJson();
                assertTrue(stats.getDouble("tilesCulledPerFrame") > 0, stats.toString());
                assertTrue(stats.getDouble("tilesDrawnPerFrame") > 0, stats.toString());
            } finally {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                camera.setPos(position);
                camera.setZoomLevel(zoom);
                camera.setRotation(rotation);
                leftUp.unload();
                centered.unload();
            }
        }
    }

    @Test
    void theVisibleTilesAreTheMapDrawnAlone(SceneRunner runner) {
        runner.start("Scene2D").untilLoaded();
        runner.frames(5);
        Scene scene = runner.scene();

        try (Views.Scope ignored = Views.enter(scene)) {
            TileMap tileMap = Views.engine().resources().getResource(TileMap.class, "map");
            LayersTileMapRenderer map = new LayersTileMapRenderer("texture2D", false);
            map.setTileMap(tileMap);
            Vector2i tile = tileMap.tileSetAtlas().getTileSize();
            Vector2f mapSize = new Vector2f(tileMap.mapWidth() * tile.x, tileMap.mapHeight() * tile.y);
            // Tiles of the map drawn or left out: the same in every view and mode (set by the first sample)
            double[] tileCount = {-1};
            Vector2i screen = scene.context().getWindow().getInfo().getVirtualSizeCopy();
            Camera2D camera = scene.camera2D();
            Vector2f position = camera.getCamPosCopy();
            Vector2f zoom = camera.getZoomLevel();
            float rotation = camera.getRotation();
            try {
                // The point of the map (in parts of its size) at the center of the screen, zoom, rotation: the whole
                // map, a part of it zoomed in (most of its tiles out of the view), turned, its corner, then out of it
                float[][] views = {{0.5f, 0.5f, 0.5f, 0}, {0.5f, 0.5f, 16f, 0}, {0.3f, 0.6f, 10f, 0.6f},
                        {0f, 1f, 8f, -0.3f}, {-30f, -30f, 1, 0}};
                for (float[] view : views) {
                    look(camera, screen, mapSize, view);

                    Views.engine().setBatch2DMode(EBatch2DMode.OFF);
                    CapturedDrawing alone = runner.captureDrawing(map::display);
                    // Tiles on the screen, none out of the map
                    int drawn = alone.drawnPixels();
                    System.out.println("--Tile map at " + view[0] + ", " + view[1] + " zoom " + camera.getZoomLevel().x + ": "
                            + drawn + " pixels drawn");
                    if (view[0] < -1)
                        assertEquals(0, drawn);
                    else
                        assertTrue(drawn > 1000, drawn + " pixels drawn");

                    for (EBatch2DMode mode : new EBatch2DMode[]{EBatch2DMode.ORPHAN, EBatch2DMode.RING,
                            EBatch2DMode.INSTANCED}) {
                        Views.engine().setBatch2DMode(mode);
                        EngineStats.endSecond(1, 1, 0, 0);
                        CapturedDrawing batched = runner.captureDrawing(map::display);
                        // The tiles written and those left out are the tiles of the map
                        EngineStats.endSecond(1, 1, 0, 0);
                        JSONObject stats = EngineStats.toJson();
                        double total = stats.getDouble("tilesCulledPerFrame") + stats.getDouble("tilesDrawnPerFrame");
                        if (tileCount[0] < 0)
                            tileCount[0] = total;
                        assertTrue(total > 0, mode + ": " + total + " tiles");
                        assertEquals(tileCount[0], total, 1.0, mode.toString());
                        // Out of the map: every tile left out; in view: some written
                        if (view[0] < -1)
                            assertEquals(0, stats.getDouble("tilesDrawnPerFrame"), mode.toString());
                        else
                            assertTrue(stats.getDouble("tilesDrawnPerFrame") > 0, mode.toString());
                        assertSamePicture(alone, batched, BATCHED_PICTURE,
                                mode + " at " + view[0] + ", " + view[1] + " zoom " + view[2] + " rotation " + view[3]);
                    }
                }
            } finally {
                Views.engine().setBatch2DMode(EBatch2DMode.ORPHAN);
                camera.setPos(position);
                camera.setZoomLevel(zoom);
                camera.setRotation(rotation);
                map.unload();
            }
        }
    }
}
