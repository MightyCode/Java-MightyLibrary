package io.github.mightycode.mightylib.inputs;

import java.util.Arrays;

/*
 * The slots of the real gamepads for a source whose devices have their own ids (SDL instance ids, never reused): a
 * device that comes back takes the slot of its last connection if it is free (same GUID, and same serial number when
 * both have one), else the first free slot. So it keeps its player, which belongs to the slot (GamepadManager).
 * No library call: tested alone.
 */
final class GamepadSlots {
    static final int NONE = -1;

    // Device in each slot, NONE when free
    private final int[] devices;
    // What was last connected in each slot, kept after the disconnection ("" before any)
    private final String[] guids;
    private final String[] serials;

    GamepadSlots(int slots) {
        devices = new int[slots];
        Arrays.fill(devices, NONE);
        guids = new String[slots];
        serials = new String[slots];
        Arrays.fill(guids, "");
        Arrays.fill(serials, "");
    }

    // Slot given to the device, the one it has if already connected; NONE when every slot is taken
    int connect(int device, String guid, String serial) {
        int slot = slotOf(device);
        if (slot != NONE)
            return slot;

        String safeGuid = guid == null ? "" : guid;
        String safeSerial = serial == null ? "" : serial;
        slot = lastSlot(safeGuid, safeSerial);
        if (slot == NONE)
            slot = firstFree();
        if (slot == NONE)
            return NONE;

        devices[slot] = device;
        guids[slot] = safeGuid;
        serials[slot] = safeSerial;
        return slot;
    }

    // Slot freed, NONE when the device had none
    int disconnect(int device) {
        int slot = slotOf(device);
        if (slot != NONE)
            devices[slot] = NONE;
        return slot;
    }

    int slotOf(int device) {
        for (int slot = 0; slot < devices.length; ++slot) {
            if (devices[slot] == device)
                return slot;
        }
        return NONE;
    }

    // Device in the slot, NONE when free or out of range
    int deviceAt(int slot) {
        return slot >= 0 && slot < devices.length ? devices[slot] : NONE;
    }

    // The free slot where this device was last, NONE without one
    private int lastSlot(String guid, String serial) {
        if (guid.isEmpty())
            return NONE;

        for (int slot = 0; slot < devices.length; ++slot) {
            if (devices[slot] != NONE || !guids[slot].equals(guid))
                continue;
            // Two pads of the same model: the serial number tells them apart when both have one
            if (serial.isEmpty() || serials[slot].isEmpty() || serials[slot].equals(serial))
                return slot;
        }
        return NONE;
    }

    private int firstFree() {
        for (int slot = 0; slot < devices.length; ++slot) {
            if (devices[slot] == NONE)
                return slot;
        }
        return NONE;
    }
}
