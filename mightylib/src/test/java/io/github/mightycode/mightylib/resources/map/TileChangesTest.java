package io.github.mightycode.mightylib.resources.map;

import org.json.JSONArray;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The tiles changed in a map: their JSON and its order, what is refused, the renames of a conversion
class TileChangesTest {
    private static final int LAYER = 3, NUMBERED = ~0;

    private static TileChanges.Tile tile(String tileset, int id, int orientation) {
        return new TileChanges.Tile(tileset, id, orientation);
    }

    private static TileChanges read(String json) {
        return TileChanges.FromJson(new JSONArray(json));
    }

    private static void assertJson(String expected, TileChanges changes) {
        assertEquals(new JSONArray(expected).toString(), changes.toJson().toString());
    }

    @Test
    void whatIsChangedIsCounted() {
        TileChanges changes = new TileChanges();
        assertTrue(changes.isEmpty());
        assertJson("[]", changes);
        changes.clear();
        assertEquals(0, changes.version(), "nothing to forget");

        changes.put(LAYER, 1, 2, tile("walls", 5, 0));
        changes.put(LAYER, 1, 2, tile("walls", 6, 0));
        changes.put(NUMBERED, 1, 2, TileChanges.Tile.EMPTY);
        assertEquals(2, changes.count());
        assertEquals(3, changes.version());
        changes.put(LAYER, 1, 2, tile("walls", 6, 0));
        changes.remove(LAYER, 2, 1);
        changes.remove(9, 1, 2);
        assertEquals(3, changes.version(), "nothing changed");

        changes.remove(LAYER, 1, 2);
        assertEquals(1, changes.count());
        assertEquals(1, changes.layers().size(), "a layer without change is forgotten");
        changes.clear();
        assertTrue(changes.isEmpty());
        assertEquals(5, changes.version());
    }

    @Test
    void theOrderOfTheJsonIsTheOneOfTheMap() {
        TileChanges changes = new TileChanges();
        changes.put(~1, 0, 0, tile("walls", 1, 0));
        changes.put(NUMBERED, 0, 0, tile("walls", 1, 0));
        changes.put(12, 0, 0, tile("walls", 1, 0));
        changes.put(LAYER, 5, 0, TileChanges.Tile.EMPTY);
        changes.put(LAYER, 0, 1, tile("walls", 17, 9));
        changes.put(LAYER, 300, 0, tile("walls", 18, 0));
        changes.put(LAYER, 2, 0, tile("walls", 19, 0));
        changes.put(LAYER, 9, 9, tile("ground", 0, 15));

        String expected = "[{\"layer\": 3, \"tileset\": \"ground\", \"cells\": [9, 9, 0, 15]},"
                + "{\"layer\": 3, \"tileset\": \"walls\", \"cells\": [2, 0, 19, 0, 300, 0, 18, 0, 0, 1, 17, 9]},"
                + "{\"layer\": 3, \"cells\": [5, 0]},"
                + "{\"layer\": 12, \"tileset\": \"walls\", \"cells\": [0, 0, 1, 0]},"
                + "{\"tileLayer\": 0, \"tileset\": \"walls\", \"cells\": [0, 0, 1, 0]},"
                + "{\"tileLayer\": 1, \"tileset\": \"walls\", \"cells\": [0, 0, 1, 0]}]";
        assertJson(expected, changes);

        TileChanges read = read(changes.toJson().toString());
        assertEquals(8, read.count());
        assertJson(expected, read);
    }

    @Test
    void whatIsNotAListOfChangesIsRefused() {
        String layer = "\"layer\": 3, ", tileset = "\"tileset\": \"walls\", ", cells = "\"cells\": [1, 2, 5, 0]";
        assertEquals(1, read("[{" + layer + tileset + cells + "}]").count());
        for (String entry : List.of("1", "[]", "{}", "{" + tileset + cells + "}", "{" + layer + tileset + "\"cell\": []}",
                "{" + layer + "\"tileLayer\": 0, " + tileset + cells + "}",
                "{\"layer\": 0, " + tileset + cells + "}", "{\"layer\": \"3\", " + tileset + cells + "}",
                "{\"layer\": 3.0, " + tileset + cells + "}", "{\"layer\": null, " + tileset + cells + "}",
                "{\"tileLayer\": -1, " + tileset + cells + "}",
                "{" + layer + "\"tileset\": \"\", " + cells + "}", "{" + layer + "\"tileset\": 1, " + cells + "}",
                "{" + layer + "\"tileset\": null, " + cells + "}",
                "{" + layer + tileset + "\"cells\": 1}", "{" + layer + tileset + "\"cells\": [1, 2]}",
                "{" + layer + "\"cells\": [1]}",
                "{" + layer + tileset + "\"cells\": [-1, 2, 5, 0]}", "{" + layer + tileset + "\"cells\": [1, -2, 5, 0]}",
                "{" + layer + tileset + "\"cells\": [1, 2, -5, 0]}", "{" + layer + tileset + "\"cells\": [1, 2, 5, -1]}",
                "{" + layer + tileset + "\"cells\": [1, 2, 5, 16]}", "{" + layer + tileset + "\"cells\": [1, 2, 5.5, 0]}",
                "{" + layer + tileset + "\"cells\": [1, \"2\", 5, 0]}",
                "{" + layer + tileset + "\"cells\": [1, 2, 5, 0, 1, 2, 5, 0]}",
                "{" + layer + "\"cells\": [1, 2, 1, 2]}"))
            assertThrows(IllegalArgumentException.class, () -> read("[" + entry + "]"), entry);
        assertThrows(IllegalArgumentException.class, () -> read("[{" + layer + tileset + cells + "}, {" + layer
                + "\"cells\": [1, 2]}]"), "changed then emptied");
    }

