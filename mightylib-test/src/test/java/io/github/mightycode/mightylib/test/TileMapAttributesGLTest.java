package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.BatchPictures.Capture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The drawing attributes of the layers: a map of 3 x 2 tiles of one texel, drawn x16 from (16, 16), of the layers the
 * test gives (LayersReader), reloaded to change them. Far (red everywhere) has the attributes of the test, Near (a
 * blue tile at (1, 0)) has none. The image of the image layers: 3 texels side by side, red, green and blue.
 */
@MightySceneTest(config = TileMapAttributesGLTest.Config.class, sources = "src/test/resources/tile-maps")
class TileMapAttributesGLTest {
    private static final int SCALE = 16, LEFT = 16, TOP = 16;
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, CLEAR = 0x334D66;
    private static final int[] IMAGE = {RED, GREEN, BLUE};
    // The tiles of sliceTiles.tsj: 16 ids per tile
    private static final int RED_TILE = 0, BLUE_TILE = 2 * 16;
    private static final Vector2i SIZE = new Vector2i(3, 2);

    // The layers of the next read of the map
    private static volatile Function<TextureData, List<MapLayer>> layers =
            image -> farAndNear(new MapLayer.Attributes());

    static final class LayersReader implements IResourceReader<TileMap> {
        @Override
        public Class<TileMap> type() {
            return TileMap.class;
        }

        @Override
        public List<String> extensions() {
            return List.of(".testlayers");
        }

