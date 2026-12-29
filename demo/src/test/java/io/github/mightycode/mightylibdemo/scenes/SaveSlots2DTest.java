package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SlotEntry;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoInventory;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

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

    // The scenes of the demo share their folder: the saves of the others are left out
    @Test
    void theLastSaveOfTheSceneGoesOnInItsSlot() throws IOException {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            GameSaves saves = engine.engine().saves();
            engine.supply(() -> {
                saves.create("java-platformer");
                return saves.write();
            }).join();
            engine.supply(() -> {
                saves.create("slot2");
                return saves.write();
            }).join();
            engine.supply(() -> saves.writeCopy(SaveSlots2D.EXIT_SLOT, true)).join();

            SlotEntry slot = saves.readSummary("slot2");
            SlotEntry exit = saves.readSummary(SaveSlots2D.EXIT_SLOT);
            SlotEntry other = saves.readSummary("java-platformer");
            SlotEntry empty = saves.readSummary("slot1");
            assertEquals(2, SaveSlots2D.SlotOf(slot));
            assertEquals(2, SaveSlots2D.SlotOf(exit), "where it was played");
            assertEquals(0, SaveSlots2D.SlotOf(other));
            slot.summary().setDate(Instant.parse("2026-01-01T00:00:00Z"));
            exit.summary().setDate(Instant.parse("2026-01-02T00:00:00Z"));
            other.summary().setDate(Instant.parse("2026-01-03T00:00:00Z"));
            assertSame(exit, SaveSlots2D.Latest(List.of(empty, slot, exit, other)).orElseThrow());
            exit.summary().setDate(null);
            assertSame(slot, SaveSlots2D.Latest(List.of(empty, slot, exit, other)).orElseThrow());
            assertTrue(SaveSlots2D.Latest(List.of(empty, other)).isEmpty());
        }
    }

    @Test
    void theTimePlayedIsReadable() {
        assertEquals("0:00:00", SaveSlots2D.TimeOf(0.9));
        assertEquals("101:01:01", SaveSlots2D.TimeOf(101 * 3600 + 61.5));
    }

    // As the slots of the scene: the plugins of the demo read the file
    @Test
    void aFileOfTheVersion1IsConverted() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            GameSave save = new GameSave();
            for (String item : List.of("key", "lamp", "key"))
                save.get(DemoInventory.SAVED).add(item);
            save.section("demo").values().setInt("count", 4);
            JSONObject json = save.toJson();
            json.getJSONObject("sections").getJSONObject("demo").put("version", DemoInventory.VERSION);
            byte[] file = json.toString().getBytes(StandardCharsets.UTF_8);

            byte[] old = SaveSlots2D.OfVersion1(file);
            GameSave raw = parse(old);
            assertEquals(1, raw.section("demo").version());
            assertEquals(3, raw.section("demo").values().getString(DemoInventory.OLD_ITEMS, "").split(",").length);

            SaveResult read = engine.readSave(new String(old, StandardCharsets.UTF_8));
            assertEquals(ESaveState.VALID, read.state());
            assertEquals(Map.of("key", 2, "lamp", 1), read.save().get(DemoInventory.SAVED).counts());
            assertEquals(4, read.save().section("demo").values().getInt("count", 0));
            assertFalse(read.save().section("demo").values().has(DemoInventory.OLD_ITEMS));

            SaveResult next = engine.readSave(new String(SaveSlots2D.OfNextVersion(file), StandardCharsets.UTF_8));
            assertEquals(ESaveState.TOO_RECENT, next.state());
            assertEquals("demo", next.namespace());
        }
        assertArrayEquals(FILE, SaveSlots2D.OfVersion1(FILE), "without section of the demo: as it is");
    }
}
