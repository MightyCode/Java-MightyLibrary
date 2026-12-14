package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapResourceProperties;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The properties of the objects that name a resource (EngineRegistry.mapResources): dependencies of their map
@ExtendWith(BareEngineExtension.class)
class TiledResourcePropertiesTest {
    private static final String MAP = "maps/room.tmj";
    private TiledTestResources files;
    private TileMap map;
    private TiledObjects.Context context;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        files = new TiledTestResources(List.of(new ScriptDataLoader(() -> new NoScriptService("tests"))));
        files.resources.setMapResourceProperties(MapResourceProperties.builder()
                .add("LuaScript", ScriptData.class).build());
        map = new TileMap("room", MAP);
        context = new TiledObjects.Context(MAP, files.resources, TiledClasses.NONE, map, List.of());
    }

    private MapObject read(String properties) {
        return TiledObjects.read(new JSONObject("{\"id\":1, \"x\":0, \"y\":0, \"width\":16, \"height\":16,"
                + " \"properties\":" + properties + "}"), context);
    }

    private ScriptData script(String name) {
        return files.resources.getResource(ScriptData.class, name);
    }

    @Test
    void theScriptOfAnObjectIsADependencyOfItsMap() {
        MapObject lever = read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/dependency\"}]");
        assertEquals("test/dependency", lever.properties().getString("LuaScript", ""));
        assertNotNull(script("test/dependency"));
        assertTrue(DataTypeTestAccess.dependencies(map).contains(script("test/dependency")));
        assertFalse(DataTypeTestAccess.dependencies(map).contains(script("test/other")));
    }

    @Test
    void anEmptyAnUnknownOrAnotherTypeIsLeftOut() {
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"\"}]");
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/absent\"}]");
        read("[{\"name\":\"LuaScript\", \"type\":\"int\", \"value\":3}]");
        read("[{\"name\":\"luascript\", \"type\":\"string\", \"value\":\"test/other\"}]");
        assertTrue(DataTypeTestAccess.dependencies(map).isEmpty(), DataTypeTestAccess.dependencies(map).toString());
    }

    @Test
    void withoutRegisteredPropertyNothingIsADependency() {
        files.resources.setMapResourceProperties(MapResourceProperties.NONE);
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/dependency\"}]");
        assertTrue(DataTypeTestAccess.dependencies(map).isEmpty());
    }

    @Test
    void readAgainTheNewScriptIsADependency() {
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/dependency\"}]");
        // The map read again (a reload): the objects declare their scripts again
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/dependency\"}]");
        read("[{\"name\":\"LuaScript\", \"type\":\"string\", \"value\":\"test/other\"}]");
        List<?> dependencies = DataTypeTestAccess.dependencies(map);
        assertEquals(2, dependencies.size(), dependencies.toString());
        assertTrue(dependencies.contains(script("test/other")));
    }
}
