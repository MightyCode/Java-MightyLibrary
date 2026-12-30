package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The zones of ambient light of a map made by the factory of the engine: properties read, defaults, a turned
// rectangle, an invalid or unknown property said and its default kept
@ExtendWith(BareEngineExtension.class)
class MapAmbientLightZoneFactoryTest {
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

    // The entity of the object, in a map of 4 x 2 tiles of 16 pixels at 1 pixel per unit
    private static Entity spawn(MapObject object) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(4, 2), List.of(new ObjectLayer(new MapLayer.Attributes().id(1).name("Zones"),
                List.of(object))));
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Darkness", new MapAmbientLightZoneFactory()).build());
        world.spawnMap(world.instance(map), 0, 0);
        Entity entity = world.find(new EntityId("room", object.id()));
        assertNotNull(entity);
        return entity;
    }

    private static MapObject.Builder darkness(int id) {
        return MapObject.builder(id).className("Darkness");
    }

    private static AmbientLightZone2D zoneOf(Entity entity) {
        AmbientLightZone2DComponent component = entity.component(AmbientLightZone2DComponent.class);
        assertNotNull(component);
        return component.zone();
    }

    // Its center, where the anchor puts it
    private static Vector2f center(AmbientLightZone2D zone) {
        Vector2f out = new Vector2f();
        zone.getAnchor().position(zone, out);
        return out;
    }

    private static void assertFades(AmbientLightZone2D zone, float left, float top, float right, float bottom) {
        assertArrayEquals(new float[]{left, top, right, bottom}, new float[]{zone.getEdgeFadeLeft(),
                zone.getEdgeFadeTop(), zone.getEdgeFadeRight(), zone.getEdgeFadeBottom()});
    }

    private long warnings(String text) {
        return logs.stream().filter(e -> e.level() == ELogLevel.WARNING && e.message().contains(text)).count();
    }

    @Test
    void thePropertiesOfTheObjectMakeTheZone() {
        AmbientLightZone2D zone = zoneOf(spawn(darkness(1).name("cellar").rectangle(16, 0, 32, 16)
                .properties(MapProperties.builder().color("Color", 0xFF0080FF).integer("Order", 3)
                        .decimal("EdgeFade", 1.5).integer("EdgeFadeRight", 4).decimal("EdgeFadeTop", 0)
                        .bool("Enabled", false).build()).build()));
        assertEquals(new Vector2f(32f, 8f), center(zone));
        assertEquals(32f, zone.getWidth());
        assertEquals(16f, zone.getHeight());
        assertEquals(0f, zone.getColor().x, 1e-3f);
        assertEquals(128f / 255f, zone.getColor().y, 1e-2f);
        assertEquals(1f, zone.getColor().z, 1e-3f);
        assertEquals(3, zone.getOrder());
        assertFades(zone, 1.5f, 0f, 4f, 1.5f);
        assertFalse(zone.isEnabled());
        assertEquals(0, warnings("Ambient light object"));
    }

    @Test
    void withoutPropertyABlackSharpZone() {
        AmbientLightZone2D zone = zoneOf(spawn(darkness(1).rectangle(0, 0, 16, 16).build()));
        assertEquals(0f, zone.getColor().x);
        assertEquals(0, zone.getOrder());
        assertFades(zone, 0f, 0f, 0f, 0f);
        assertEquals(0f, zone.getRotation());
        assertTrue(zone.isEnabled());
    }

    @Test
    void aLevelIsAGrayAndGivesWayToAColor() {
        AmbientLightZone2D gray = zoneOf(spawn(darkness(1).rectangle(0, 0, 16, 16)
                .properties(MapProperties.builder().decimal("Level", 0.25).build()).build()));
        assertEquals(0.25f, gray.getColor().x);
        assertEquals(0.25f, gray.getColor().z);
        assertEquals(0, warnings("Ambient light object"));

        AmbientLightZone2D both = zoneOf(spawn(darkness(1).rectangle(0, 0, 16, 16)
                .properties(MapProperties.builder().integer("Level", 1).color("Color", 0xFFFF0000).build()).build()));
        assertEquals(1f, both.getColor().x);
        assertEquals(0f, both.getColor().y);
        assertEquals(1, warnings("Color and Level, Color kept"));
    }

    @Test
    void aTurnedRectangleIsTheOneOfTheEditor() {
        // A quarter turn around its top left corner: on its left, standing
        AmbientLightZone2D zone = zoneOf(spawn(darkness(1).rectangle(32, 0, 32, 16).rotation(90).build()));
        assertEquals((float) Math.PI / 2, zone.getRotation(), 1e-5f);
        Vector2f center = center(zone);
        assertEquals(24f, center.x, 1e-3f);
        assertEquals(16f, center.y, 1e-3f);
        assertEquals(32f, zone.getWidth(), "before its rotation");
    }

    @Test
    void anotherShapeIsItsBoxAndAPointNoZone() {
        AmbientLightZone2D zone = zoneOf(spawn(darkness(1).ellipse(16, 0, 32, 16).build()));
        assertEquals(new Vector2f(32f, 8f), center(zone));
        assertEquals(1, warnings("not a rectangle (ELLIPSE), its box is used"));

        assertNull(spawn(darkness(2).point(8, 8).build()).component(AmbientLightZone2DComponent.class));
        assertEquals(1, warnings("a point has no size, no zone"));
    }

    @Test
    void anInvalidOrUnknownPropertyIsSaidAndItsDefaultKept() {
        AmbientLightZone2D zone = zoneOf(spawn(darkness(1).name("wrong").rectangle(0, 0, 16, 16)
                .properties(MapProperties.builder().string("Color", "red").decimal("Order", 1.5)
                        .decimal("EdgeFade", 2).decimal("EdgeFadeLeft", -1).string("EdgeFadeTop", "wide")
                        .integer("Enabled", 1).bool("Dark", true).build()).build()));
        assertEquals(0f, zone.getColor().x);
        assertEquals(0, zone.getOrder());
        assertFades(zone, 2f, 2f, 2f, 2f);
        assertTrue(zone.isEnabled());
        for (String name : new String[]{"Color is", "Order is", "EdgeFadeLeft is", "EdgeFadeTop is", "Enabled is",
                "property Dark"})
            assertEquals(1, warnings(name), name);
        assertEquals(6, warnings("Ambient light object 1 (wrong)"));

        zoneOf(spawn(darkness(1).rectangle(0, 0, 16, 16)
                .properties(MapProperties.builder().decimal("Level", 1.5).build()).build()));
        assertEquals(1, warnings("Level is not a number from 0 to 1, black kept"));
    }
}
