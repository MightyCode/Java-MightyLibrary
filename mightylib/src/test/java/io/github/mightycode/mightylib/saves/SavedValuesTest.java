package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.saves.internal.SavedJson;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The typed values of a save, their defaults, and what a file gives back
class SavedValuesTest {
    private static SavedValues reread(SavedValues values) {
        SavedValues read = new SavedValues();
        SavedJson.Read(new JSONObject(SavedJson.ToJson(values).toString()), read);
        return read;
    }

    @Test
    void typedValuesWithTheirDefaults() {
        SavedValues values = new SavedValues();
        assertTrue(values.isEmpty());
        values.setBool("open", true).setInt("count", 3).setFloat("speed", 1.5f).setString("who", "Ana");

        assertTrue(values.getBool("open", false));
        assertEquals(3, values.getInt("count", 0));
        assertEquals(1.5f, values.getFloat("speed", 0));
        assertEquals(3f, values.getFloat("count", 0), "an integer read as a float");
        assertEquals("Ana", values.getString("who", ""));
        // Absent or of another type: the default
        assertFalse(values.getBool("absent", false));
        assertEquals(7, values.getInt("open", 7));
        assertEquals(-1, values.getInt("speed", -1));
        assertEquals(-1, values.getLong("speed", -1));
        assertEquals("x", values.getString("count", "x"));
        assertEquals(List.of("open", "count", "speed", "who"), List.copyOf(values.keys()));

        assertTrue(values.remove("who"));
        assertFalse(values.remove("who"));
        assertNull(values.get("who"));
        values.clear();
        assertTrue(values.isEmpty());
    }

    @Test
    void whatAFileCannotKeepIsRefused() {
        SavedValues values = new SavedValues();
        assertThrows(IllegalArgumentException.class, () -> values.setFloat("nan", Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> values.setFloat("far", Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> values.setInt("", 1));
        assertThrows(IllegalArgumentException.class, () -> values.setLong("", 1));
        assertThrows(NullPointerException.class, () -> values.setString("who", null));
        assertTrue(values.isEmpty());
    }

    @Test
    void integersOf64Bits() {
        SavedValues values = new SavedValues().setLong("seed", Long.MIN_VALUE).setLong("small", 12)
                .setLong("limit", 1L + Integer.MAX_VALUE).setInt("count", 3);
        for (SavedValues each : List.of(values, reread(values))) {
            assertEquals(Long.MIN_VALUE, each.getLong("seed", 0));
            assertEquals(5, each.getInt("seed", 5), "beyond 32 bits: the default, never cut");
            assertEquals(5, each.getInt("limit", 5));
            // The same type before and after the file
            assertEquals(12, each.get("small"));
            assertEquals(12, each.getInt("small", 0));
            assertEquals(3, each.getLong("count", 0));
        }
    }

    @Test
    void floatsKeepTheirValueInAFile() {
        SavedValues values = new SavedValues();
        float[] floats = {0.1f, 3f, -0f, 1e20f, 16_777_216f, Float.MIN_VALUE, Float.MAX_VALUE, 1f / 3};
        for (int i = 0; i < floats.length; ++i)
            values.setFloat("f" + i, floats[i]);
        SavedValues read = reread(values);
        for (int i = 0; i < floats.length; ++i)
            assertEquals(floats[i], read.getFloat("f" + i, 7), "f" + i);
    }

    @Test
    void whatIsNotASavedValueIsRefused() {
        for (String json : List.of("{\"a\": [1]}", "{\"a\": {}}", "{\"a\": null}", "{\"a\": 99999999999999999999}",
                "{\"a\": 1e60}", "{\"\": 1}"))
            assertThrows(IllegalArgumentException.class,
                    () -> SavedJson.Read(new JSONObject(json), new SavedValues()), json);
    }
}
