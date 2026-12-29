package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import org.joml.Vector2i;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/*
 * Bench of a save with 100 000 tiles changed (a map of 400 x 250 tiles dug everywhere): ms to give its JSON (on the
 * thread of the game), to make its text, to read them again, to apply them to the map; KiB of the text. Only with
 * -Dmightylib.bench=true: it measures, it checks nothing. Medians after a warm-up.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
class TileChangesBenchTest {
    private static final int WIDTH = 400, HEIGHT = 250, TILES = 64;
    private static final int WARM_UP_PASSES = 10, PASSES = 15;

    private static double median(double[] values) {
        Arrays.sort(values);
        return values[values.length / 2];
    }

    @Test
    void aSaveOfManyTiles() {
        TileSet walls = new TileSet("walls", "walls.tsj");
        walls.setTilesNumberAxis(TILES, 1);
        walls.setTileParameters(true, true);
        TileMap map = new TileMap("room", "room.tmj");
        map.addTileset(walls, 0);
        map.setLayers(new Vector2i(WIDTH, HEIGHT), List.of(new TileLayer(new Vector2i(WIDTH, HEIGHT),
                new MapLayer.Attributes().id(1))));
        EntityStates states = new EntityStates();
        TileMapInstance tiles = new TileMapInstance(map, states.tiles("room"));
        for (int y = 0; y < HEIGHT; ++y) {
            for (int x = 0; x < WIDTH; ++x)
                tiles.setTileType(0, x, y, 16 * (1 + (x + y) % (TILES - 1)));
        }

        double[][] nanos = new double[4][PASSES];
        int length = 0;
        for (int pass = -WARM_UP_PASSES; pass < PASSES; ++pass) {
            long start = System.nanoTime();
            JSONObject json = states.toJson();
            long given = System.nanoTime();
            String text = json.toString(2);
            long written = System.nanoTime();
            EntityStates read = EntityStates.FromJson(new JSONObject(text));
            long readAt = System.nanoTime();
            new TileMapInstance(map, read.tiles("room")).tilesVersion();
            long applied = System.nanoTime();
            length = text.length();
            if (pass >= 0) {
                nanos[0][pass] = given - start;
                nanos[1][pass] = written - given;
                nanos[2][pass] = readAt - written;
                nanos[3][pass] = applied - readAt;
            }
        }
        System.out.printf(Locale.ROOT, "{\"bench\": \"tiles saved %d\", \"jsonMs\": %.1f, \"textMs\": %.1f, "
                        + "\"readMs\": %.1f, \"applyMs\": %.1f, \"textKiB\": %d}%n", states.tiles("room").count(),
                median(nanos[0]) / 1e6, median(nanos[1]) / 1e6, median(nanos[2]) / 1e6, median(nanos[3]) / 1e6,
                length / 1024);
    }
}
