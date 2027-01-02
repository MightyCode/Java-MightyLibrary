package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.game.TileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderCell;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.TileMapOccluderGrid;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A map of 3 x 2 tiles of one texel (red, green, blue tiles), drawn x16 from (16, 16), in two categories of layers:
 * Back (5 red tiles, the bottom right one empty) then Front (a blue tile at (1, 0)). The names are those a hash map
 * orders the other way: the categories are built and drawn in the order of the map (a HashMap drew Back over Front).
 * A tile changed in the map is drawn after the update of its renderers, an emptied one disappears. Animated tiles
 * (red to green, blue to green after half a second) all advance in the same update.
 */
@MightySceneTest(config = TextureRegionsGLTest.Config.class, sources = "src/test/resources/tile-maps")
class TileMapLayersGLTest {
    private static final int SCALE = 16, LEFT = 16, TOP = 16;
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, CLEAR = 0x334D66;
    private static final int TILE_INDICES = 6;

    // The map loaded, the renderer of its layers placed, its atlas texture sent by a few frames, then the test; the
    // renderer unloaded after it
    private static void withLayers(SceneRunner runner, String mapName, Consumer<Fixture> test) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            LayersTileMapRenderer layers = new LayersTileMapRenderer(EngineResources.TEXTURE_2D, true);
            TileMapInstance map;
            try (Views.Scope ignored = Views.enter(scene)) {
                map = new TileMapInstance(Views.engine().resources().getResource(TileMap.class, mapName));
                layers.setTileMap(map);
                for (String category : layers.getCategories()) {
                    TileMapRenderer renderer = layers.getTileMapRenderer(category);
                    renderer.setScale(new Vector3f(SCALE, SCALE, 1));
                    renderer.setPosition(new Vector3f(LEFT, TOP, 0));
                }
            }
            try {
                runner.frames(5);
                try (Views.Scope ignored = Views.enter(scene)) {
                    Capture capture = new Capture(runner);
                    test.accept(new Fixture(scene, map, layers, capture));
                }
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    layers.unload();
                }
            }
        });
    }

    private static final class Fixture {
        final Scene scene;
        final TileMapInstance map;
        final LayersTileMapRenderer layers;
        final Capture capture;

        Fixture(Scene scene, TileMapInstance map, LayersTileMapRenderer layers, Capture capture) {
            this.scene = scene;
            this.map = map;
            this.layers = layers;
            this.capture = capture;
        }

        CapturedDrawing draw(Runnable drawing) {
            return capture.draw(drawing);
        }

        // The color at the center of the tile (x, y), 0xRRGGBB
        int tile(CapturedDrawing picture, int x, int y) {
            return picture.image().rgb(LEFT + x * SCALE + SCALE / 2, TOP + y * SCALE + SCALE / 2);
        }

        int indices(String category) {
            return layers.getTileMapRenderer(category).getMesh().getIndexCount();
        }
    }

    private static void assertColor(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int difference = Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF));
            if (difference > 2)
                assertEquals(String.format("%06X", expected), String.format("%06X", actual), what);
        }
    }

    @Test
    void eachCategoryHoldsTheNonEmptyTilesOfItsLayersInTheOrderOfTheMap(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            assertEquals(Arrays.asList("Back", "Front"), new ArrayList<>(fixture.layers.getCategories()));
            assertEquals(5 * TILE_INDICES, fixture.indices("Back"));
            assertEquals(TILE_INDICES, fixture.indices("Front"));
            assertEquals(fixture.map, fixture.layers.getTileMapRenderer("Back").getTileMap());
        });
    }

    // Front over Back, in every mode of the batch; one category alone draws only its tiles
    @Test
    void theCategoriesAreDrawnInTheOrderOfTheMap(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            for (EBatch2DMode mode : EBatch2DMode.values()) {
                Views.engine().setBatch2DMode(mode);
                CapturedDrawing all = fixture.draw(fixture.layers::display);
                assertColor(BLUE, fixture.tile(all, 1, 0), mode + ": Front over Back");
                assertColor(RED, fixture.tile(all, 0, 0), mode + ": Back");
                assertColor(CLEAR, fixture.tile(all, 2, 1), mode + ": empty tile");
            }

            CapturedDrawing back = fixture.draw(() -> fixture.layers.display("Back"));
            assertColor(RED, fixture.tile(back, 1, 0), "Back alone");
            CapturedDrawing front = fixture.draw(() -> fixture.layers.display("Front"));
            assertColor(BLUE, fixture.tile(front, 1, 0), "Front alone");
            assertColor(CLEAR, fixture.tile(front, 0, 0), "Front alone");
            // An unknown category draws nothing
            CapturedDrawing none = fixture.draw(() -> fixture.layers.display("Middle"));
            assertColor(CLEAR, fixture.tile(none, 1, 0), "unknown category");
        });
    }

    // Tile types of the map: 0 the first tile of the tileset (red), -1 empty. Nothing to clear: each renderer follows
    // the version of the tiles of the map
    @Test
    void aChangedTileIsDrawnAfterTheUpdate(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            TileMapInstance map = fixture.map;
            try {
                map.setTileType(0, 2, 1, 1);
                map.setTileType(0, 0, 0, 2);
                // Not yet: the renderers are built again by their update
                assertEquals(5 * TILE_INDICES, fixture.indices("Back"));
                assertTrue(fixture.capture.uploadedBy(fixture.layers::update) > 0, "built again");
                assertEquals(6 * TILE_INDICES, fixture.indices("Back"));
                assertEquals(TILE_INDICES, fixture.indices("Front"));
                CapturedDrawing changed = fixture.draw(fixture.layers::display);
                assertColor(GREEN, fixture.tile(changed, 2, 1), "filled tile");
                assertColor(BLUE, fixture.tile(changed, 0, 0), "changed tile");
                assertColor(BLUE, fixture.tile(changed, 1, 0), "Front kept");

                assertEquals(0, fixture.capture.uploadedBy(fixture.layers::update), "no change: nothing built again");
                assertEquals(0, fixture.capture.uploadedBy(fixture.layers::update), "no change: nothing built again");

                map.setTileType(1, 1, 0, -1);
                fixture.layers.update();
                assertEquals(TILE_INDICES, fixture.indices("Front"), "its place kept, nothing drawn there");
                CapturedDrawing emptied = fixture.draw(fixture.layers::display);
                assertColor(RED, fixture.tile(emptied, 1, 0), "Back under the emptied Front tile");
            } finally {
                map.setTileType(0, 2, 1, -1);
                map.setTileType(0, 0, 0, 0);
                map.setTileType(1, 1, 0, 2);
                fixture.layers.update();
            }
        });
    }

    // One instance for what is drawn, what blocks and what stops the light; another game over the same map sees nothing
    @Test
    void aChangedTileIsSeenByTheDrawingTheCollisionsAndTheShadows(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            TileMapInstance map = fixture.map;
            TileMapArcadeGrid collisions = new TileMapArcadeGrid(map, "Back", 0, SCALE,
                    type -> type >= 0 ? EArcadeCell.SOLID : EArcadeCell.EMPTY);
            TileMapOccluderGrid shadows = TileMapOccluderGrid.ofTileRule(map, SCALE, tile -> EOccluderCell.OPAQUE, 0);
            assertEquals(EArcadeCell.EMPTY, collisions.cell(2, 1));
            assertEquals(EOccluderCell.CLEAR, shadows.cell(2, 1));
            assertEquals(EArcadeCell.SOLID, collisions.cell(0, 0));

            map.setTileType(0, 2, 1, 1);
            map.setTileType(0, 0, 0, -1);
            fixture.layers.update();
            assertEquals(EArcadeCell.SOLID, collisions.cell(2, 1));
            assertEquals(EArcadeCell.EMPTY, collisions.cell(0, 0));
            assertEquals(EOccluderCell.OPAQUE, shadows.cell(2, 1));
            assertEquals(EOccluderCell.CLEAR, shadows.cell(0, 0));
            CapturedDrawing changed = fixture.draw(fixture.layers::display);
            assertColor(GREEN, fixture.tile(changed, 2, 1), "filled tile");
            assertColor(CLEAR, fixture.tile(changed, 0, 0), "emptied tile");

            fixture.layers.setTileMap(new TileMapInstance(map.map()));
            assertEquals(5 * TILE_INDICES, fixture.indices("Back"));
            assertEquals(-1, map.map().getTileType(0, 2, 1));
        });
    }

    // One change of the map is seen by the renderer of each category, whatever the order of their updates
    @Test
    void everyCategorySeesTheSameChange(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            TileMapInstance map = fixture.map;
            try {
                map.setTileType(0, 2, 1, 1);
                map.setTileType(1, 0, 1, 2);
                fixture.layers.getTileMapRenderer("Front").update();
                fixture.layers.getTileMapRenderer("Back").update();
                assertEquals(6 * TILE_INDICES, fixture.indices("Back"));
                assertEquals(6 * TILE_INDICES, fixture.indices("Front"), "a place for each cell of a layer filled");
                CapturedDrawing changed = fixture.draw(fixture.layers::display);
                assertColor(GREEN, fixture.tile(changed, 2, 1), "Back tile");
                assertColor(BLUE, fixture.tile(changed, 0, 1), "Front tile");
            } finally {
                map.setTileType(0, 2, 1, -1);
                map.setTileType(1, 0, 1, -1);
                fixture.layers.update();
            }
        });
    }

    // Bytes of the texture position, the region and the position of the four corners of a tile
    private static final long TILE_BYTES = (8 + 16 + 8) * Float.BYTES;

    @Test
    void aTileChangedSendsItselfAlone(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            TileMapInstance map = fixture.map;
            Runnable update = fixture.layers::update;
            map.setTileType(0, 0, 0, 1);
            assertEquals(TILE_BYTES, fixture.capture.uploadedBy(update), "a tile for another one");
            map.setTileType(0, 0, 0, -1);
            assertEquals(TILE_BYTES, fixture.capture.uploadedBy(update), "a cell emptied");
            map.setTileType(0, 0, 0, 2);
            assertEquals(TILE_BYTES, fixture.capture.uploadedBy(update), "filled again");
            map.setTileType(0, 0, 0, 1);
            map.setTileType(0, 0, 0, 0);
            map.setTileType(0, 1, 0, 1);
            assertEquals(2 * TILE_BYTES, fixture.capture.uploadedBy(update), "two cells side by side");

            // A cell empty since the start: its whole layer once, then alone too
            map.setTileType(1, 2, 0, 1);
            assertTrue(fixture.capture.uploadedBy(update) > TILE_BYTES);
            map.setTileType(1, 2, 1, 1);
            assertEquals(TILE_BYTES, fixture.capture.uploadedBy(update), "the next one of the layer");
        });
    }

    // Any run of changes: the picture is the one of renderers built from the tiles as they are, drawn alone or batched
    @ParameterizedTest
    @ValueSource(strings = { "layers", "animated" })
    void tilesChangedOneByOneAreDrawnAsBuiltAgain(String name, SceneRunner runner) {
        withLayers(runner, name, fixture -> {
            Random random = new Random(11);
            TileMapInstance map = fixture.map;
            for (int step = 0; step < 40; ++step) {
                for (int changes = random.nextInt(4); changes >= 0; --changes)
                    map.setTileType(random.nextInt(map.map().tileLayerCount()), random.nextInt(map.map().mapWidth()),
                            random.nextInt(map.map().mapHeight()), random.nextInt(4) - 1);
                for (String category : fixture.layers.getCategories())
                    fixture.layers.getTileMapRenderer(category).update(0f);

                LayersTileMapRenderer built = new LayersTileMapRenderer(EngineResources.TEXTURE_2D, true);
                built.setTileMap(map);
                for (String category : built.getCategories()) {
                    built.getTileMapRenderer(category).setScale(new Vector3f(SCALE, SCALE, 1));
                    built.getTileMapRenderer(category).setPosition(new Vector3f(LEFT, TOP, 0));
                }
                for (EBatch2DMode mode : List.of(EBatch2DMode.OFF, EBatch2DMode.ORPHAN)) {
                    Views.engine().setBatch2DMode(mode);
                    ImageComparison comparison = ImageComparison.compare(fixture.draw(built::display).image(),
                            fixture.draw(fixture.layers::display).image(), ImageTolerance.STRICT);
                    assertEquals(0, comparison.differentPixels(), mode + ", step " + step + ": " + comparison);
                }
                built.unload();
            }
        });
    }

    // A map set again replaces the renderers (the previous ones unloaded: the kit checks the leaks around the test)
    @Test
    void aMapSetAgainReplacesItsRenderers(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            TileMapRenderer previous = fixture.layers.getTileMapRenderer("Back");
            fixture.layers.setTileMap(fixture.map);
            TileMapRenderer current = fixture.layers.getTileMapRenderer("Back");
            assertNotSame(previous, current, "a new renderer");
            assertEquals(5 * TILE_INDICES, current.getMesh().getIndexCount());
        });
    }

    // Its renderers let go: a second unload gives back no geometry again (an exception of the count), and a map given
    // after it is drawn
    @Test
    void unloadedTwiceThenGivenAMapAgain(SceneRunner runner) {
        withLayers(runner, "layers", fixture -> {
            fixture.layers.unload();
            fixture.layers.unload();
            assertTrue(fixture.layers.getCategories().isEmpty());
            fixture.layers.display();
            fixture.layers.setTileMap(fixture.map);
            assertEquals(List.of("Back", "Front"), new ArrayList<>(fixture.layers.getCategories()));
            assertEquals(5 * TILE_INDICES, fixture.layers.getTileMapRenderer("Back").getMesh().getIndexCount());
        });
    }

    // Both animations change at the same tick: each one advances (the update stopped at the first that changed, the
    // other ones drifted apart)
    @Test
    void everyAnimatedTileAdvancesInTheSameUpdate(SceneRunner runner) {
        withLayers(runner, "animated", fixture -> {
            CapturedDrawing before = fixture.draw(fixture.layers::display);
            assertColor(RED, fixture.tile(before, 0, 0), "first frame of the first animation");
            assertColor(BLUE, fixture.tile(before, 1, 0), "first frame of the second animation");

            // 0.6 s of ticks, an update at each (a single long tick moves the game by 4 ticks at most): past the first
            // frame of both (0.5 s)
            double end = runner.engine().time() + 0.6;
            while (runner.engine().time() < end) {
                runner.engine().step();
                fixture.layers.update();
            }
            CapturedDrawing after = fixture.draw(fixture.layers::display);
            assertColor(GREEN, fixture.tile(after, 0, 0), "second frame of the first animation");
            assertColor(GREEN, fixture.tile(after, 1, 0), "second frame of the second animation");
        });
    }
}
