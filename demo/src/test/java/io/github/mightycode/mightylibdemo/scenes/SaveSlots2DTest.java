package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.saves.GameSave;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// What the keys of SaveSlots2D do to the file of a save; the scene itself: SmokeCases, variant slots
class SaveSlots2DTest {
    private static final byte[] FILE = new GameSave().toJson().toString(2).getBytes(StandardCharsets.UTF_8);

    private static GameSave parse(byte[] file) {
        return GameSave.FromJson(new JSONObject(new String(file, StandardCharsets.UTF_8)));
    }

    @Test
    void aFileCutInHalfIsNoSave() {
        assertNotNull(parse(FILE));
        assertThrows(RuntimeException.class, () -> parse(SaveSlots2D.Damaged(FILE)));
        assertEquals(0, SaveSlots2D.Damaged(new byte[0]).length);
    }

    @Test
    void aFileOfALaterVersion() {
        byte[] later = SaveSlots2D.TooRecent(FILE);
        assertEquals(new JSONObject(new String(FILE, StandardCharsets.UTF_8)).getInt("format") + 1,
                new JSONObject(new String(later, StandardCharsets.UTF_8)).getInt("format"));
        assertThrows(IllegalArgumentException.class, () -> parse(later));
        byte[] damaged = SaveSlots2D.Damaged(FILE);
        assertArrayEquals(damaged, SaveSlots2D.TooRecent(damaged), "not JSON: as it is");
    }

    @Test
    void theNamesOfTheSlots() {
        assertEquals("slot1", SaveSlots2D.NameOf(1));
        assertEquals("slot3", SaveSlots2D.NameOf(SaveSlots2D.SLOTS));
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.NameOf(0));
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.NameOf(4));
    }
}
