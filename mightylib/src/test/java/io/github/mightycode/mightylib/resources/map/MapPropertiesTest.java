package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONArray;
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

    @Test
    void listsReadByIndexWithDefaults() {
        MapPropertyList inner = MapPropertyList.builder().integer(7).build();
        MapPropertyList list = MapPropertyList.builder().integer(3).string("on", "Mode").bool(true).color(0x80ff0000)
                .decimal(1.5).file("sounds/a.ogg").object(4)
                .nested(MapProperties.builder().className("Shadow").integer("Blur", 2).build()).list(inner).build();
        MapProperties properties = MapProperties.builder().list("Values", list).integer("Count", 1).build();

        assertEquals(EPropertyType.LIST, properties.type("Values"));
        MapPropertyList read = properties.getList("Values");
        assertSame(list, read);
        assertEquals(9, read.size());
        assertEquals(EPropertyType.INT, read.type(0));
        assertEquals(3, read.getInt(0, -1));
        assertEquals(3f, read.getFloat(0, -1), "an integer read as a decimal");
        assertEquals("on", read.getString(1, ""));
        assertEquals("Mode", read.customType(1));
        assertTrue(read.getBool(2, false));
        assertEquals(0x80ff0000, read.getColorArgb(3, 0));
        Color4f color = new Color4f();
        assertTrue(read.getColor(3, color));
        assertEquals(1.5, read.getDouble(4, 0));
        assertEquals("sounds/a.ogg", read.getFile(5, ""));
        assertEquals(4, read.getObject(6, 0));
        assertEquals(2, read.getNested(7).getInt("Blur", 0));
        assertEquals(7, read.getList(8).getInt(0, 0));

        assertEquals(-1, read.getInt(1, -1), "another type: the default");
        assertEquals(-1, read.getInt(9, -1), "out of the list: the default");
        assertEquals(-1, read.getInt(-1, -1));
        assertNull(read.type(9));
        assertEquals("", read.customType(9));
        assertSame(MapProperties.EMPTY, read.getNested(0));
        assertSame(MapPropertyList.EMPTY, read.getList(0));
        assertSame(MapPropertyList.EMPTY, properties.getList("Count"), "another type");
        assertSame(MapPropertyList.EMPTY, properties.getList("Missing"));
        assertSame(MapPropertyList.EMPTY, MapPropertyList.builder().build());
        assertTrue(MapPropertyList.EMPTY.isEmpty());
    }

    @Test
    void aListReplacedWholeAndWrittenAsAnArray() {
        MapProperties merged = MapProperties.builder()
                .putAll(MapProperties.builder().list("L", MapPropertyList.builder().integer(1).integer(2).build())
                        .build())
                .putAll(MapProperties.builder().list("L", MapPropertyList.builder().integer(3).build()).build())
                .build();
        assertEquals(1, merged.getList("L").size(), "a later list replaces the earlier one");

        MapProperties properties = MapProperties.builder().list("L", MapPropertyList.builder().object(2)
                .list(MapPropertyList.builder().string("x").build()).build()).build();
        JSONObject json = properties.toJSON().getJSONObject("properties").getJSONObject("L");
        assertEquals("list", json.getString("type"));
        JSONArray values = json.getJSONArray("value");
        assertEquals("object", values.getJSONObject(0).getString("type"));
        assertEquals(2, values.getJSONObject(0).getInt("value"));
        assertEquals("x", values.getJSONObject(1).getJSONArray("value").getJSONObject(0).getString("value"));
    }
}
