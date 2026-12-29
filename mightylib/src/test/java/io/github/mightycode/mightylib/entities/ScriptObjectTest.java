package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The geometry of the objects of a map read by a script: self.object, self:objectOf, self:objectsOf, at 16 pixels per
// unit, the map spawned at an offset of (10, 20) units
@ExtendWith(BareEngineExtension.class)
class ScriptObjectTest {
    private static final double EPSILON = 1e-4;

    private static final String GEO = "local Geo = {}\n"
            + "function Geo:own() local o = self.object\n"
            + "  return o.id, o.name, o.class, o.shape, o.x, o.y, o.width, o.height, o.rotation, #o.points end\n"
            + "function Geo:point(name, i) local o = self:objectOf(name)\n"
            + "  return o.points[i].x, o.points[i].y, o.localPoints[i].x, o.localPoints[i].y end\n"
            + "function Geo:ownPoint(i) local p = self.object.points[i] return p.x, p.y end\n"
            + "function Geo:shapeOf(name) local o = self:objectOf(name) if o == nil then return \"none\" end\n"
            + "  return o.shape end\n"
            + "function Geo:ids(name) local list = self:objectsOf(name)\n"
            + "  return #list, list[1] and list[1].id or 0, list[2] and list[2].id or 0 end\n"
            + "function Geo:propOf(name, key) return self:objectOf(name).props[key] end\n"
            + "function Geo:same() return self.object == self.object end\n"
            + "function Geo:none() return self.object == nil end\n"
            + "function Geo:writeObject() self.object.x = 3 end\n"
            + "function Geo:writePoint() self.object.points[1].x = 3 end\n"
            + "function Geo:setObject() self.object = {} end\n"
            + "return Geo\n";

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
    }

    private void write(String script, String source) throws IOException {
        Path file = folder.resolve("scripts/" + script + ".lua");
        Files.createDirectories(file.getParent());
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    private static MapPropertyList objects(int... ids) {
        MapPropertyList.Builder list = MapPropertyList.builder();
        for (int id : ids)
            list.object(id);
        return list.build();
    }

    // The entity of the script (1, a rectangle turned by 30 degrees), a point (2), a polyline turned by 90 degrees (3),
    // a box with props (5), an entity of another script (6)
    private Entity spawn() throws Exception {
        write("geo", GEO);
        write("other", "local Other = {}\nreturn Other\n");
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        TileMap map = new TileMap("room", "room.tmj");
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        map.setLayers(new Vector2i(8, 8), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).name("geo").className("Thing").rectangle(16, 32, 32, 16).rotation(30)
                        .properties(MapProperties.builder().string("LuaScript", "geo").object("Target", 3)
                                .list("Points", objects(2, 6, 99)).object("Box", 5).object("Lost", 42)
                                .integer("Value", 7).build()).build(),
                MapObject.builder(2).point(48, 16).build(),
                MapObject.builder(3).polyline(16, 16, new float[]{0, 0, 32, 0}).rotation(90).build(),
                MapObject.builder(5).rectangle(0, 0, 16, 16)
                        .properties(MapProperties.builder().string("Kind", "crate").integer("Weight", 3).build())
                        .build(),
                MapObject.builder(6).rectangle(64, 0, 16, 16)
                        .properties(MapProperties.builder().string("LuaScript", "other").build()).build()))));
        fixture.world.spawnMap(fixture.world.instance(map), 10, 20);
        Entity geo = fixture.world.find("geo");
        assertNotNull(geo, fixture.errors());
        return geo;
    }

    private IScriptCall invoke(Entity entity, String function, int results, Object... arguments) {
        IScriptCall call = fixture.call(entity, function);
        for (Object argument : arguments) {
            if (argument instanceof String)
                call.arg((String) argument);
            else
                call.arg((long) (Integer) argument);
        }
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    @Test
    void theObjectOfTheEntity() throws Exception {
        Entity geo = spawn();
        IScriptCall own = invoke(geo, "own", 10);
        assertEquals(1, own.integer(0));
        assertEquals("geo", own.string(1));
        assertEquals("Thing", own.string(2));
        assertEquals("rectangle", own.string(3));
        assertEquals(11, own.number(4), EPSILON, "units of the world");
        assertEquals(22, own.number(5), EPSILON);
        assertEquals(2, own.number(6), EPSILON);
        assertEquals(1, own.number(7), EPSILON);
        assertEquals(30, own.number(8), EPSILON);
        assertEquals(4, own.integer(9), "the four corners of a box");

        // The corner on the right of the top, turned by 30 degrees around the top left corner
        IScriptCall corner = invoke(geo, "ownPoint", 2, 2);
        assertEquals(11 + 2 * Math.cos(Math.toRadians(30)), corner.number(0), EPSILON);
        assertEquals(22 + 2 * Math.sin(Math.toRadians(30)), corner.number(1), EPSILON);
        assertTrue(invoke(geo, "same", 1).bool(0), "made once");
    }

    @Test
    void anObjectAPropertyPointsAt() throws Exception {
        Entity geo = spawn();
        assertEquals("polyline", invoke(geo, "shapeOf", 1, "Target").string(0));
        IScriptCall second = invoke(geo, "point", 4, "Target", 2);
        assertEquals(11, second.number(0), EPSILON, "turned around its first point");
        assertEquals(23, second.number(1), EPSILON);
        assertEquals(2, second.number(2), EPSILON, "relative to its corner, as in the file");
        assertEquals(0, second.number(3), EPSILON);

        assertEquals("crate", invoke(geo, "propOf", 1, "Box", "Kind").string(0), "the props of a plain object");
        assertEquals(3, invoke(geo, "propOf", 1, "Box", "Weight").integer(0));
        assertEquals("none", invoke(geo, "shapeOf", 1, "Lost").string(0), "no such object");
        assertEquals("none", invoke(geo, "shapeOf", 1, "Value").string(0), "not an object");
        assertEquals("none", invoke(geo, "shapeOf", 1, "Missing").string(0), "no such property");
        assertEquals("none", invoke(geo, "shapeOf", 1, "Points").string(0), "a list is read by objectsOf");
    }

    @Test
    void theObjectsOfAList() throws Exception {
        Entity geo = spawn();
        IScriptCall ids = invoke(geo, "ids", 3, "Points");
        assertEquals(2, ids.integer(0), "the missing object left out");
        assertEquals(2, ids.integer(1), "a point, plain data of the map");
        assertEquals(6, ids.integer(2), "an entity");
        IScriptCall single = invoke(geo, "ids", 3, "Target");
        assertEquals(1, single.integer(0), "an object property is a list of one");
        assertEquals(0, invoke(geo, "ids", 3, "Missing").integer(0));
    }

    @Test
    void anEntityOfTheCodeHasNoObject() throws Exception {
        spawn();
        Entity free = fixture.scripted("geo", 0, 0, 1, 1, MapProperties.EMPTY);
        assertTrue(invoke(free, "none", 1).bool(0));
        assertEquals("none", invoke(free, "shapeOf", 1, "Target").string(0));
        assertEquals(0, invoke(free, "ids", 3, "Points").integer(0));
    }

    @Test
    void readOnlyAndKept() throws Exception {
        Entity geo = spawn();
        for (String write : new String[]{"writeObject", "writePoint", "setObject"}) {
            assertFalse(fixture.call(geo, write).invoke(), write);
            List<String> errors = fixture.messages(ELogLevel.ERROR);
            String last = errors.get(errors.size() - 1);
            assertTrue(last.contains("read-only") || last.contains("'object' is a field of the entities"), last);
        }
    }

    @Test
    void aScriptCannotNameTheKeysOfTheEngine() throws Exception {
        String[] keys = {"object", "objectOf", "objectsOf"};
        for (String key : keys)
            write("bad_" + key, "local Bad = {}\nBad." + key + " = 1\nreturn Bad\n");
        spawn();
        for (String key : keys) {
            Entity bad = fixture.scripted("bad_" + key, 0, 0, 1, 1, MapProperties.EMPTY);
            ScriptComponent script = bad.component(ScriptComponent.class);
            assertTrue(script.isDisabled(), key + ": " + fixture.errors());
            assertTrue(script.failure().contains("'" + key + "'"), script.failure());
        }
    }

    @Test
    void theObjectStaysThroughAReload() throws Exception {
        Entity geo = spawn();
        invoke(geo, "own", 10);
        write("geo", GEO.replace("return Geo\n", "function Geo:fresh() return self.object.id end\nreturn Geo\n"));
        fixture.reload("geo");
        fixture.world.update(0.1f);
        assertEquals(1, invoke(geo, "fresh", 1).integer(0));
        assertTrue(invoke(geo, "same", 1).bool(0));
    }
}
