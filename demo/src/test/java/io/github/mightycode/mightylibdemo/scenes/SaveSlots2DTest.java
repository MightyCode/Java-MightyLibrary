package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.IContentCheck;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

// The format of a save slot of SaveSlots2D
class SaveSlots2DTest {
    @Test
    void aSlotIsReadBackAsWritten() {
        SaveSlots2D.Slot slot = SaveSlots2D.Slot.Parse(new SaveSlots2D.Slot(3, 12.5f, -4f).toJson());
        assertEquals(3, slot.count);
        assertEquals(12.5f, slot.x);
        assertEquals(-4f, slot.y);
    }

    @Test
    void aFileThatIsNotASlotIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.Slot.Parse("{ not json"));
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.Slot.Parse("{\"count\": 1, \"x\": 2}"));
        assertThrows(IllegalArgumentException.class,
                () -> SaveSlots2D.Slot.Parse("{\"count\": \"a\", \"x\": 2, \"y\": 3}"));
    }

    @Test
    void aSlotCutInHalfIsDamaged() {
        byte[] file = new SaveSlots2D.Slot(3, 12.5f, -4f).toJson().getBytes(StandardCharsets.UTF_8);
        IContentCheck.JSON.check(file);
        assertThrows(RuntimeException.class, () -> IContentCheck.JSON.check(SaveSlots2D.Slot.Damaged(file)));
        assertEquals(0, SaveSlots2D.Slot.Damaged(new byte[0]).length);
    }

    @Test
    void theSlotsAreInSaves() {
        assertEquals("saves/slot1.json", SaveSlots2D.Slot.PathOf(1));
        assertEquals("saves/slot3.json", SaveSlots2D.Slot.PathOf(SaveSlots2D.SLOTS));
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.Slot.PathOf(0));
        assertThrows(IllegalArgumentException.class, () -> SaveSlots2D.Slot.PathOf(4));
    }
}
