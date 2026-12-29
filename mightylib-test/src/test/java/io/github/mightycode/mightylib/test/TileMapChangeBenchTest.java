package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL11;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static io.github.mightycode.mightylib.test.BatchPictures.*;

/*
 * Bench of the tiles changed in a drawn map of 256 x 256 tiles and three layers (the last one empty in its right half):
 * ms of the changes and of the update of its renderer (the arrays, their upload), then of the GPU that catches up.
 * One JSON line per case: median and worst of the frames after a warm-up. Only with -Dmightylib.bench=true: it
 * measures, it checks nothing.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
@MightySceneTest(config = TextureRegionsGLTest.Config.class, sources = "src/test/resources/tile-maps")
class TileMapChangeBenchTest {
    private static final int SIZE = 256, LAYERS = 3;
    private static final int WARM_UP_FRAMES = 40, FRAMES = 60;

    private interface Change {
        void apply(TileMapInstance tiles, int frame);
    }

    private static TileLayer layer(int columns) {
        TileLayer layer = new TileLayer(new Vector2i(SIZE, SIZE));
        for (int y = 0; y < SIZE; ++y) {
            for (int x = 0; x < SIZE; ++x)
                layer.setTileType(x, y, x < columns ? 0 : -1);
        }
        return layer;
    }

    private static void measure(String name, SlicedTileMapRenderer renderer, Change change) {
        double[] update = new double[FRAMES], gpu = new double[FRAMES];
        double first = 0;
        for (int frame = -WARM_UP_FRAMES; frame < FRAMES; ++frame) {
            GL11.glFinish();
            long start = System.nanoTime();
            change.apply(renderer.getTileMap(), frame + WARM_UP_FRAMES);
            renderer.update();
            long updated = System.nanoTime();
            GL11.glFinish();
            long finished = System.nanoTime();
            if (frame == -WARM_UP_FRAMES)
                first = (updated - start) / 1e6;
            if (frame >= 0) {
                update[frame] = (updated - start) / 1e6;
                gpu[frame] = (finished - updated) / 1e6;
            }
        }
        Arrays.sort(update);
        Arrays.sort(gpu);
        System.out.printf(Locale.ROOT, "{\"bench\": \"%s\", \"updateMs\": %.3f, \"updateWorstMs\": %.3f, "
                        + "\"firstMs\": %.3f, \"gpuMs\": %.3f}%n", name, update[FRAMES / 2], update[FRAMES - 1], first,
                gpu[FRAMES / 2]);
    }

    @Test
    void tilesChanged(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.engine().loadUntilDone();
            SlicedTileMapRenderer renderer = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, true);
            try (Views.Scope ignored = Views.enter(scene)) {
                TileMap drawn = Views.engine().resources().getResource(TileMap.class, "layers");
                TileMap map = new TileMap(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "large", "none");
                map.addTileset(drawn.tileSetAtlas().getTileSet(0), 0);
                map.setLayers(new Vector2i(SIZE, SIZE), List.of(layer(SIZE), layer(SIZE), layer(SIZE / 2)));
                map.setPreloaded();
                Views.engine().resources().addPreLoadedResource(map);
                renderer.setTileMap(new TileMapInstance(map));
            }
            runner.frames(5);
            try (Views.Scope ignored = Views.enter(scene)) {
                // Another cell of the map at each frame
                measure("tile replaced", renderer, (tiles, frame) ->
                        tiles.setTileType(frame % LAYERS, frame, (frame * 97) % SIZE, 1));
                measure("tile emptied", renderer, (tiles, frame) ->
                        tiles.setTileType(1, frame, (frame * 89) % SIZE, -1));
                measure("empty cell filled", renderer, (tiles, frame) ->
                        tiles.setTileType(2, SIZE / 2 + frame, (frame * 83) % SIZE, 1));
                measure("100 tiles replaced", renderer, (tiles, frame) -> {
                    for (int i = 0; i < 100; ++i)
                        tiles.setTileType(0, (i * 31 + frame) % SIZE, (i * 53 + frame * 7) % SIZE, 1 + frame % 2);
                });
                measure("nothing changed", renderer, (tiles, frame) -> { });
                TileMap map = renderer.getTileMap().map();
                renderer.unload();
                Views.engine().resources().releaseOwnedResource(map, "manually");
            }
        });
    }
}
