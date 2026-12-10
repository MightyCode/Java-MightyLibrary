package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Typed values read with a default, merged class < template < object
class MapPropertiesTest {
    private static MapProperties sample() {
        return MapProperties.builder().className("Light")
                .bool("On", true)
                .integer("Count", 3)
                .decimal("Radius", 2.5)
                .string("Label", "lamp")
                .string("Mode", "Flicker", "LightMode")
                .color("Tint", 0x80FF0000)
                .file("Sound", "sounds/hum.ogg")
                .object("Target", 12)
                .nested("Shadow", MapProperties.builder().className("Shadow").decimal("Length", 4).build())
                .build();
    }

    @Test
    void typedValuesWithDefaults() {
        MapProperties properties = sample();

        assertEquals("Light", properties.className());
        assertTrue(properties.getBool("On", false));
        assertEquals(3, properties.getInt("Count", 0));
        assertEquals(3f, properties.getFloat("Count", 0), "an int reads as a float");
        assertEquals(2.5f, properties.getFloat("Radius", 0));
        assertEquals("lamp", properties.getString("Label", ""));
        assertEquals("Flicker", properties.getString("Mode", ""));
        assertEquals("LightMode", properties.customType("Mode"));
        assertEquals(0x80FF0000, properties.getColorArgb("Tint", 0));
        assertEquals("sounds/hum.ogg", properties.getFile("Sound", null));
        assertEquals(12, properties.getObject("Target", 0));
        assertEquals("Shadow", properties.getNested("Shadow").className());
        assertEquals(4f, properties.getNested("Shadow").getFloat("Length", 0));

        Color4f color = new Color4f();
        assertTrue(properties.getColor("Tint", color));
        assertEquals(1f, color.getR());
        assertEquals(0f, color.getG());
        assertEquals(128 / 255f, color.getA(), 1e-6);
        assertFalse(properties.getColor("Label", color), "not a color");

        // Missing or of another type: the default
        assertEquals(7, properties.getInt("Missing", 7));
        assertEquals(7, properties.getInt("Label", 7));
        assertFalse(properties.getBool("Count", false));
        assertEquals("x", properties.getString("Sound", "x"), "a file is not a string");
        assertSame(MapProperties.EMPTY, properties.getNested("Label"));
        assertNull(properties.type("Missing"));
        assertEquals(EPropertyType.COLOR, properties.type("Tint"));
        assertEquals(List.of("On", "Count", "Radius", "Label", "Mode", "Tint", "Sound", "Target", "Shadow"),
                List.copyOf(properties.names()), "the order of the file");
    }

    @Test
    void laterValuesReplaceEarlierOnes() {
        MapProperties classDefaults = MapProperties.builder().className("Light")
                .decimal("Radius", 1).bool("On", true)
                .nested("Shadow", MapProperties.builder().decimal("Length", 1).decimal("Blur", 2).build())
                .build();
        MapProperties template = MapProperties.builder().decimal("Radius", 3).build();
        MapProperties object = MapProperties.builder().bool("On", false)
                .nested("Shadow", MapProperties.builder().decimal("Blur", 5).build()).build();

        MapProperties merged = MapProperties.builder().putAll(classDefaults).putAll(template).putAll(object).build();
        assertEquals("Light", merged.className(), "a later source without class keeps the class");
        assertEquals(3f, merged.getFloat("Radius", 0));
        assertFalse(merged.getBool("On", true));
        assertEquals(1f, merged.getNested("Shadow").getFloat("Length", 0), "nested values merged");
        assertEquals(5f, merged.getNested("Shadow").getFloat("Blur", 0));
    }

    @Test
    void emptyAndJson() {
        assertSame(MapProperties.EMPTY, MapProperties.builder().build());
        assertTrue(MapProperties.EMPTY.isEmpty());

        JSONObject json = sample().toJSON();
        assertEquals("Light", json.getString("class"));
        assertEquals("#80ff0000", json.getJSONObject("properties").getJSONObject("Tint").getString("value"));
        assertEquals("LightMode", json.getJSONObject("properties").getJSONObject("Mode").getString("customType"));
    }
}
