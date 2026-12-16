package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A tile set of Tiled read into a TileSet: texture by path, properties, zones, animations; refused cases
@ExtendWith(BareEngineExtension.class)
class TiledTileSetReaderTest {
    private TiledTestResources files;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        files = new TiledTestResources(List.of(), new TiledTileSetReader());
    }

    private TileSet read(String name) {
        TileSet tileSet = files.resources.getResource(TileSet.class, name);
        assertNotNull(tileSet, name);
        files.tileSets.initWithFile(tileSet);
        return tileSet;
    }

    @Test
    void tileSetRead() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read("blocks"));
        TileSet blocks = files.resources.getResource(TileSet.class, "blocks");

        assertEquals("blocks", blocks.texture(), "the texture declared at the path of the image");
        assertEquals(new Vector2i(16, 16), blocks.tileSize());
        assertTrue(blocks.usesRotation() && blocks.usesFlip(), "16 ids per tile, for the orientations of Tiled");
        assertEquals("Terrain", blocks.properties().className());
        assertEquals("MightyLibrary", blocks.properties().getString("Author", ""));

        assertTrue(blocks.tileProperties(1).getBool("Collision", false));
        List<TileShape> half = blocks.tileShapes(1);
        assertEquals(1, half.size());
        assertEquals(EMapObjectShape.RECTANGLE, half.get(0).shape());
        assertEquals(8f, half.get(0).y());
        assertEquals(16f, half.get(0).width());
        assertEquals(8f, half.get(0).height());

        MapProperties platform = blocks.tileProperties(2);
        assertEquals("Platform", platform.className(), "the class of a tile is its \"type\"");
        assertTrue(platform.getBool("JumpThrough", false));
        assertEquals(0.25f, platform.getFloat("Friction", 0));
        assertEquals(0xff336699, platform.getColorArgb("Tint", 0));
        assertEquals("sounds/step.ogg", platform.getFile("Step", null), "a file relative to the tile set");
        assertFalse(platform.has("Unset"), "an unset color has no value");
        List<TileShape> zones = blocks.tileShapes(2);
        assertEquals(2, zones.size());
        assertEquals("top", zones.get(0).name());
        assertEquals(5f, zones.get(0).height());
        assertEquals(EMapObjectShape.POLYLINE, zones.get(1).shape());
        assertEquals(2, zones.get(1).pointCount());
        assertEquals(2f, zones.get(1).height());

        TileSet.TileAnimation animation = blocks.getAnimation(3 * TiledTileSets.IDS_PER_TILE);
        assertNotNull(animation);
        assertEquals(2, animation.getFrameCount());
        assertEquals(4 * TiledTileSets.IDS_PER_TILE, animation.getTileId(1));
        assertEquals(0.25f, animation.getTime(1), 1e-6, "milliseconds to seconds");

        assertEquals(EMapObjectShape.ELLIPSE, blocks.tileShapes(5).get(0).shape());
        assertSame(MapProperties.EMPTY, blocks.tileProperties(0));
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("rotated zones"), problems.get(0).message());
    }

    @Test
    void refusedTileSets() {
        assertRefused("images", "collection of images");
        assertRefused("margin", "margin or a spacing");
        assertRefused("undeclared", "textures.json");
        assertRefused("frame", "duration 0");
    }

    private void assertRefused(String name, String reason) {
        ResourceException failure = assertThrows(ResourceException.class, () -> read(name));
        assertTrue(failure.getMessage().contains("bad/" + name + ".tsj"), failure.getMessage());
        assertTrue(failure.getMessage().contains(reason), failure.getMessage());
    }
}
