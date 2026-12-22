package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// An object of a map made from its template: the template, then what the object changes
@ExtendWith(BareEngineExtension.class)
class TiledTemplatesTest {
    private static final String MAP = "maps/room.tmj";
    private TiledTestResources files;
    private TileMap map;
    private TiledObjects.Context context;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        files = new TiledTestResources(List.of(new TiledProjectLoader(), new TiledTemplateLoader()),
                new TiledTileSetReader());
        map = new TileMap("room", MAP);
        TiledClasses classes = TiledClasses.parse(FileMethods.readJSONObject(files.resources.sources(),
                "project/game.tiled-project"), "project/game.tiled-project");
        context = new TiledObjects.Context(MAP, files.resources, classes, map, List.of());
    }

    private MapObject read(String json) {
        return TiledObjects.read(new JSONObject(json), context);
    }

    // A tile object of 16 x 32 at (100, 200), its tile set written with this alignment (null: without the key)
    private MapObject aligned(String alignment) {
        JSONObject json = new JSONObject();
        if (alignment != null)
            json.put("objectalignment", alignment);
        TiledObjects.GidRange range = new TiledObjects.GidRange(1, new TileSet("set", MAP), 4,
                TiledObjects.EObjectAlignment.of(json, MAP));
        return TiledObjects.read(new JSONObject("{\"id\":1, \"gid\":1, \"x\":100, \"y\":200, \"width\":16,"
                + " \"height\":32, \"rotation\":90}"),
                new TiledObjects.Context(MAP, files.resources, context.classes, map, List.of(range)));
    }

    @Test
    void aTileObjectIsPlacedByTheAlignmentOfItsTileSet() {
        String[] alignments = {null, "unspecified", "topleft", "top", "topright", "left", "center", "right",
                "bottomleft", "bottom", "bottomright"};
        float[][] corners = {{100, 168}, {100, 168}, {100, 200}, {92, 200}, {84, 200}, {100, 184}, {92, 184}, {84, 184},
                {100, 168}, {92, 168}, {84, 168}};
        for (int i = 0; i < alignments.length; ++i) {
            MapObject object = aligned(alignments[i]);
            assertEquals(corners[i][0], object.x(), alignments[i]);
            assertEquals(corners[i][1], object.y(), alignments[i]);
            assertEquals(100f, object.pivotX(), alignments[i] + ": it turns around the point it is placed by");
            assertEquals(200f, object.pivotY(), alignments[i] + ": it turns around the point it is placed by");
        }
        assertThrows(ResourceException.class, () -> aligned("middle"));
    }

    // The alignment read from the file of an external tile set, not loaded yet
    @Test
    void theAlignmentOfAnExternalTileSetIsReadFromItsFile() {
        TileSet centered = files.resources.getResource(TileSet.class, "centered");
        TiledObjects.GidRange range = TiledObjects.GidRange.external(1, centered, files.resources);
        assertFalse(centered.isLoaded());
        assertEquals(TiledObjects.EObjectAlignment.CENTER, range.alignment);
        assertEquals(2, range.count);
    }

    @Test
    void tileObjectOfATemplate() {
        MapObject spawner = read("{\"id\":5, \"template\":\"../templates/spawner.tj\", \"x\":32, \"y\":48}");

        assertEquals(5, spawner.id());
        assertEquals("Spawner", spawner.name());
        assertEquals("Spawner", spawner.className());
        assertEquals(EMapObjectShape.TILE, spawner.shape());
        assertEquals(32f, spawner.x());
        assertEquals(32f, spawner.y(), "placed by its bottom left corner: the box from its top left one");
        assertEquals(16f, spawner.width());
        assertSame(files.resources.getResource(TileSet.class, "icons"), spawner.tileSet(), "the tile set of the template");
        assertEquals(1, spawner.tileId(), "gid 2 of a tile set of first gid 1");
        assertEquals(0, spawner.properties().getInt("Id", -1));

        List<?> dependencies = DataTypeTestAccess.dependencies(map);
        assertTrue(dependencies.contains(files.resources.getResource(TiledTemplate.class, "spawner")));
        assertTrue(dependencies.contains(files.resources.getResource(TileSet.class, "icons")));
    }

    // The tile set of a template: its alignment and its number of tiles read from its file
    @Test
    void theTileSetOfATemplatePlacesItsObjectAndRefusesAGidBeyondItsTiles() {
        MapObject centered = read("{\"id\":8, \"template\":\"../templates/centered.tj\", \"x\":32, \"y\":48}");
        assertEquals(24f, centered.x());
        assertEquals(40f, centered.y());
        assertEquals(32f, centered.pivotX());
        assertEquals(48f, centered.pivotY());

        ResourceException beyond = assertThrows(ResourceException.class,
                () -> read("{\"id\":9, \"template\":\"../bad/beyond.tj\", \"x\":0, \"y\":0}"));
        assertTrue(beyond.getMessage().contains("gid 3"), beyond.getMessage());
    }

    @Test
    void objectChangesItsTemplate() {
        MapObject spawner = read("{\"id\":6, \"template\":\"../templates/spawner.tj\", \"x\":0, \"y\":16,"
                + " \"name\":\"Second\", \"width\":32, \"height\":32,"
                + " \"properties\":[{\"name\":\"Id\", \"type\":\"int\", \"value\":2}]}");
        assertEquals("Second", spawner.name());
        assertEquals(-16f, spawner.y(), "its own size");
        assertEquals(32f, spawner.width());
        assertEquals(2, spawner.properties().getInt("Id", -1));
        assertEquals("Spawner", spawner.className(), "the class of the template");

        MapObject door = read("{\"id\":7, \"template\":\"../templates/doors/door.tj\", \"x\":8, \"y\":4}");
        assertEquals(EMapObjectShape.RECTANGLE, door.shape());
        assertEquals(8f, door.x());
        assertEquals(4f, door.y());
        assertEquals(32f, door.height());
    }

    @Test
    void classThenTemplateThenObject() {
        MapObject patch = read("{\"id\":8, \"template\":\"../templates/ground.tj\", \"x\":1, \"y\":2,"
                + " \"properties\":[{\"name\":\"Solid\", \"type\":\"bool\", \"value\":false}]}");

        assertEquals(EMapObjectShape.POINT, patch.shape());
        assertEquals("Ground", patch.properties().className());
        assertEquals("Stone", patch.properties().getString("Material", ""), "the class");
        assertEquals(0.7f, patch.properties().getFloat("Friction", 0), "the template over its class");
        assertFalse(patch.properties().getBool("Solid", true), "the object over its template");
    }

    @Test
    void textObjectAndMissingTemplate() {
        assertNull(read("{\"id\":9, \"x\":0, \"y\":0, \"text\":{\"text\":\"Hello\"}}"));
        assertEquals(1, context.textObjects);

        ResourceException missing = assertThrows(ResourceException.class,
                () -> read("{\"id\":10, \"template\":\"../templates/missing.tj\"}"));
        assertTrue(missing.getMessage().contains(MAP) && missing.getMessage().contains("templates/missing.tj"),
                missing.getMessage());
    }

    @Test
    void flipsOfTiledToTheOrientationsOfTheEngine() {
        assertEquals(0, TiledObjects.orientation(1));
        assertEquals(4, TiledObjects.orientation(TiledObjects.FLIP_HORIZONTAL | 1));
        assertEquals(8, TiledObjects.orientation(TiledObjects.FLIP_VERTICAL | 1));
        assertEquals(2, TiledObjects.orientation(TiledObjects.FLIP_HORIZONTAL | TiledObjects.FLIP_VERTICAL));
        assertEquals(1, TiledObjects.orientation(TiledObjects.FLIP_HORIZONTAL | TiledObjects.FLIP_DIAGONAL),
                "a quarter turn clockwise");
        assertEquals(3, TiledObjects.orientation(TiledObjects.FLIP_VERTICAL | TiledObjects.FLIP_DIAGONAL));
        assertEquals(7, TiledObjects.orientation(TiledObjects.FLIP_DIAGONAL));
        assertEquals(5, TiledObjects.orientation(TiledObjects.FLIP_HORIZONTAL | TiledObjects.FLIP_VERTICAL
                | TiledObjects.FLIP_DIAGONAL));
    }
}
