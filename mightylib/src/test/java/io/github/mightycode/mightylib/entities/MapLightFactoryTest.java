package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.EOccluderLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.EShadowEdge2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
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
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The light objects of a map made by the factory of the engine: properties read, defaults, a point sized by its
// Width and Height, an invalid or unknown property said and its default kept
@ExtendWith(BareEngineExtension.class)
class MapLightFactoryTest {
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

    // A map of 4 x 2 tiles of 16 pixels at 1 pixel per unit, its lights in one object layer
    private static TileMap room(MapObject... lights) {
        Vector2i size = new Vector2i(4, 2);
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(size, List.of(new ObjectLayer(new MapLayer.Attributes().id(1).name("Lights"), List.of(lights))));
        return map;
    }

    private static PointLight2D lightOf(EntityWorld world, int id) {
        Entity entity = world.find(new EntityId("room", id));
        assertNotNull(entity, "light " + id);
        return (PointLight2D) entity.components().stream().filter(c -> c instanceof Light2DComponent)
                .map(c -> ((Light2DComponent) c).light()).findFirst().orElseThrow();
    }

    private static EntityWorld world() {
        return new EntityWorld().setFactories(EntityFactories.builder().add("Light", new MapLightFactory()).build());
    }

    private long warnings(String text) {
        return logs.stream().filter(e -> e.level() == ELogLevel.WARNING && e.message().contains(text)).count();
    }

    @Test
    void thePropertiesOfTheObjectMakeTheLight() {
        MapObject torch = MapObject.builder(1).className("Light").name("torch").ellipse(16, 0, 32, 16)
                .properties(MapProperties.builder().color("Color", 0xFFFF8000).decimal("Intensity", 2.5)
                        .string("Texture", "halo").decimal("Air", 0.25).bool("Enabled", false).bool("Shadows", true)
                        .integer("ShadowDepth", 16).string("OccluderLight", "lit").string("ShadowEdge", "smooth")
                        .integer("SourceWidth", 6).decimal("SourceHeight", 8.5).build()).build();
        EntityWorld world = world();
        world.spawnMap(world.instance(room(torch)), 0, 0);

        PointLight2D light = lightOf(world, 1);
        assertEquals(32f, light.getWidth());
        assertEquals(16f, light.getHeight());
        assertEquals(1f, light.getColor().x, 1e-3f);
        assertEquals(128f / 255f, light.getColor().y, 1e-2f);
        assertEquals(0f, light.getColor().z, 1e-3f);
        assertEquals(2.5f, light.getIntensity());
        assertEquals("halo", light.getTexture());
        assertEquals(0f, light.getFalloff(), "the pattern of its texture alone");
        assertEquals(0.25f, light.getAirIntensity());
        assertFalse(light.isEnabled());
        assertTrue(light.castsShadows());
        assertEquals(16f, light.getShadowDepth());
        assertEquals(EOccluderLight2D.LIT, light.getOccluderLight());
        assertEquals(EShadowEdge2D.SMOOTH, light.getShadowEdge());
        assertEquals(6f, light.getSourceWidth());
        assertEquals(8.5f, light.getSourceHeight());
        assertEquals(0, warnings("Light object"));
    }

    @Test
    void aPointIsSizedByItsPropertiesOrTwoUnits() {
        MapObject plain = MapObject.builder(1).className("Light").point(8, 8).build();
        MapObject sized = MapObject.builder(2).className("Light").point(24, 8)
                .properties(MapProperties.builder().integer("Width", 6).decimal("Height", 3.5)
                        .integer("SourceHeight", 2).string("OccluderLight", "DARK")
                        .string("ShadowEdge", "HARD").build()).build();
        EntityWorld world = world();
        world.spawnMap(world.instance(room(plain, sized)), 0, 0);

        PointLight2D first = lightOf(world, 1);
        assertEquals(2f, first.getWidth());
        assertEquals(2f, first.getHeight());
        assertEquals(1f, first.getIntensity(), "defaults");
        assertEquals(0f, first.getAirIntensity());
        assertTrue(first.isEnabled());
        assertNull(first.getTexture());
        assertEquals(2f, first.getFalloff(), "radial falloff without texture");
        assertEquals(1f, first.getColor().y, "white");
        assertFalse(first.castsShadows(), "no shadows by default");
        assertTrue(first.getShadowDepth() < 0f, "the depth of the lighting");
        assertNull(first.getOccluderLight(), "the look of the lighting");
        assertNull(first.getShadowEdge(), "the edge of the lighting");

        PointLight2D second = lightOf(world, 2);
        assertEquals(6f, second.getWidth());
        assertEquals(EOccluderLight2D.DARK, second.getOccluderLight(), "the name of the enum too");
        assertEquals(EShadowEdge2D.HARD, second.getShadowEdge());
        assertEquals(3.5f, second.getHeight());
        assertEquals(0f, first.getSourceWidth(), "a point");
        assertEquals(2f, second.getSourceWidth(), "one side alone: a disc");
        assertEquals(2f, second.getSourceHeight());
    }

    @Test
    void anInvalidOrUnknownPropertyIsSaidAndItsDefaultKept() {
        MapObject wrong = MapObject.builder(1).className("Light").name("wrong").point(8, 8)
                .properties(MapProperties.builder().string("Intensity", "bright").decimal("Air", -1)
                        .integer("Width", 0).string("Color", "red").integer("Enabled", 1)
                        .bool("Flicker", true).string("Shadows", "yes").decimal("ShadowDepth", -2)
                        .decimal("SourceWidth", -1).string("OccluderLight", "bright")
                        .string("ShadowEdge", "soft").build()).build();
        EntityWorld world = world();
        world.spawnMap(world.instance(room(wrong)), 0, 0);

        PointLight2D light = lightOf(world, 1);
        assertEquals(1f, light.getIntensity());
        assertEquals(0f, light.getAirIntensity());
        assertEquals(2f, light.getWidth());
        assertEquals(1f, light.getColor().x);
        assertTrue(light.isEnabled());
        assertFalse(light.castsShadows());
        assertTrue(light.getShadowDepth() < 0f);
        assertNull(light.getOccluderLight());
        assertNull(light.getShadowEdge());
        for (String name : new String[]{"Intensity", "Air", ": Width", "Color", "Enabled", "Flicker", "Shadows is",
                "ShadowDepth", "SourceWidth", "OccluderLight", "ShadowEdge"})
            assertEquals(1, warnings(name), name);
        assertEquals(11, warnings("Light object 1 (wrong)"));
    }
}
