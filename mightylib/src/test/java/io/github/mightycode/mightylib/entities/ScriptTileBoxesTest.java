package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The collision boxes of a tile given to an entity: body = { tile = n } and occluder = { tile = n } of a script, the
// object given to the function components, and the occluder objects of a map (MapOccluderFactory). 16 pixels per unit,
// tiles of 16 x 32: tile 0 without box, tile 1 with two boxes 7 pixels wide on its left, tile 2 with one
@ExtendWith(BareEngineExtension.class)
class ScriptTileBoxesTest {
    private static final float TICK = 1 / 60f;
    private static final float EPSILON = 1e-4f;
    private static final String DOOR = "local Door = {}\n"
            + "function Door.components(props, object)\n"
            + "  local tile = props.Closed or object.tile\n"
            + "  return { body = { role = \"kinematic\", tile = tile }, occluder = { tile = tile } }\n"
            + "end\n"
            + "function Door:solid(solid) self.body:setSolid(solid) self.occluder:setEnabled(solid) end\n"
            + "function Door:box() return self.body:box() end\n"
            + "function Door:fits() return self.body:fits() end\n"
            + "function Door:category(name, on) self.body:setCategory(name, on) self.body:setMask(name, on) end\n"
            + "function Door:tileOf() return self.object.tile end\n"
            + "return Door\n";

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;
    private EntityWorld world;
    private final ArcadeWorld2D physics = new ArcadeWorld2D().setPixelsPerUnit(16);
    private final TileSet tileSet = new TileSet("door", "door.tsj");

