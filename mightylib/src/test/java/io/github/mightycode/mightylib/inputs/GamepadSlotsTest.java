package io.github.mightycode.mightylib.inputs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The slots of the devices of a source with its own ids (SDL instance ids), without the library
class GamepadSlotsTest {
    private final GamepadSlots slots = new GamepadSlots(4);

    @Test
    void aNewDeviceTakesTheFirstFreeSlot() {
        assertEquals(0, slots.connect(100, "xbox", ""));
        assertEquals(1, slots.connect(101, "switch", "S1"));
        // Already connected: its slot
        assertEquals(0, slots.connect(100, "xbox", ""));

        assertEquals(0, slots.disconnect(100));
        assertEquals(GamepadSlots.NONE, slots.disconnect(100));
        assertEquals(GamepadSlots.NONE, slots.deviceAt(0));
        assertEquals(0, slots.connect(102, "ps3", ""));
        assertEquals(102, slots.deviceAt(0));
        assertEquals(GamepadSlots.NONE, slots.deviceAt(9));
    }

    @Test
    void aDeviceThatComesBackTakesItsSlotAgain() {
        slots.connect(100, "xbox", "");
        slots.connect(101, "switch", "");
        slots.connect(102, "ps3", "");
        slots.disconnect(100);
        slots.disconnect(101);

        // New instance id for the same pad: its last slot, not the first free one
        assertEquals(1, slots.connect(200, "switch", ""));
        assertEquals(0, slots.connect(201, "xbox", ""));
    }

    @Test
    void theSerialTellsTwoPadsOfTheSameModelApart() {
        slots.connect(100, "joycon", "A");
        slots.connect(101, "joycon", "B");
        slots.disconnect(100);
        slots.disconnect(101);

        assertEquals(1, slots.connect(200, "joycon", "B"));
        assertEquals(0, slots.connect(201, "joycon", "A"));
    }

    @Test
    void itsSlotTakenGivesTheFirstFreeOne() {
        slots.connect(100, "xbox", "");
        slots.disconnect(100);
        // Another pad took it meanwhile
        assertEquals(0, slots.connect(101, "switch", ""));

        assertEquals(1, slots.connect(200, "xbox", ""));
    }

    @Test
    void noSlotWhenAllAreTaken() {
        GamepadSlots sixteen = new GamepadSlots(GamepadManager.REAL_SLOTS);
        for (int device = 0; device < GamepadManager.REAL_SLOTS; ++device)
            assertEquals(device, sixteen.connect(device, "pad", ""));

        assertEquals(GamepadSlots.NONE, sixteen.connect(99, "pad", ""));
        assertEquals(GamepadSlots.NONE, sixteen.slotOf(99));
        sixteen.disconnect(5);
        assertEquals(5, sixteen.connect(99, "other", ""));
    }
}
