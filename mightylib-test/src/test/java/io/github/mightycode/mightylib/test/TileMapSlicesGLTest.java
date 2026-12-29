package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A map of Tiled of 3 x 2 tiles of one texel, drawn x16 from (16, 16), in two slices: Back (5 red tiles, the bottom
 * right one empty), an object layer, then Front (a blue tile at (1, 0)) and Hidden (green everywhere, invisible).
 * A green rectangle drawn between the two slices covers the tiles (1, 0) and (2, 0): Front over it, it over Back.
 */
@MightySceneTest(config = TileMapSlicesGLTest.Config.class, sources = "src/test/resources/tile-maps")
class TileMapSlicesGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new IPlugin() {
                @Override
                public String namespace() {
                    return "tileslices";
                }

                @Override
                public void register(EngineRegistry registry) {
                    registry.resources().add(new TileSetLoader()).add(new TileMapLoader());
                    Tiled.register(registry);
                }
            });
        }
    }

    private static final int SCALE = 16, LEFT = 16, TOP = 16;
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, WHITE = 0xFFFFFF, CLEAR = 0x334D66;
    private static final int TILE_INDICES = 6;

    private interface Test3 {
        void run(TileMapInstance map, SlicedTileMapRenderer slices, Capture capture);
    }

    // The map loaded, its slices placed, its atlas texture sent by a few frames, then the test; unloaded after it
    private static void withSlices(SceneRunner runner, String mapName, Test3 test) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            SlicedTileMapRenderer slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, true);
            TileMapInstance map;
            try (Views.Scope ignored = Views.enter(scene)) {
                map = new TileMapInstance(Views.engine().resources().getResource(TileMap.class, mapName));
                slices.setTileMap(map);
                slices.setScale(new Vector3f(SCALE, SCALE, 1));
                slices.setPosition(new Vector3f(LEFT, TOP, 0));
            }
            try {
                runner.frames(5);
                try (Views.Scope ignored = Views.enter(scene)) {
                    test.run(map, slices, new Capture(runner));
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    slices.unload();
                }
            }
        });
    }

    // The color at the center of the tile (x, y), 0xRRGGBB
    private static int tile(CapturedDrawing picture, int x, int y) {
        return picture.image().rgb(LEFT + x * SCALE + SCALE / 2, TOP + y * SCALE + SCALE / 2);
    }

    private static void assertColor(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int difference = Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF));
            if (difference > 2)
                assertEquals(String.format("%06X", expected), String.format("%06X", actual), what);
        }
    }

    @Test
    void slicesCutByTheObjectLayers(SceneRunner runner) {
        withSlices(runner, "slices", (map, slices, capture) -> {
            List<TileMapSlice> cut = map.map().slices();
            assertEquals(2, cut.size());
            assertEquals(0, cut.get(0).firstTileLayer());
            assertEquals(0, cut.get(0).lastLayerIndex());
            assertEquals(1, cut.get(1).firstTileLayer());
            assertEquals(2, cut.get(1).lastTileLayer());
            assertEquals(2, cut.get(1).firstLayerIndex(), "after the object layer");
            assertEquals(2, slices.sliceCount());
            assertEquals(5 * TILE_INDICES, slices.getTileMapRenderer(0).getMesh().getIndexCount());
            assertEquals(TILE_INDICES, slices.getTileMapRenderer(1).getMesh().getIndexCount(),
                    "the invisible layer not drawn");
        });
    }

    @Test
    void anObjectDrawnBetweenTwoSlices(SceneRunner runner) {
        withSlices(runner, "slices", (map, slices, capture) -> {
            RectangleRenderer actor = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            try {
                actor.setReferenceDirection(EDirection.LeftUp);
                actor.setColorMode(new Color4f(0, 1, 0, 1));
                actor.setSizePix(2 * SCALE, SCALE);
                actor.setPosition(new Vector2f(LEFT + SCALE, TOP));
                for (EBatch2DMode mode : EBatch2DMode.values()) {
                    Views.engine().setBatch2DMode(mode);
                    CapturedDrawing picture = capture.draw(() -> {
                        slices.display(map.map().slices().get(0));
                        actor.display();
                        slices.display(1);
                    });
                    assertColor(RED, tile(picture, 0, 0), mode + ": Back");
                    assertColor(BLUE, tile(picture, 1, 0), mode + ": Front over the object");
                    assertColor(GREEN, tile(picture, 2, 0), mode + ": the object over Back");
                    assertColor(RED, tile(picture, 1, 1), mode + ": Hidden not drawn");
                    assertColor(CLEAR, tile(picture, 2, 1), mode + ": empty tile");
                }
            } finally {
                actor.unload();
            }
        });
    }

    /*
     * Tiles of 2 x 1 texels: the first tile of an animated tile set (red green, then blue white after half a second),
     * the same flipped, and the first tile of a second tile set without animation (red green). The flipped one follows
     * the animation, flipped; the one of the other tile set, of the same id in it, stays.
     */
    @Test
    void anAnimationIsShownByTheTilesOfItsTileSetWithTheirOrientation(SceneRunner runner) {
        withSlices(runner, "animatedTwoSets", (map, slices, capture) -> {
            assertTexels("first frame", capture.draw(slices::display), RED, GREEN, GREEN, RED, RED, GREEN);

            // Past the first frame, by ticks (a single long one moves the game by 4 ticks at most)
            double end = runner.engine().time() + 0.6;
            while (runner.engine().time() < end) {
                runner.engine().step();
                slices.update();
            }
            assertTexels("second frame", capture.draw(slices::display), BLUE, WHITE, WHITE, BLUE, RED, GREEN);

            // Built again during the second frame
            map.setTileType(0, 0, 0, -1);
            try {
                slices.update();
                assertTexels("built again", capture.draw(slices::display), CLEAR, CLEAR, WHITE, BLUE, RED, GREEN);
            } finally {
                map.setTileType(0, 0, 0, 0);
            }
        });
    }

    // A tile set reloaded has other animations while the map, not read again, keeps its tiles: they go on
    @Test
    void theAnimatedTilesBuiltAgainWithATileSetReloadedStayAnimated(SceneRunner runner) {
        withSlices(runner, "animatedTwoSets", (map, slices, capture) -> {
            TileSet tileSet = map.map().tileSetAtlas().getTileSet(0);
            TileSet.TileAnimation first = tileSet.getAnimation(0);
            TileSet.TileAnimation reloaded = new TileSet.TileAnimation(0, 2);
            for (int frame = 0; frame < 2; ++frame)
                reloaded.setFrame(frame, first.getTileId(frame), first.getTime(frame));
            tileSet.addAnimation(0, reloaded);
            map.setTileType(0, 0, 0, -1);
            try {
                double end = runner.engine().time() + 0.6;
                while (runner.engine().time() < end) {
                    runner.engine().step();
                    slices.update();
                }
                assertTexels("second frame", capture.draw(slices::display), CLEAR, CLEAR, WHITE, BLUE, RED, GREEN);
            } finally {
                map.setTileType(0, 0, 0, 0);
                tileSet.addAnimation(0, first);
            }
        });
    }

    // The colors of the first row of texels of the map
    private static void assertTexels(String what, CapturedDrawing picture, int... expected) {
        for (int x = 0; x < expected.length; ++x)
            assertColor(expected[x], tile(picture, x, 0), what + ", texel " + x);
    }

    // A map of the engine's format: one slice, drawn like its categories
    @Test
    void oneSliceDrawnLikeTheCategories(SceneRunner runner) {
        withSlices(runner, "layers", (map, slices, capture) -> {
            assertEquals(1, slices.sliceCount());
            LayersTileMapRenderer layers = new LayersTileMapRenderer(EngineResources.TEXTURE_2D, true);
            try {
                layers.setTileMap(map);
                for (String category : layers.getCategories()) {
                    layers.getTileMapRenderer(category).setScale(new Vector3f(SCALE, SCALE, 1));
                    layers.getTileMapRenderer(category).setPosition(new Vector3f(LEFT, TOP, 0));
                }
                CapturedImage bySlices = capture.draw(slices::display).image();
                CapturedImage byCategories = capture.draw(layers::display).image();
                for (int y = 0; y < bySlices.height(); ++y)
                    for (int x = 0; x < bySlices.width(); ++x)
                        assertEquals(byCategories.rgb(x, y), bySlices.rgb(x, y), "pixel " + x + ", " + y);
            } finally {
                layers.unload();
            }
        });
    }
}