    @BeforeEach
    void setUp() throws Exception {
        tileSet.setTileSize(new TextureData("door", "door.png"), new Vector2i(16, 32));
        tileSet.setTilesNumberAxis(4, 1);
        tileSet.setTile(1, MapProperties.EMPTY, List.of(box(0, 0, 7, 7), box(0, 14, 7, 18),
                TileShape.box(EMapObjectShape.POINT, 3, 3, 0, 0, "point", MapProperties.EMPTY)));
        tileSet.setTile(2, MapProperties.EMPTY, List.of(
                TileShape.box(EMapObjectShape.ELLIPSE, 4, 8, 8, 16, "round", MapProperties.EMPTY)));
        write("door", DOOR);
    }

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
    }

    private static TileShape box(float x, float y, float width, float height) {
        return TileShape.box(EMapObjectShape.RECTANGLE, x, y, width, height, "", MapProperties.EMPTY);
    }

    private void write(String script, String source) throws IOException {
        Path file = folder.resolve("scripts/" + script + ".lua");
        Files.createDirectories(file.getParent());
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    private void writeComponents(String script, String table) throws IOException {
        write(script, "local S = {}\nS.components = " + table + "\nreturn S\n");
    }

    private MapObject.Builder tileObject(int id, int tile, int orientation) {
        return MapObject.builder(id).tile(32, 48, 16, 32, tileSet, tile, orientation);
    }

    private static MapProperties script(String name) {
        return MapProperties.builder().string("LuaScript", name).build();
    }

    // The map spawned at (10, 0) units: the corner of a tile object is at (12, 3)
    private Entity spawn(MapObject object) throws InterruptedException {
        if (fixture == null) {
            fixture = new ScriptedWorldFixture(folder, registry -> { });
            world = fixture.world;
            world.setFactories(EntityFactories.builder().add("Occluder", new MapOccluderFactory()).build());
            physics.setCollisionCategories(fixture.registrations.collisionCategories());
            world.setPhysics(physics);
        }
        TileMap map = new TileMap("room", "room.tmj");
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        map.setLayers(new Vector2i(8, 8), List.of(new ObjectLayer(new MapLayer.Attributes().id(1), List.of(object))));
        world.spawnMap(world.instance(map), 10, 0);
        Entity entity = world.find(new EntityId("room", object.id()));
        assertNotNull(entity, fixture.errors());
        return entity;
    }

    private IScriptCall invoke(Entity entity, String function, int results, Object... arguments) {
        IScriptCall call = fixture.call(entity, function);
        for (Object argument : arguments) {
            if (argument instanceof Boolean)
                call.arg((Boolean) argument);
            else
                call.arg((String) argument);
        }
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    private static void assertBox(float x, float y, float width, float height, ArcadeBody body) {
        assertEquals(x, body.x(), EPSILON);
        assertEquals(y, body.y(), EPSILON);
        assertEquals(width, body.width(), EPSILON);
        assertEquals(height, body.height(), EPSILON);
    }

    private static void assertRectangle(float x, float y, float width, float height, Occluder2D occluder) {
        Vector2f center = new Vector2f();
        occluder.getAnchor().position(occluder, center);
        assertEquals(width, occluder.getWidth(), EPSILON);
        assertEquals(height, occluder.getHeight(), EPSILON);
        assertEquals(x + width / 2, center.x, EPSILON);
        assertEquals(y + height / 2, center.y, EPSILON);
    }

    private boolean warned(String text) {
        return fixture.messages(ELogLevel.WARNING).stream().anyMatch(line -> line.contains(text));
    }

    @Test
    void aDoorSolidAndOpaqueWhereItsClosedTileIsDrawn() throws Exception {
        // Placed open (tile 0), the tile given by a property
        Entity door = spawn(tileObject(1, 0, 0).properties(MapProperties.builder().string("LuaScript", "door")
                .integer("Closed", 1).build()).build());
        ArcadeBodyComponent body = door.component(ArcadeBodyComponent.class);
        assertNotNull(body, fixture.errors());
        assertBox(12, 3, 7 / 16f, 7 / 16f, body.body());
        assertEquals(1, body.parts().size(), "the point left out");
        assertBox(12, 3 + 14 / 16f, 7 / 16f, 18 / 16f, body.parts().get(0));
        assertTrue(body.parts().get(0).isInWorld());
        assertSame(door, body.parts().get(0).userData());
        assertEquals(1f, door.width(), "the entity keeps its box");
        assertEquals(2f, door.height());

        Occluder2DComponent occluder = door.component(Occluder2DComponent.class);
        assertEquals(2, occluder.boxCount());
        assertRectangle(12, 3, 7 / 16f, 7 / 16f, occluder.occluder(0));
        assertRectangle(12, 3 + 14 / 16f, 7 / 16f, 18 / 16f, occluder.occluder(1));

        // An actor goes between the boxes, not through them
        ArcadeBody small = physics.createActor(11, 3 + 7 / 16f, 7 / 16f, 7 / 16f).setVelocityX(6);
        ArcadeBody low = physics.createActor(11, 4, 7 / 16f, 7 / 16f).setVelocityX(6);
        for (int i = 0; i < 30; ++i)
            physics.step(TICK);
        assertEquals(14, small.x(), 0.1f);
        assertEquals(12 - 7 / 16f, low.x(), EPSILON);

        invoke(door, "solid", 0, false);
        assertEquals(2, physics.bodies().size(), "every box out");
        assertFalse(occluder.occluder(1).isEnabled());
        IScriptCall box = invoke(door, "box", 4);
        assertEquals(12, box.number(0), EPSILON);
        assertEquals(3, box.number(1), EPSILON);
        assertEquals(7 / 16f, box.number(2), EPSILON, "around both, where they come back");
        assertEquals(2, box.number(3), EPSILON);
        door.setPosition(20, 3);
        assertEquals(20, invoke(door, "box", 4).number(0), EPSILON);
        invoke(door, "solid", 0, true);
        assertBox(20, 3 + 14 / 16f, 7 / 16f, 18 / 16f, body.parts().get(0));

        assertTrue(world.remove(door));
        assertEquals(2, physics.bodies().size(), "no box left without the entity");
    }

    @Test
    void theBoxesMoveFitAndFilterTogether() throws Exception {
        Entity door = spawn(tileObject(1, 1, 0).properties(script("door")).build());
        assertEquals(1, invoke(door, "tileOf", 1).integer(0));
        ArcadeBodyComponent body = door.component(ArcadeBodyComponent.class);
        assertNotNull(body, fixture.errors());
        ArcadeBody part = body.parts().get(0);
        body.body().setVelocity(6, 0);
        for (int i = 0; i < 10; ++i)
            physics.step(TICK);
        world.update(TICK);
        assertEquals(13, door.x(), EPSILON);
        assertEquals(13, part.x(), EPSILON);

        invoke(door, "category", 0, "actor", true);
        assertEquals(body.body().categories(), part.categories());
        assertEquals(body.body().mask(), part.mask());
        assertTrue(part.inCategories(physics.collisionCategories().bit("actor")));

        assertTrue(invoke(door, "fits", 1).bool(0));
        physics.setGrid(new ArrayArcadeGrid(32, 8, 16)
                .fill(13, 4, 1, 1, EArcadeCell.SOLID));
        assertFalse(invoke(door, "fits", 1).bool(0), "its low box only is in the cell");
        invoke(door, "solid", 0, false);
        assertFalse(invoke(door, "fits", 1).bool(0));
        door.setPosition(15, 3);
        assertTrue(invoke(door, "fits", 1).bool(0));
    }

    @Test
    void flippedLikeItsObjectAndWholeWithoutBox() throws Exception {
        // Flipped both ways (flip 3 * 4)
        Entity flipped = spawn(tileObject(1, 1, 12).properties(script("door")).build());
        ArcadeBodyComponent body = flipped.component(ArcadeBodyComponent.class);
        assertNotNull(body, fixture.errors());
        assertBox(12 + 9 / 16f, 3 + 25 / 16f, 7 / 16f, 7 / 16f, body.body());
        assertBox(12 + 9 / 16f, 3, 7 / 16f, 18 / 16f, body.parts().get(0));
        world.clear();

        Entity plain = spawn(tileObject(2, 0, 0).properties(script("door")).build());
        assertBox(12, 3, 1, 2, plain.component(ArcadeBodyComponent.class).body());
        assertRectangle(12, 3, 1, 2, plain.component(Occluder2DComponent.class).occluder());
        world.clear();

        assertFalse(warned("not a rectangle"));
        Entity round = spawn(tileObject(3, 2, 0).rotation(90).properties(script("door")).build());
        assertBox(12 + 4 / 16f, 3.5f, 0.5f, 1, round.component(ArcadeBodyComponent.class).body());
        assertTrue(warned("the zone round (ELLIPSE) of the tile 2 of door is not a rectangle"));
        assertTrue(warned("its tile object is rotated, its boxes are not"));
    }

    @Test
    void refusedAtTheLineOfComponents() throws Exception {
        writeComponents("actor", "{ body = { tile = 1 } }");
        writeComponents("single", "{ body = { tile = 2 } }");
        writeComponents("both", "{ body = { tile = 1, box = { 0, 0, 1, 1 } } }");
        writeComponents("bothsizes", "{ occluder = { tile = 1, size = { 1, 1 } } }");
        writeComponents("far", "{ occluder = { tile = 4 } }");
        Entity actor = spawn(tileObject(1, 1, 0).properties(script("actor")).build());
        fixture.assertDisabled(actor, "scripts/actor.lua:2: components.body: tile: 2 boxes on the tile 1, an actor "
                + "has one: role = \"kinematic\" for several");
        assertEquals(0, physics.bodies().size());
        world.clear();
        assertNotNull(spawn(tileObject(2, 1, 0).properties(script("single")).build())
                .component(ArcadeBodyComponent.class), fixture.errors());
        world.clear();
        fixture.assertDisabled(spawn(tileObject(3, 1, 0).properties(script("both")).build()),
                "scripts/both.lua:2: components.body: tile: the boxes of a tile or box, not both");
        world.clear();
        fixture.assertDisabled(spawn(tileObject(4, 1, 0).properties(script("bothsizes")).build()),
                "scripts/bothsizes.lua:2: components.occluder: tile: the boxes of a tile, or offset and size, not both");
        world.clear();
        fixture.assertDisabled(spawn(tileObject(5, 1, 0).properties(script("far")).build()),
                "scripts/far.lua:2: components.occluder: tile: 0 to 3 in the tile set door, got 4");
        world.clear();
        fixture.assertDisabled(spawn(MapObject.builder(6).rectangle(0, 0, 16, 16).properties(script("far")).build()),
                "scripts/far.lua:2: components.occluder: tile: only an entity of a tile object of a map has a tile "
                        + "set");
    }

    @Test
    void theOccluderObjectsOfAMap() throws Exception {
        Entity wall = spawn(MapObject.builder(1).className("Occluder").name("wall").rectangle(32, 48, 32, 16)
                .properties(MapProperties.builder().bool("Enabled", false).build()).build());
        Occluder2DComponent occluder = wall.component(Occluder2DComponent.class);
        assertRectangle(12, 3, 2, 1, occluder.occluder());
        assertFalse(occluder.isEnabled());
        assertTrue(fixture.messages(ELogLevel.WARNING).isEmpty(), "nothing to say of it");
        world.clear();

        // A quarter turn around its top left corner: on its left, standing
        Entity turned = spawn(MapObject.builder(2).className("Occluder").rectangle(32, 48, 32, 16).rotation(90)
                .build());
        occluder = turned.component(Occluder2DComponent.class);
        assertEquals((float) Math.PI / 2, occluder.rotation(), EPSILON);
        Vector2f center = new Vector2f();
        occluder.occluder().getAnchor().position(occluder.occluder(), center);
        assertEquals(11.5f, center.x, EPSILON);
        assertEquals(4f, center.y, EPSILON);
        world.clear();

        Entity tile = spawn(tileObject(3, 1, 0).className("Occluder").build());
        occluder = tile.component(Occluder2DComponent.class);
        assertEquals(2, occluder.boxCount());
        assertRectangle(12, 3 + 14 / 16f, 7 / 16f, 18 / 16f, occluder.occluder(1));
        world.clear();

        spawn(MapObject.builder(4).className("Occluder").ellipse(0, 0, 16, 16).properties(MapProperties.builder()
                .string("Enabled", "no").integer("Depth", 3).build()).build());
        assertTrue(warned("Occluder object 4: not a rectangle (ELLIPSE), its box is used"));
        assertTrue(warned("Occluder object 4: Enabled is not a boolean, true kept"));
        assertTrue(warned("Occluder object 4: unknown property Depth, ignored"));
        world.clear();
        spawn(MapObject.builder(5).className("Occluder").point(0, 0).build());
        assertTrue(warned("Occluder object 5: a point stops no light"));
    }
}
