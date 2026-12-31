package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.ERouteShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptCall;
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

// The declarable route of the engine: its fields, refused at the line of the components, the object of the map over
// them, self.route, its state kept by self.saved, the callback onRoutePoint
@ExtendWith(BareEngineExtension.class)
class RouteDeclarationTest {
    private static final float EPSILON = 1e-4f;

    // The methods every test script has
    private static final String METHODS = "function S:reachedList() return self.reached or \"\" end\n"
            + "function S:onRoutePoint(i) self.reached = (self.reached or \"\") .. i end\n"
            + "function S:save() local r, d, p, w = self.route:state()\n"
            + "  self.saved.running = r self.saved.direction = d self.saved.progress = p\n"
            + "  self.saved.wait = w end\n"
            + "function S:halt() self.route:stop() return self.route:isRunning() end\n"
            + "function S:setMode(m) self.route:setMode(m) end\n"
            + "function S:read() return self.route:progress(), self.route:direction(), self.route:point(),\n"
            + "  self.route:speed() end\n";

    // The state put back in init (an entity of a map only: self.saved)
    private static final String RESTORE = "function S:init() if self.saved.progress ~= nil then\n"
            + "  self.route:restore(self.saved.running, self.saved.direction, self.saved.progress,\n"
            + "    self.saved.wait) end end\n";

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
    }

    private void write(String script, String components) throws IOException {
        write(script, components, "");
    }

    private void write(String script, String components, String more) throws IOException {
        Path file = folder.resolve("scripts/" + script + ".lua");
        Files.createDirectories(file.getParent());
        String source = "local S = {}\nS.components = { route = { " + components + " } }\n" + METHODS + more
                + "return S\n";
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    private void open() throws InterruptedException {
        fixture = new ScriptedWorldFixture(folder, registry -> { });
    }

    private static MapPropertyList objects(int... ids) {
        MapPropertyList.Builder list = MapPropertyList.builder();
        for (int id : ids)
            list.object(id);
        return list.build();
    }

    // A platform (1) of 32 x 16 pixels of the script given, on the points 2 (16, 32), 3 (112, 32), 4 (112, 0), at 16
    // pixels per unit
    private static TileMap map(String script, MapProperties more) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        map.setLayers(new Vector2i(8, 4), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).name("platform").rectangle(0, 0, 32, 16)
                        .properties(MapProperties.builder().string("LuaScript", script)
                                .list("Route", objects(2, 3, 4)).putAll(more).build()).build(),
                MapObject.builder(2).point(16, 32).build(),
                MapObject.builder(3).point(112, 32).build(),
                MapObject.builder(4).point(112, 0).build()))));
        return map;
    }

    private Entity platform(TileMap map) {
        fixture.world.spawnMap(fixture.world.instance(map), 0, 0);
        Entity platform = fixture.world.find("platform");
        assertNotNull(platform, fixture.errors());
        return platform;
    }

    private IScriptCall call(Entity entity, String function, int results) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    @Test
    void pointsOfTheScript() throws Exception {
        write("saw", "points = {0, 0, 10, 0}, speed = 5, shape = \"smooth\"");
        open();
        Entity saw = fixture.scripted("saw", 4, 4, 2, 2, MapProperties.EMPTY);
        RouteComponent route = saw.component(RouteComponent.class);
        assertNotNull(route, fixture.errors());
        assertEquals(5, route.route().pointX(0), EPSILON, "from the center of the entity");
        assertEquals(15, route.route().pointX(1), EPSILON);
        assertEquals(ERouteShape.SMOOTH, route.route().shape());
        assertEquals(2, route.route().vertexCount(), "two points are straight");
        fixture.world.update(1);
        assertEquals(9, saw.x(), EPSILON, "5 units in a second");
        IScriptCall read = call(saw, "read", 4);
        assertEquals(5, read.number(0), EPSILON);
        assertEquals(1, read.integer(1));
        assertEquals(1, read.integer(2), "the point from 1");
        assertEquals(5, read.number(3), EPSILON);
    }

    @Test
    void theRouteOfTheMapAndItsPropertiesOverTheScript() throws Exception {
        write("platform", "speed = 1, anchor = {0.5, 0}, wait = 2");
        open();
        Entity platform = platform(map("platform", MapProperties.builder().decimal("RouteSpeed", 4)
                .string("RouteMode", "once").build()));
        RouteComponent route = platform.component(RouteComponent.class);
        assertNotNull(route, fixture.errors());
        assertEquals(3, route.route().pointCount());
        assertEquals(4, route.follower().speed(), EPSILON, "the property of the object wins");
        assertEquals(2, route.follower().waitTime(), EPSILON, "the script where the object says nothing");
        assertEquals(ERouteMode.ONCE, route.follower().mode());
        assertEquals(0, platform.x(), EPSILON, "the middle of its top on the first point");
        assertEquals(2, platform.y(), EPSILON);
        fixture.world.update(1);
        assertEquals(4, platform.x(), EPSILON);
    }

    @Test
    void anotherPropertyAndItsPrefix() throws Exception {
        write("platform", "from = \"Path\"");
        open();
        Entity platform = platform(map("platform", MapProperties.builder().list("Path", objects(4, 2))
                .decimal("PathSpeed", 3).decimal("RouteSpeed", 9).build()));
        RouteComponent route = platform.component(RouteComponent.class);
        assertNotNull(route, fixture.errors());
        assertEquals(2, route.route().pointCount());
        assertEquals(7, route.route().pointX(0), EPSILON);
        assertEquals(3, route.follower().speed(), EPSILON, "the prefix is the property by default");
    }

    @Test
    void theCallbackAtEachPoint() throws Exception {
        write("saw", "points = {0, 0, 1, 0, 2, 0}, speed = 1");
        open();
        Entity saw = fixture.scripted("saw", 0, 0, 2, 2, MapProperties.EMPTY);
        for (int i = 0; i < 5; ++i)
            fixture.world.update(0.5f);
        assertEquals("23", call(saw, "reachedList", 1).string(0), "from 1: the second point, then the end");
    }

    @Test
    void theStateKeptBySaved() throws Exception {
        write("platform", "speed = 2", RESTORE);
        open();
        TileMap map = map("platform", MapProperties.EMPTY);
        Entity platform = platform(map);
        fixture.world.update(1);
        call(platform, "save", 0);
        assertFalse(call(platform, "halt", 1).bool(0));
        call(platform, "save", 0);
        EntityGroup group = platform.group();
        fixture.world.removeGroup(group);
        fixture.world.update(0.1f);

        Entity again = platform(map);
        RouteComponent route = again.component(RouteComponent.class);
        assertFalse(route.isRunning(), "stopped as it was saved");
        assertEquals(2, route.progress(), EPSILON);
        assertEquals(2, again.x(), EPSILON, "put at the state saved");
    }

    @Test
    void thePauseGoingOnKeptBySaved() throws Exception {
        write("platform", "speed = 2, wait = 3", RESTORE);
        open();
        TileMap map = map("platform", MapProperties.EMPTY);
        Entity platform = platform(map);
        RouteComponent route = platform.component(RouteComponent.class);
        while (!route.follower().isWaiting())
            fixture.world.update(0.25f);
        fixture.world.update(1);
        float left = route.waitLeft();
        assertTrue(left > 0 && left <= 2, "in the pause: " + left);
        call(platform, "save", 0);
        fixture.world.removeGroup(platform.group());
        fixture.world.update(0.1f);

        RouteComponent again = platform(map).component(RouteComponent.class);
        assertTrue(again.isRunning());
        assertEquals(left, again.waitLeft(), EPSILON);
    }

    @Test
    void theModeChangedByTheScript() throws Exception {
        write("saw", "points = {0, 0, 4, 0}, speed = 1");
        open();
        Entity saw = fixture.scripted("saw", 0, 0, 2, 2, MapProperties.EMPTY);
        IScriptCall loop = fixture.call(saw, "setMode").arg("loop");
        assertTrue(loop.invoke(), fixture.errors());
        assertEquals(ERouteMode.LOOP, saw.component(RouteComponent.class).follower().mode());
        IScriptCall bad = fixture.call(saw, "setMode").arg("bounce");
        assertFalse(bad.invoke());
        assertTrue(fixture.errors().contains("route:setMode: pingpong, loop or once, not bounce"), fixture.errors());
    }

    @Test
    void refusedAtTheLineOfComponents() throws Exception {
        write("both", "from = \"Route\", points = {0, 0, 1, 0}");
        write("speeds", "points = {0, 0, 1, 0}, speed = 1, duration = 2");
        write("mode", "points = {0, 0, 1, 0}, mode = \"bounce\"");
        write("anchor", "points = {0, 0, 1, 0}, anchor = {1}");
        write("start", "points = {0, 0, 1, 0}, start = 3");
        write("odd", "points = {0, 0, 1}");
        write("shape", "points = {0, 0, 1, 0}, shape = \"curvy\"");
        write("speed", "points = {0, 0, 1, 0}, speed = -1");
        write("none", "speed = 1");
        write("unknown", "points = {0, 0, 1, 0}, color = 2");
        open();
        String[][] cases = {
                {"both", "from or points: not both"},
                {"speeds", "speed or duration: not both"},
                {"mode", "mode: pingpong, loop or once, not bounce"},
                {"anchor", "anchor: 2 finite numbers"},
                {"start", "start: a point from 1 to 2, not 3"},
                {"odd", "points: pairs of numbers"},
                {"shape", "shape: linear or smooth, not curvy"},
                {"speed", "The speed of a route follower is from 0"},
                {"none", "no route: the entity has no object of a map"},
                {"unknown", "color"}};
        for (String[] each : cases) {
            Entity entity = fixture.scripted(each[0], 0, 0, 1, 1, MapProperties.EMPTY);
            ScriptComponent script = entity.component(ScriptComponent.class);
            assertTrue(script.isDisabled(), each[0] + ": " + fixture.errors());
            assertTrue(script.failure().startsWith("scripts/" + each[0] + ".lua:2: components.route"),
                    script.failure());
            assertTrue(script.failure().contains(each[1]), script.failure());
        }
    }

    @Test
    void theRouteStaysThroughAReload() throws Exception {
        write("saw", "points = {0, 0, 10, 0}, speed = 1");
        open();
        Entity saw = fixture.scripted("saw", 0, 0, 2, 2, MapProperties.EMPTY);
        RouteComponent route = saw.component(RouteComponent.class);
        fixture.world.update(1);
        write("saw", "points = {0, 0, 10, 0}, speed = 1", "function S:fresh() return 1 end\n");
        fixture.reload("saw");
        fixture.world.update(1);
        assertSame(route, saw.component(RouteComponent.class), "the same components: kept");
        assertEquals(2, route.progress(), EPSILON);
        assertEquals(1, call(saw, "fresh", 1).integer(0));
    }

    // Made again by a reload that changes it, the platform goes on from where it is, at the new speed
    @Test
    void theRouteOfTheMapGoesOnWhenAReloadChangesIt() throws Exception {
        write("platform", "speed = 2, wait = 1");
        open();
        Entity platform = platform(map("platform", MapProperties.EMPTY));
        RouteComponent first = platform.component(RouteComponent.class);
        fixture.world.update(1);
        first.setMode(ERouteMode.ONCE);
        write("platform", "speed = 3, wait = 1");
        fixture.reload("platform");
        fixture.world.update(0);
        fixture.world.update(1);

        RouteComponent route = platform.component(RouteComponent.class);
        assertNotSame(first, route);
        assertEquals(5, route.progress(), EPSILON, "2 units, then 3");
        assertEquals(ERouteMode.ONCE, route.follower().mode());

        route.stop();
        write("platform", "speed = 3, wait = 2");
        fixture.reload("platform");
        fixture.world.update(0);
        fixture.world.update(1);
        assertNotSame(route, platform.component(RouteComponent.class));
        assertFalse(platform.component(RouteComponent.class).isRunning(), "stopped by the script");
        assertEquals(5, platform.component(RouteComponent.class).progress(), EPSILON);

        // What the new version says of its start wins
        write("platform", "speed = 3, wait = 2, autoStart = true");
        fixture.reload("platform");
        fixture.world.update(0);
        assertTrue(platform.component(RouteComponent.class).isRunning());
        assertEquals(5, platform.component(RouteComponent.class).progress(), EPSILON);
        write("platform", "speed = 3, wait = 2, start = 2");
        fixture.reload("platform");
        fixture.world.update(0);
        assertEquals(6, platform.component(RouteComponent.class).progress(), EPSILON, "the second point");
    }
}
