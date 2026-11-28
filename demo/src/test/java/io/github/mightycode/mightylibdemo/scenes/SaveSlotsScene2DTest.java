package io.github.mightycode.mightylibdemo.scenes;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The format of a save slot of SaveSlotsScene2D
class SaveSlotsScene2DTest {
    @Test
    void aSlotIsReadBackAsWritten() {
        SaveSlotsScene2D.Slot slot = SaveSlotsScene2D.Slot.Parse(new SaveSlotsScene2D.Slot(3, 12.5f, -4f).toJson());
        assertEquals(3, slot.count);
        assertEquals(12.5f, slot.x);
        assertEquals(-4f, slot.y);
    }

    @Test
    void aFileThatIsNotASlotIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> SaveSlotsScene2D.Slot.Parse("{ not json"));
        assertThrows(IllegalArgumentException.class, () -> SaveSlotsScene2D.Slot.Parse("{\"count\": 1, \"x\": 2}"));
        assertThrows(IllegalArgumentException.class,
                () -> SaveSlotsScene2D.Slot.Parse("{\"count\": \"a\", \"x\": 2, \"y\": 3}"));
    }

    @Test
    void theSlotsAreInSaves() {
        assertEquals("saves/slot1.json", SaveSlotsScene2D.Slot.PathOf(1));
        assertEquals("saves/slot3.json", SaveSlotsScene2D.Slot.PathOf(SaveSlotsScene2D.SLOTS));
        assertThrows(IllegalArgumentException.class, () -> SaveSlotsScene2D.Slot.PathOf(0));
        assertThrows(IllegalArgumentException.class, () -> SaveSlotsScene2D.Slot.PathOf(4));
    }
}