    @Test
    void aTilesetIsRenamed() {
        TileChanges changes = read("[{\"layer\": 3, \"tileset\": \"walls\", \"cells\": [1, 2, 5, 9]},"
                + "{\"layer\": 3, \"cells\": [0, 0]}, {\"layer\": 4, \"tileset\": \"ground\", \"cells\": [1, 2, 5, 0]}]");
        int version = changes.version();
        changes.renameTileset("sky", "ground");
        changes.renameTileset("walls", "walls");
        assertEquals(version, changes.version());
        assertThrows(IllegalArgumentException.class, () -> changes.renameTileset("walls", ""));

        // Even to one already there: a cell has one tile
        changes.renameTileset("walls", "ground");
        assertNotEquals(version, changes.version());
        assertJson("[{\"layer\": 3, \"tileset\": \"ground\", \"cells\": [1, 2, 5, 9]}, {\"layer\": 3, \"cells\": [0, 0]},"
                + "{\"layer\": 4, \"tileset\": \"ground\", \"cells\": [1, 2, 5, 0]}]", changes);
    }

    @Test
    void theChangesOfALayerAreMoved() {
        TileChanges changes = read("[{\"layer\": 3, \"cells\": [0, 0]}, {\"layer\": 4, \"cells\": [1, 1]}]");
        int version = changes.version();
        changes.moveLayer(8, 9);
        changes.moveLayer(3, 3);
        assertThrows(IllegalStateException.class, () -> changes.moveLayer(3, 4));
        assertThrows(IllegalArgumentException.class, () -> changes.moveLayer(0, 5));
        assertThrows(IllegalArgumentException.class, () -> changes.moveLayer(3, -1));
        assertEquals(version, changes.version());

        changes.moveLayer(3, 7);
        assertNotEquals(version, changes.version());
        assertEquals(2, changes.count());
        assertJson("[{\"layer\": 4, \"cells\": [1, 1]}, {\"layer\": 7, \"cells\": [0, 0]}]", changes);
    }

    // Whatever the way there: a replay compares the hash at each tick
    @Test
    void theSameTilesChangedAreEqual() {
        Random random = new Random(7);
        TileChanges changes = new TileChanges();
        for (int i = 0; i < 2000; ++i) {
            int layer = 1 + random.nextInt(2), x = random.nextInt(8), y = random.nextInt(8);
            if (random.nextInt(3) == 0)
                changes.remove(layer, x, y);
            else
                changes.put(layer, x, y, random.nextInt(5) == 0 ? TileChanges.Tile.EMPTY
                        : tile(random.nextBoolean() ? "walls" : "ground", random.nextInt(4), random.nextInt(16)));
            if (i % 100 == 0) {
                TileChanges read = TileChanges.FromJson(changes.toJson());
                assertEquals(read, changes);
                assertEquals(read.hashCode(), changes.hashCode());
            }
        }

        changes.renameTileset("walls", "ground");
        changes.moveLayer(2, 5);
        TileChanges read = TileChanges.FromJson(changes.toJson());
        assertEquals(read, changes);
        assertEquals(read.hashCode(), changes.hashCode());

        changes.put(5, 20, 20, tile("ground", 1, 0));
        assertNotEquals(read, changes);
        assertNotEquals(read.hashCode(), changes.hashCode());
        changes.clear();
        assertEquals(new TileChanges(), changes);
        assertEquals(new TileChanges().hashCode(), changes.hashCode());
    }

    // The same tile on the other layer, at the cell beside: another hash
    @Test
    void closeChangesHaveTheirOwnHash() {
        Set<Integer> hashes = new HashSet<>();
        for (int layer = 1; layer <= 3; ++layer) {
            for (int y = 0; y < 16; ++y) {
                for (int x = 0; x < 16; ++x) {
                    TileChanges changes = new TileChanges();
                    changes.put(layer, x, y, tile("walls", 1, 0));
                    changes.put(layer, x + 1, y, tile("walls", 2, 0));
                    hashes.add(changes.hashCode());
                }
            }
        }
        assertEquals(3 * 16 * 16, hashes.size());
    }
}
