package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.ERouteShape;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The routes of the objects of a map built in Java, at 16 pixels per unit, spawned at an offset of (100, 50) units
@ExtendWith(BareEngineExtension.class)
class MapRoutesTest {
    private static final float EPSILON = 1e-4f;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private List<String> warnings() {
        List<String> found = new ArrayList<>();
        for (LogEntry entry : logs) {
            if (entry.level() == ELogLevel.WARNING)
                found.add(entry.message());
        }
        return found;
    }

    private static MapPropertyList objects(int... ids) {
        MapPropertyList.Builder list = MapPropertyList.builder();
        for (int id : ids)
            list.object(id);
        return list.build();
    }

    // The platform (1) holds its properties; the points 5, 6 (a pause), 7 (a speed), a box 8, a polyline 9 turned by
    // 90 degrees, a polygon 10, a rectangle 11, a polyline 12 turned by 90 degrees whose first point is not its origin
    private static TileMap map(MapProperties platform) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        List<MapObject> objects = List.of(
                MapObject.builder(1).className("Platform").rectangle(0, 0, 32, 8).properties(platform).build(),
                MapObject.builder(5).point(16, 32).build(),
                MapObject.builder(6).point(48, 32)
                        .properties(MapProperties.builder().decimal("Wait", 1.5).build()).build(),
                MapObject.builder(7).point(48, 0).properties(MapProperties.builder().integer("Speed", 4).build())
                        .build(),
                MapObject.builder(8).rectangle(0, 0, 32, 16).build(),
                MapObject.builder(9).polyline(16, 16, new float[]{0, 0, 32, 0}).rotation(90).build(),
                MapObject.builder(10).polygon(0, 0, new float[]{0, 0, 32, 0, 32, 32}).build(),
                MapObject.builder(11).rectangle(0, 0, 16, 16).build(),
                MapObject.builder(12).polyline(16, 16, new float[]{-16, 0, 16, 0}).rotation(90).build());
        map.setLayers(new Vector2i(4, 4), List.of(new ObjectLayer(new MapLayer.Attributes(), objects)));
        return map;
    }

    private static Entity spawn(MapProperties platform) {
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Platform", (object, context) -> context.place(new Entity("platform"))).build());
        world.spawnMap(world.instance(map(platform)), 100, 50);
        return world.find("platform");
    }

    @Test
    void aListOfObjectsInItsOrder() {
        Route route = MapRoutes.read(spawn(MapProperties.builder().list("Route", objects(5, 6, 7)).build()), "Route");
        assertNotNull(route);
        assertEquals(3, route.pointCount());
        assertFalse(route.isClosed());
        assertEquals(101, route.pointX(0), EPSILON);
        assertEquals(52, route.pointY(0), EPSILON);
        assertEquals(103, route.pointX(1), EPSILON);
        assertEquals(103, route.pointX(2), EPSILON);
        assertEquals(50, route.pointY(2), EPSILON);
        assertEquals(1.5f, route.pointWait(1), EPSILON, "Wait of the point");
        assertEquals(4, route.pointSpeed(2), EPSILON, "Speed of the point");
        assertTrue(Float.isNaN(route.pointWait(0)));
        assertTrue(warnings().isEmpty(), warnings().toString());
    }

    @Test
    void anObjectOfAnotherShapeAtTheCenterOfItsBox() {
        Route route = MapRoutes.read(spawn(MapProperties.builder().list("Route", objects(8, 5)).build()), "Route");
        assertNotNull(route);
        assertEquals(101, route.pointX(0), EPSILON);
        assertEquals(50.5f, route.pointY(0), EPSILON);
    }

    @Test
    void aPolylineTurnedIsAnOpenRoute() {
        Route route = MapRoutes.read(spawn(MapProperties.builder().object("Route", 9).build()), "Route");
        assertNotNull(route);
        assertFalse(route.isClosed());
        assertEquals(101, route.pointX(0), EPSILON);
        assertEquals(51, route.pointY(0), EPSILON);
        assertEquals(101, route.pointX(1), EPSILON, "turned by 90 degrees around its first point");
        assertEquals(53, route.pointY(1), EPSILON);
    }

    @Test
    void aPolylineTurnsAroundItsOriginNotItsFirstPoint() {
        Route route = MapRoutes.read(spawn(MapProperties.builder().object("Route", 12).build()), "Route");
        assertNotNull(route);
        assertEquals(101, route.pointX(0), EPSILON, "a unit left of the origin, turned above it");
        assertEquals(50, route.pointY(0), EPSILON);
        assertEquals(101, route.pointX(1), EPSILON, "a unit right of the origin, turned below it");
        assertEquals(52, route.pointY(1), EPSILON);
    }

    @Test
    void aPolygonIsAClosedRoute() {
        Route route = MapRoutes.read(spawn(MapProperties.builder().object("Route", 10)
                .string("RouteShape", "smooth").build()), "Route");
        assertNotNull(route);
        assertTrue(route.isClosed());
        assertEquals(ERouteShape.SMOOTH, route.shape());
        assertEquals(3, route.pointCount());
    }

    @Test
    void readByAFactory() {
        List<Route> read = new ArrayList<>();
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Platform", (object, context) -> {
                    read.add(MapRoutes.read(context, "Path"));
                    return context.place(new Entity("platform"));
                }).build());
        world.spawnMap(world.instance(map(MapProperties.builder().list("Path", objects(5, 7)).build())), 0, 0);
        assertEquals(1, read.size());
        assertEquals(2, read.get(0).pointCount());
        assertEquals(3, read.get(0).pointX(1), EPSILON);
    }

    @Test
    void noRouteWithoutTheProperty() {
        assertNull(MapRoutes.read(spawn(MapProperties.EMPTY), "Route"));
        assertNull(MapRoutes.read(new Entity("free"), "Route"), "an entity of the code");
        assertTrue(warnings().isEmpty());
    }

    @Test
    void routesNotValidReported() {
        assertNull(MapRoutes.read(spawn(MapProperties.builder().list("Route", objects(5, 99)).build()), "Route"));
        assertEquals(2, warnings().size(), "the missing object, then a single point: " + warnings());
        assertTrue(warnings().get(0).contains("room") && warnings().get(0).contains("object 1"), warnings().get(0));
        logs.clear();
        assertNull(MapRoutes.read(spawn(MapProperties.builder().object("Route", 11).build()), "Route"));
        assertEquals(1, warnings().size(), "a rectangle is not a route");
        logs.clear();
        assertNull(MapRoutes.read(spawn(MapProperties.builder().object("Route", 42).build()), "Route"));
        assertEquals(1, warnings().size(), "no such object");
        logs.clear();
        assertNull(MapRoutes.read(spawn(MapProperties.builder().integer("Route", 3).build()), "Route"));
        assertEquals(1, warnings().size(), "neither an object nor a list");
        logs.clear();
        Route route = MapRoutes.read(spawn(MapProperties.builder().list("Route", objects(5, 7))
                .string("RouteShape", "curvy").build()), "Route");
        assertEquals(ERouteShape.LINEAR, route.shape());
        assertEquals(1, warnings().size(), "a shape not known");
    }

    @Test
    void pointValuesNotValidReported() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(2, 2), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).className("Platform").rectangle(0, 0, 16, 16)
                        .properties(MapProperties.builder().list("Route", objects(2, 3)).build()).build(),
                MapObject.builder(2).point(0, 0).properties(MapProperties.builder().string("Wait", "long").build())
                        .build(),
                MapObject.builder(3).point(8, 0).properties(MapProperties.builder().integer("Speed", 0).build())
                        .build()))));
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Platform", (object, context) -> context.place(new Entity("platform"))).build());
        world.spawnMap(world.instance(map), 0, 0);
        Route route = MapRoutes.read(world.find("platform"), "Route");
        assertTrue(Float.isNaN(route.pointWait(0)));
        assertTrue(Float.isNaN(route.pointSpeed(1)));
        assertEquals(2, warnings().size(), warnings().toString());
    }

    @Test
    void configureOverTheCode() {
        Entity platform = spawn(MapProperties.builder().list("Route", objects(5, 6, 7)).decimal("RouteSpeed", 2)
                .decimal("RouteWait", 0.5).string("RouteMode", "Once").decimal("RouteAcceleration", 3)
                .integer("RouteStart", 2).bool("RouteAutoStart", false).build());
        RouteComponent component = new RouteComponent(MapRoutes.read(platform, "Route")).setSpeed(9);
        MapRoutes.configure(component, platform, "Route");
        assertEquals(2, component.follower().speed(), EPSILON);
        assertEquals(0.5f, component.follower().waitTime(), EPSILON);
        assertEquals(ERouteMode.ONCE, component.follower().mode());
        assertEquals(3, component.follower().acceleration(), EPSILON);
        assertEquals(1, component.follower().startPoint(), "the start counted from 1");
        assertFalse(component.isAutoStart());
        assertTrue(warnings().isEmpty(), warnings().toString());
    }

    @Test
    void durationWinsOverSpeed() {
        RouteComponent component = new RouteComponent(Route.of(0, 0, 10, 0));
        MapRoutes.configure(component, MapProperties.builder().decimal("MoveSpeed", 2).decimal("MoveDuration", 5)
                .build(), "Move");
        assertEquals(2, component.follower().speed(), EPSILON, "10 units in 5 seconds");
        assertEquals(5, component.follower().duration(), EPSILON);
        assertEquals(1, warnings().size(), "both given");
    }

    @Test
    void settingsNotValidKeepTheValue() {
        RouteComponent component = new RouteComponent(Route.of(0, 0, 10, 0)).setSpeed(3);
        MapRoutes.configure(component, MapProperties.builder().string("RouteSpeed", "fast")
                .decimal("RouteWait", -1).string("RouteMode", "bounce").integer("RouteStart", 9)
                .string("RouteAutoStart", "yes").decimal("RouteDuration", 0).build(), "Route");
        assertEquals(3, component.follower().speed(), EPSILON);
        assertEquals(0, component.follower().waitTime(), EPSILON);
        assertEquals(ERouteMode.PING_PONG, component.follower().mode());
        assertEquals(0, component.follower().startPoint());
        assertTrue(component.isAutoStart());
        assertEquals(6, warnings().size(), warnings().toString());
    }

    @Test
    void namesOfModesAndShapes() {
        assertEquals(ERouteMode.PING_PONG, MapRoutes.modeOf("PingPong"));
        assertEquals(ERouteMode.PING_PONG, MapRoutes.modeOf("ping_pong"));
        assertEquals(ERouteMode.LOOP, MapRoutes.modeOf("loop"));
        assertNull(MapRoutes.modeOf("bounce"));
        assertEquals(ERouteShape.SMOOTH, MapRoutes.shapeOf("SMOOTH"));
        assertNull(MapRoutes.shapeOf("curvy"));
    }
}
