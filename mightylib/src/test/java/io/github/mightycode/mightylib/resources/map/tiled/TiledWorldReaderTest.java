package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.map.MapWorld;
import io.github.mightycode.mightylib.resources.map.MapWorldLoader;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A world of Tiled read into a MapWorld: maps by file, patterns, what is left out
@ExtendWith(BareEngineExtension.class)
class TiledWorldReaderTest {
    private final MapWorldLoader worlds = new MapWorldLoader();
    private TiledTestResources files;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        files = new TiledTestResources(List.of(worlds), new TiledMapReader(), new TiledWorldReader());
    }

    private MapWorld read(String name) {
        MapWorld world = files.resources.getResource(MapWorld.class, name);
        assertNotNull(world, name);
        worlds.initWithFile(world);
        return world;
    }

    private static String describe(MapWorld.Placement placement) {
        return placement.mapName() + " " + placement.path() + " " + placement.x() + " " + placement.y() + " "
                + placement.width() + " " + placement.height();
    }

    @Test
    void mapsThenPatterns() {
        List<MapWorld.Placement> placements = new ArrayList<>();
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> placements.addAll(read("castle").placements()));

        List<String> described = new ArrayList<>();
        for (MapWorld.Placement placement : placements)
            described.add(describe(placement));
        assertEquals(List.of(
                "hall world/hall.tmj 0 0 320 180",
                "cave world/cave.tmj 320 0 320 180",
                "tower world/sub/tower.tmj 640 -180 160 360",
                "region-0-1 world/region-0-1.tmj 0 180 320 180",
                "region-1-1 world/region-1-1.tmj 320 180 320 180"), described,
                "the files of the patterns in the folder of the world only, in alphabetical order");

        assertEquals(3, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("missing.tmj"), problems.toString());
        assertTrue(problems.get(0).message().contains("castle.world"), problems.toString());
        assertTrue(problems.get(1).message().contains("invalid regexp"), problems.toString());
        assertTrue(problems.get(2).message().contains("fewer than two groups"), problems.toString());
    }

    // Its nested repetitions, with a group read again, try every way to cut the name: hours on this one
    @Test
    @Timeout(20)
    void aRegexpThatWouldNeverEndIsLeftOut(@TempDir Path folder) throws IOException {
        Files.writeString(Files.createDirectories(folder.resolve("textures")).resolve("textures.json"), "{}");
        Path world = Files.createDirectories(folder.resolve("world"));
        Files.writeString(world.resolve("a".repeat(60) + ".tmj"), "{}");
        Files.writeString(world.resolve("region-2-3.tmj"), "{}");
        Files.writeString(world.resolve("slow.world"), "{\"type\": \"world\", \"patterns\": ["
                + "{\"regexp\": \"((a+)+)+(\\\\d)\\\\1\", \"multiplierX\": 10, \"multiplierY\": 10},"
                + "{\"regexp\": \"region-(\\\\d+)-(\\\\d+)\\\\.tmj\", \"multiplierX\": 10, \"multiplierY\": 10}]}");
        MapWorldLoader loader = new MapWorldLoader();
        MapWorld slow = new TiledTestResources(folder, List.of(loader), new TiledMapReader(), new TiledWorldReader())
                .resources.getResource(MapWorld.class, "slow");

        List<LogEntry> problems = TiledTestResources.problemsOf(() -> loader.initWithFile(slow));
        List<MapWorld.Placement> placements = slow.placements();
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("takes too long"), problems.toString());
        assertEquals(1, placements.size(), "the other patterns are read");
        assertEquals("region-2-3 world/region-2-3.tmj 20 30 10 10", describe(placements.get(0)));
    }

    @Test
    void theWorldGivesTheNeighboursOfARoom() {
        MapWorld castle = read("castle");
        List<MapWorld.Placement> out = new ArrayList<>();

        assertTrue(castle.neighbours("hall", 0, 1, out));
        List<String> names = new ArrayList<>();
        for (MapWorld.Placement placement : out)
            names.add(placement.mapName());
        assertEquals(List.of("cave", "region-0-1"), names, "region-1-1 shares only a corner");
        assertEquals("tower", castle.mapAt(700, -100).mapName());
    }

    @Test
    void aMapPlacedTwiceKeepsItsFirstPlacement() {
        List<MapWorld.Placement> placements = new ArrayList<>();
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> placements.addAll(read("twice").placements()));

        List<String> described = new ArrayList<>();
        for (MapWorld.Placement placement : placements)
            described.add(describe(placement));
        assertEquals(List.of(
                "hall world/hall.tmj 0 0 320 180",
                "region-0-1 world/region-0-1.tmj 320 0 320 180",
                "region-1-1 world/region-1-1.tmj 320 180 320 180"), described,
                "by its file twice, then by its file and a pattern");

        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("world/hall.tmj is placed twice"), problems.toString());
        assertTrue(problems.get(1).message().contains("world/region-0-1.tmj is placed twice"), problems.toString());
    }

    @Test
    void aMapWithoutSizeIsRefused() {
        ResourceException error = assertThrows(ResourceException.class, () -> read("broken"));

        assertTrue(error.getMessage().contains("broken.world"), error.getMessage());
        assertTrue(error.getMessage().contains("width"), error.getMessage());
    }
}