        @Override
        public void read(TileMap map, Resources resources) {
            map.addTileset(resources.resolveResource(TileSet.class, map.path(), "../tileset/sliceTiles.tsj"), 0);
            map.setTileSize(1, 1);
            TextureData image = resources.resolveResource(TextureData.class, map.path(),
                    "../textures/tiles/layerTiles.png");
            map.addDependency(image);
            map.setLayers(SIZE, layers.apply(image));
        }
    }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new IPlugin() {
                @Override
                public String namespace() {
                    return "tileattributes";
                }

                @Override
                public void register(EngineRegistry registry) {
                    registry.resources().add(new TileSetLoader()).add(new TileMapLoader()).reader(new LayersReader());
                    Tiled.register(registry);
                }
            });
        }
    }

    private static TileLayer tiles(MapLayer.Attributes attributes, int... types) {
        TileLayer layer = new TileLayer(SIZE, attributes);
        for (int i = 0; i < types.length; ++i)
            layer.setTileType(i % SIZE.x, i / SIZE.x, types[i]);
        return layer;
    }

    private static List<MapLayer> farAndNear(MapLayer.Attributes far) {
        return List.of(
                tiles(far.id(1).name("Far"), RED_TILE, RED_TILE, RED_TILE, RED_TILE, RED_TILE, RED_TILE),
                tiles(new MapLayer.Attributes().id(2).name("Near"), -1, BLUE_TILE, -1, -1, -1, -1));
    }

    private interface Drawing {
        void run(TileMap map, SlicedTileMapRenderer slices, Capture capture);
    }

    // Reads the map again with these layers, until its new version is used
    private static void reload(SceneRunner runner, TileMap map, SlicedTileMapRenderer slices,
                               Function<TextureData, List<MapLayer>> next) {
        layers = next;
        int version = map.getVersion();
        Views.engine().resources().reload(map);
        long end = System.nanoTime() + 10_000_000_000L;
        while (map.getVersion() == version && System.nanoTime() < end)
            runner.engine().step();
        assertNotEquals(version, map.getVersion(), "reloaded");
        // The texture of the atlas sent, then the slices follow
        while (slices != null && slices.getSlice(0) != map.slices().get(0) && System.nanoTime() < end) {
            runner.engine().step();
            slices.update();
        }
        if (slices != null)
            assertSame(map.slices().get(0), slices.getSlice(0), "the slices of the new version drawn");
    }

    private static void withLayers(SceneRunner runner, Function<TextureData, List<MapLayer>> first, Drawing test) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            try (Views.Scope ignored = Views.enter(scene)) {
                TileMap map = Views.engine().resources().getResource(TileMap.class, "attributes");
                reload(runner, map, null, first);
                SlicedTileMapRenderer slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, true);
                Camera2D camera = scene.camera2D();
                Vector2f start = camera.getCamPosCopy();
                try {
                    slices.setTileMap(map);
                    slices.setScale(new Vector3f(SCALE, SCALE, 1));
                    slices.setPosition(new Vector3f(LEFT, TOP, 0));
                    for (int i = 0; i < 5; ++i)
                        runner.engine().step();
                    test.run(map, slices, new Capture(runner));
                } finally {
                    camera.setPos(start);
                    slices.unload();
                }
            }
        });
    }

    private static void withFar(SceneRunner runner, Supplier<MapLayer.Attributes> far, Drawing test) {
        withLayers(runner, image -> farAndNear(far.get()), test);
    }

    // An image, an object layer (index 1), then Near
    private static List<MapLayer> imageAndNear(TextureData image, MapLayer.Attributes attributes, boolean repeatX,
                                               boolean repeatY) {
        return List.of(new ImageLayer(attributes.id(3).name("Sky"), image, repeatX, repeatY),
                new ObjectLayer(new MapLayer.Attributes().id(4).name("Actors"), List.of()),
                tiles(new MapLayer.Attributes().id(2).name("Near"), -1, BLUE_TILE, -1, -1, -1, -1));
    }

    // The color at the center of the cell (x, y) of the grid of the map in the world, 0xRRGGBB
    private static int cell(CapturedDrawing picture, float x, float y) {
        Vector2f screen = Views.current().camera2D().worldToScreen(LEFT + (x + 0.5f) * SCALE,
                TOP + (y + 0.5f) * SCALE, new Vector2f());
        return picture.image().rgb(Math.round(screen.x), Math.round(screen.y));
    }

    private static void assertColor(int expected, int actual, String what) {
        for (int shift = 0; shift <= 16; shift += 8) {
            int difference = Math.abs(((expected >> shift) & 0xFF) - ((actual >> shift) & 0xFF));
            if (difference > 2)
                assertEquals(String.format("%06X", expected), String.format("%06X", actual), what);
        }
    }

    // A color over the background, in the space of the blend (sRGB values)
    private static int over(int color, float opacity) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            result |= Math.round(((color >> shift) & 0xFF) * opacity + ((CLEAR >> shift) & 0xFF) * (1 - opacity))
                    << shift;
        return result;
    }

    private static void inEveryMode(Capture capture, Runnable drawing,
                                    BiConsumer<CapturedDrawing, String> check) {
        for (EBatch2DMode mode : EBatch2DMode.values()) {
            Views.engine().setBatch2DMode(mode);
            check.accept(capture.draw(drawing), mode + ": ");
        }
    }

    @Test
    void opacityAndTintOfTheMapAndOfTheGame(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().opacity(0.5f).tint(0xFF80FFFF), (map, slices, capture) -> {
            assertEquals(2, slices.sliceCount());
            inEveryMode(capture, slices::display, (picture, mode) -> {
                assertColor(over(0x800000, 0.5f), cell(picture, 0, 0), mode + "Far, half red");
                assertColor(BLUE, cell(picture, 1, 0), mode + "Near, without attributes");
            });

            slices.setOpacity(0, 0.5f);
            slices.setTint(0, new Color4f(0.5f, 1, 1, 1));
            slices.setOpacity(1, 0);
            inEveryMode(capture, slices::display, (picture, mode) -> {
                assertColor(over(0x400000, 0.25f), cell(picture, 0, 0), mode + "both multiplied");
                assertColor(over(0x400000, 0.25f), cell(picture, 1, 0), mode + "Near faded out");
            });

            slices.setOpacity(0, 7);
            slices.setTint(0, null);
            assertColor(over(0x800000, 0.5f), cell(capture.draw(slices::display), 0, 0), "back to the map");
            assertThrows(IllegalArgumentException.class, () -> slices.setOpacity(0, Float.NaN));
        });
    }

    @Test
    void theOffsetInPixelsOfTheMap(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().offset(2, 1), (map, slices, capture) ->
                inEveryMode(capture, slices::display, (picture, mode) -> {
                    assertColor(CLEAR, cell(picture, 1, 1), mode + "left");
                    assertColor(RED, cell(picture, 2, 1), mode + "its first tile");
                    assertColor(RED, cell(picture, 4, 2), mode + "its last tile");
                    assertColor(CLEAR, cell(picture, 5, 2), mode + "right");
                    assertColor(BLUE, cell(picture, 1, 0), mode + "Near in place");
                }));
    }

    // The view centered on the left top corner of the map (the origin): no shift; then half of the way of the camera
    @Test
    void theParallaxFollowsTheCamera(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().parallax(0.5f, 1), (map, slices, capture) -> {
            Camera2D camera = Views.current().camera2D();
            camera.setViewCenter(LEFT, TOP);
            inEveryMode(capture, slices::display, (picture, mode) -> {
                assertColor(RED, cell(picture, 0, 1), mode + "in place");
                assertColor(CLEAR, cell(picture, 3, 1), mode + "in place, right");
            });

            camera.setViewCenter(LEFT + 4 * SCALE, TOP);
            inEveryMode(capture, slices::display, (picture, mode) -> {
                assertColor(CLEAR, cell(picture, 1, 1), mode + "shifted by two tiles");
                assertColor(RED, cell(picture, 2, 1), mode + "shifted, its first tile");
                assertColor(RED, cell(picture, 4, 1), mode + "shifted, its last tile");
                assertColor(CLEAR, cell(picture, 5, 1), mode + "shifted, right");
                assertColor(BLUE, cell(picture, 1, 0), mode + "Near in place");
            });
        });
    }

    // The visible tiles are found from where the slice is drawn, not from where the map is
    @Test
    void theVisibleTilesFarFromTheMap(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().parallax(0, 0), (map, slices, capture) -> {
            Views.current().camera2D().setViewCenter(LEFT + 1000 * SCALE, TOP - 500 * SCALE);
            inEveryMode(capture, slices::display, (picture, mode) -> {
                assertColor(RED, cell(picture, 1000, -500), mode + "its first tile at the center of the view");
                assertColor(RED, cell(picture, 1002, -499), mode + "its last tile");
                assertColor(CLEAR, cell(picture, 1003, -499), mode + "after it");
            });
        });
    }

    @Test
    void theLightReceptionOfTheMapAndOfTheGame(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().properties(MapProperties.builder()
                .string(MapLayer.LIGHT_RECEPTION_PROPERTY, "AMBIENT").build()), (map, slices, capture) -> {
            assertEquals(ELightReception2D.AMBIENT, slices.getTileMapRenderer(0).getLightReception());
            assertEquals(ELightReception2D.INHERIT, slices.getTileMapRenderer(1).getLightReception());

            slices.setLightReception(ELightReception2D.NONE);
            assertEquals(ELightReception2D.AMBIENT, slices.getTileMapRenderer(0).getLightReception(), "of the map");
            assertEquals(ELightReception2D.NONE, slices.getTileMapRenderer(1).getLightReception(), "of every slice");

            slices.setLightReception(0, ELightReception2D.FULL);
            assertEquals(ELightReception2D.FULL, slices.getTileMapRenderer(0).getLightReception(), "of the slice");
            slices.setLightReception(0, null);
            assertEquals(ELightReception2D.AMBIENT, slices.getTileMapRenderer(0).getLightReception(), "the map again");
        });
    }

    // Other attributes with as many slices, then another number of slices: followed, the settings of the game kept
    @Test
    void aReloadChangesTheAttributesAndKeepsTheSettings(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().offset(2, 0).opacity(0.5f), (map, slices, capture) -> {
            slices.setOpacity(0, 0.5f);
            assertColor(over(RED, 0.25f), cell(capture.draw(slices::display), 2, 1), "before");

            reload(runner, map, slices, image -> farAndNear(new MapLayer.Attributes().tint(0xFF80FFFF)));
            assertEquals(2, slices.sliceCount());
            CapturedDrawing picture = capture.draw(slices::display);
            assertColor(over(0x800000, 0.5f), cell(picture, 0, 1), "in place again, tinted");
            assertColor(CLEAR, cell(picture, 3, 1), "nothing left of the offset");

            reload(runner, map, slices, image -> farAndNear(new MapLayer.Attributes()));
            assertEquals(1, slices.sliceCount(), "the same attributes: one slice");
            assertNull(slices.getSlice(1));
            assertColor(over(RED, 0.5f), cell(capture.draw(slices::display), 0, 1), "the opacity of the game kept");
        });
    }

    @Test
    void anImageLayerAtItsPlaceWithItsAttributes(SceneRunner runner) {
        withLayers(runner, image -> imageAndNear(image, new MapLayer.Attributes().offset(0, 1).opacity(0.5f), false,
                false), (map, slices, capture) -> {
            assertEquals(2, slices.sliceCount());
            assertNull(slices.getTileMapRenderer(0), "an image");
            inEveryMode(capture, slices::display, (picture, mode) -> {
                for (int x = 0; x < 3; ++x)
                    assertColor(over(IMAGE[x], 0.5f), cell(picture, x, 1), mode + "texel " + x);
                assertColor(CLEAR, cell(picture, 3, 1), mode + "not repeated");
                assertColor(CLEAR, cell(picture, 0, 2), mode + "one texel high");
                assertColor(CLEAR, cell(picture, 0, 0), mode + "above its offset");
                assertColor(BLUE, cell(picture, 1, 0), mode + "Near");
            });

            Views.current().camera2D().setX(5000);
            assertEquals(0, capture.draw(slices::display).drawnPixels(), "out of the view");
        });
    }

    // Far from the map, along one axis then along both: every texel of the view is the one of the image
    @Test
    void aRepeatedImageCoversTheView(SceneRunner runner) {
        withLayers(runner, image -> imageAndNear(image, new MapLayer.Attributes(), true, false),
                (map, slices, capture) -> {
                    Camera2D camera = Views.current().camera2D();
                    camera.setViewCenter(LEFT - 3000 * SCALE, TOP);
                    int across = (int) (camera.getViewWidth() / SCALE / 2) - 1;
                    inEveryMode(capture, () -> slices.display(0), (picture, mode) -> {
                        for (int x = -3000 - across; x < -3000 + across; ++x)
                            assertColor(IMAGE[Math.floorMod(x, 3)], cell(picture, x, 0), mode + "texel " + x);
                        assertColor(CLEAR, cell(picture, -3000, 1), mode + "not repeated in y");
                    });
                });
        withLayers(runner, image -> imageAndNear(image, new MapLayer.Attributes().parallax(0.5f, 0), true, true),
                (map, slices, capture) -> {
                    Camera2D camera = Views.current().camera2D();
                    camera.setViewCenter(LEFT + 2 * 1001 * SCALE, TOP + 700 * SCALE);
                    int across = (int) (camera.getViewWidth() / SCALE / 2) - 1;
                    int down = (int) (camera.getViewHeight() / SCALE / 2) - 1;
                    // Shifted by 1001 texels
                    inEveryMode(capture, () -> slices.display(0), (picture, mode) -> {
                        for (int x = 2002 - across; x < 2002 + across; ++x) {
                            for (int y = 700 - down; y < 700 + down; y += 3)
                                assertColor(IMAGE[Math.floorMod(x - 1001, 3)], cell(picture, x, y),
                                        mode + "texel " + x + ", " + y);
                        }
                    });
                });
    }

    // An entity of the object layer over the image and under the tiles
    @Test
    void anEntityBetweenAnImageAndTheTiles(SceneRunner runner) {
        withLayers(runner, image -> imageAndNear(image, new MapLayer.Attributes(), true, true),
                (map, slices, capture) -> {
                    RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
                    rectangle.setReferenceDirection(EDirection.LeftUp);
                    rectangle.setColorMode(new Color4f(1, 1, 1, 1));
                    rectangle.setSizePix(2 * SCALE, SCALE);
                    Entity entity = new Entity().setBox(LEFT, TOP, 1, 1);
                    entity.setLayer(1);
                    entity.add(new SpriteComponent(rectangle));
                    EntityWorld world = new EntityWorld();
                    world.add(entity);
                    try {
                        inEveryMode(capture, () -> world.draw(slices), (picture, mode) -> {
                            assertColor(0xFFFFFF, cell(picture, 0, 0), mode + "the entity over the image");
                            assertColor(BLUE, cell(picture, 1, 0), mode + "Near over the entity");
                            assertColor(BLUE, cell(picture, 2, 0), mode + "the image");
                        });
                    } finally {
                        world.clear();
                    }
                });
    }

    // A reload that makes an image of a slice of tiles, as many slices: another renderer
    @Test
    void aSliceOfTilesBecomesAnImage(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().opacity(0.5f), (map, slices, capture) -> {
            slices.setTint(0, new Color4f(0, 1, 1, 1));
            reload(runner, map, slices, image -> imageAndNear(image, new MapLayer.Attributes(), false, false));
            assertEquals(2, slices.sliceCount());
            runner.engine().step();
            CapturedDrawing picture = capture.draw(slices::display);
            assertColor(0, cell(picture, 0, 0), "red without its red");
            assertColor(BLUE, cell(picture, 2, 0), "the image");
        });
    }

    @Test
    void nothingLeftOnTheGPU(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        withLayers(runner, image -> imageAndNear(image, new MapLayer.Attributes(), true, true),
                (map, slices, capture) -> {
                    inEveryMode(capture, slices::display, (picture, mode) -> { });
                    reload(runner, map, slices, image -> farAndNear(new MapLayer.Attributes().opacity(0.5f)));
                });
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }

    @Test
    void aRendererOfCategoriesReportsTheAttributes(SceneRunner runner) {
        withFar(runner, () -> new MapLayer.Attributes().opacity(0.5f), (map, slices, capture) -> {
            List<String> warnings = new CopyOnWriteArrayList<>();
            ILogListener listener = entry -> {
                if (entry.level() == ELogLevel.WARNING)
                    warnings.add(entry.message());
            };
            LayersTileMapRenderer categories = new LayersTileMapRenderer(EngineResources.TEXTURE_2D, true);
            Logger.AddListener(listener);
            try {
                categories.setTileMap(map);
            } finally {
                Logger.RemoveListener(listener);
                categories.unload();
            }
            assertEquals(1, warnings.size(), warnings.toString());
            assertTrue(warnings.get(0).contains("the tile layer 1 Far has an opacity"), warnings.get(0));
        });
    }
}
