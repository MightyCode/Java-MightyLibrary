package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.sdl.SDL_GUID;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;

import static org.lwjgl.sdl.SDLError.SDL_GetError;
import static org.lwjgl.sdl.SDLGUID.SDL_GUIDToString;
import static org.lwjgl.sdl.SDLGamepad.*;
import static org.lwjgl.sdl.SDLIOStream.SDL_IOFromConstMem;
import static org.lwjgl.sdl.SDLJoystick.*;
import static org.lwjgl.sdl.SDLProperties.SDL_GetBooleanProperty;
import static org.lwjgl.sdl.SDLSensor.SDL_SENSOR_ACCEL;
import static org.lwjgl.sdl.SDLSensor.SDL_SENSOR_GYRO;
import static org.lwjgl.sdl.SDLStdinc.SDL_free;

/**
 * Gamepads read through SDL3 (XInput, Windows.Gaming.Input, HIDAPI drivers of the Switch, PlayStation... pads), with the
 * SDL of the process (SdlProcess): its events reach this source with its engine activated. SDL instance ids are given
 * the slots of the engine (GamepadSlots); the buttons of SDL3 are in the order of the Gamepad constants.
 */
final class SdlGamepadSource implements IGamepadSource {
    private static final int SLOTS = GamepadManager.REAL_SLOTS;
    // Length of the text of a GUID (32 hexadecimal digits) and its final zero
    private static final int GUID_TEXT = 33;

    private final GamepadSlots slots = new GamepadSlots(SLOTS);
    // SDL_Gamepad of each slot, NULL for a joystick without gamepad mapping or a free slot
    private final long[] handles = new long[SLOTS];
    private final String[] names = new String[SLOTS];
    private final String[] guids = new String[SLOTS];
    // The samples of the sensors of each slot, and whether they are on
    private final GamepadSensorSamples[] samples = new GamepadSensorSamples[SLOTS];
    private final boolean[] sensorsOn = new boolean[SLOTS];
    private final Engine engine = Engine.currentOrNull();
    private final SDL_GUID guid = SDL_GUID.malloc();
    private final ByteBuffer guidText = MemoryUtil.memAlloc(GUID_TEXT);
    // The finger read by readFinger: down (1 byte), then x, y, pressure (floats)
    private final ByteBuffer finger = MemoryUtil.memAlloc(16);
    private IConnectionCallback callback;
    // Stops the events of SDL to this source and quits SDL after the last one; null once freed
    private Runnable unsubscribe;

    private SdlGamepadSource() {
        Arrays.fill(names, "");
        Arrays.fill(guids, "");
        for (int slot = 0; slot < SLOTS; ++slot)
            samples[slot] = new GamepadSensorSamples();
    }

    // The source of the current engine, null when SDL cannot start (the reason is logged); GLFW thread
    static SdlGamepadSource TryCreate() {
        SdlGamepadSource source = new SdlGamepadSource();
        try {
            source.unsubscribe = MainAccess.engine().subscribeSdlGamepads(source.engine, source.new Listener());
        } catch (RuntimeException e) {
            source.freeMemory();
            throw e;
        }
        if (source.unsubscribe == null) {
            source.freeMemory();
            return null;
        }

        source.addPresent();
        return source;
    }

    // The devices connected before this source: seen by GamepadManager.init through isPresent, without callback
    private void addPresent() {
        IntBuffer joysticks = SDL_GetJoysticks();
        if (joysticks == null)
            return;
        try {
            for (int i = 0; i < joysticks.remaining(); ++i)
                add(joysticks.get(i), SDL_IsGamepad(joysticks.get(i)));
        } finally {
            SDL_free(joysticks);
        }
    }

    @Override
    public EGamepadBackend backend() {
        return EGamepadBackend.SDL;
    }

    @Override
    public void setConnectionCallback(IConnectionCallback callback) {
        this.callback = callback;
    }

    @Override
    public void poll() {
        MainAccess.engine().pumpSdlGamepads();
    }

    private final class Listener implements MainAccess.ISdlGamepadListener {
        @Override
        public void gamepadAdded(int instanceId) {
            int slot = slots.slotOf(instanceId);
            // Known as a joystick without mapping until now (a mapping was just added): connected again as a gamepad
            if (slot != GamepadSlots.NONE && handles[slot] == MemoryUtil.NULL) {
                slots.disconnect(instanceId);
                tell(slot, false);
            }
            tell(add(instanceId, true), true);
        }

        @Override
        public void joystickAdded(int instanceId) {
            // A gamepad comes with its own event, just after
            if (!SDL_IsGamepad(instanceId))
                tell(add(instanceId, false), true);
        }

        @Override
        public void removed(int instanceId) {
            int slot = slots.disconnect(instanceId);
            if (slot == GamepadSlots.NONE)
                return;
            close(slot);
            tell(slot, false);
        }

        @Override
        public void sensor(int instanceId, int sensor, long timestampNs, float x, float y, float z) {
            int slot = slots.slotOf(instanceId);
            if (slot == GamepadSlots.NONE || !sensorsOn[slot])
                return;
            if (sensor == SDL_SENSOR_GYRO)
                samples[slot].addGyro(timestampNs, x, y, z);
            else if (sensor == SDL_SENSOR_ACCEL)
                samples[slot].addAccel(x, y, z);
        }
    }

    // Changes told to the manager, applied at the start of the tick; nothing for the engines of the test kit
    private void tell(int slot, boolean connected) {
        if (slot != GamepadSlots.NONE && callback != null && !RealDevices.isIgnored())
            callback.changed(slot, connected);
    }

    // Slot given to the device, NONE when it already has one or every slot is taken
    private int add(int instanceId, boolean gamepad) {
        if (slots.slotOf(instanceId) != GamepadSlots.NONE)
            return GamepadSlots.NONE;

        long handle = MemoryUtil.NULL;
        String serial = "";
        if (gamepad) {
            handle = SDL_OpenGamepad(instanceId);
            if (handle == MemoryUtil.NULL) {
                Logger.Warn(Logger.CATEGORY_INPUT, "SDL could not open the gamepad " + instanceId + ": " + SDL_GetError());
                return GamepadSlots.NONE;
            }
            String value = SDL_GetGamepadSerial(handle);
            serial = value == null ? "" : value;
        }

        String guidOf = guidText(instanceId);
        int slot = slots.connect(instanceId, guidOf, serial);
        if (slot == GamepadSlots.NONE) {
            Logger.Warn(Logger.CATEGORY_INPUT, "No free slot for the gamepad " + SDL_GetJoystickNameForID(instanceId)
                    + ": " + SLOTS + " are connected");
            if (handle != MemoryUtil.NULL)
                SDL_CloseGamepad(handle);
            return GamepadSlots.NONE;
        }

        handles[slot] = handle;
        String name = gamepad ? SDL_GetGamepadName(handle) : SDL_GetJoystickNameForID(instanceId);
        names[slot] = name == null ? "" : name;
        guids[slot] = guidOf;
        return slot;
    }

    private String guidText(int instanceId) {
        SDL_GetJoystickGUIDForID(instanceId, guid);
        SDL_GUIDToString(guid, guidText);
        return MemoryUtil.memASCII(guidText, MemoryUtil.memLengthNT1(guidText));
    }

    private void close(int slot) {
        if (handles[slot] != MemoryUtil.NULL)
            SDL_CloseGamepad(handles[slot]);
        handles[slot] = MemoryUtil.NULL;
        sensorsOn[slot] = false;
        samples[slot].reset(0);
    }

    @Override
    public boolean isPresent(int slot) {
        return !RealDevices.isIgnored() && slots.deviceAt(slot) != GamepadSlots.NONE;
    }

    @Override
    public boolean isGamepad(int slot) {
        return handles[slot] != MemoryUtil.NULL;
    }

    @Override
    public String getName(int slot) {
        return names[slot];
    }

    @Override
    public String getGuid(int slot) {
        return guids[slot];
    }

    // SDL_GamepadType in its order, GameCube (the last one) not among the models of the engine
    private static final EGamepadType[] TYPES = {
            EGamepadType.UNKNOWN, EGamepadType.STANDARD, EGamepadType.XBOX_360, EGamepadType.XBOX_ONE, EGamepadType.PS3,
            EGamepadType.PS4, EGamepadType.PS5, EGamepadType.SWITCH_PRO, EGamepadType.JOYCON_LEFT,
            EGamepadType.JOYCON_RIGHT, EGamepadType.JOYCON_PAIR
    };
    private static final EGamepadButtonLabel[] LABELS = EGamepadButtonLabel.values();

    @Override
    public EGamepadType getType(int slot) {
        if (handles[slot] == MemoryUtil.NULL)
            return EGamepadType.UNKNOWN;
        int type = SDL_GetGamepadType(handles[slot]);
        return type >= 0 && type < TYPES.length ? TYPES[type] : EGamepadType.UNKNOWN;
    }

    @Override
    public EGamepadButtonLabel getButtonLabel(int slot, int button) {
        if (handles[slot] == MemoryUtil.NULL)
            return null;
        int label = SDL_GetGamepadButtonLabel(handles[slot], button);
        return label >= 0 && label < LABELS.length ? LABELS[label] : null;
    }

    @Override
    public int capabilities(int slot) {
        long handle = handles[slot];
        if (handle == MemoryUtil.NULL)
            return 0;

        int properties = SDL_GetGamepadProperties(handle);
        int capabilities = 0;
        if (SDL_GetBooleanProperty(properties, SDL_PROP_GAMEPAD_CAP_RUMBLE_BOOLEAN, false))
            capabilities |= CAP_RUMBLE;
        if (SDL_GetBooleanProperty(properties, SDL_PROP_GAMEPAD_CAP_TRIGGER_RUMBLE_BOOLEAN, false))
            capabilities |= CAP_TRIGGER_RUMBLE;
        if (SDL_GetBooleanProperty(properties, SDL_PROP_GAMEPAD_CAP_RGB_LED_BOOLEAN, false))
            capabilities |= CAP_RGB_LED;
        if (SDL_GetBooleanProperty(properties, SDL_PROP_GAMEPAD_CAP_PLAYER_LED_BOOLEAN, false))
            capabilities |= CAP_PLAYER_LED;
        if (SDL_GamepadHasSensor(handle, SDL_SENSOR_GYRO))
            capabilities |= CAP_GYRO;
        if (SDL_GamepadHasSensor(handle, SDL_SENSOR_ACCEL))
            capabilities |= CAP_ACCEL;
        return capabilities;
    }

    @Override
    public void rumble(int slot, float low, float high, int milliseconds) {
        if (handles[slot] != MemoryUtil.NULL)
            SDL_RumbleGamepad(handles[slot], intensity(low), intensity(high), milliseconds);
    }

    @Override
    public void rumbleTriggers(int slot, float left, float right, int milliseconds) {
        if (handles[slot] != MemoryUtil.NULL)
            SDL_RumbleGamepadTriggers(handles[slot], intensity(left), intensity(right), milliseconds);
    }

    // 0 to 1 as the Uint16 of SDL (0 to 65535), in a short
    private static short intensity(float value) {
        return (short) Math.round(Math.max(0, Math.min(1, value)) * 0xFFFF);
    }

    @Override
    public void setSensorsEnabled(int slot, boolean enabled) {
        long handle = handles[slot];
        if (handle == MemoryUtil.NULL)
            return;
        if (SDL_GamepadHasSensor(handle, SDL_SENSOR_GYRO))
            SDL_SetGamepadSensorEnabled(handle, SDL_SENSOR_GYRO, enabled);
        if (SDL_GamepadHasSensor(handle, SDL_SENSOR_ACCEL))
            SDL_SetGamepadSensorEnabled(handle, SDL_SENSOR_ACCEL, enabled);
        sensorsOn[slot] = enabled;
        samples[slot].reset(enabled ? SDL_GetGamepadSensorDataRate(handle, SDL_SENSOR_GYRO) : 0);
    }

    @Override
    public boolean readSensors(int slot, float[] gyro, float[] gyroAngle, float[] accel) {
        if (!sensorsOn[slot] || RealDevices.isIgnored())
            return false;
        samples[slot].take(gyro, gyroAngle, accel);
        return true;
    }

    @Override
    public void setLight(int slot, float red, float green, float blue) {
        if (handles[slot] != MemoryUtil.NULL)
            SDL_SetGamepadLED(handles[slot], color(red), color(green), color(blue));
    }

    // 0 to 1 as an Uint8, in a byte
    private static byte color(float value) {
        return (byte) Math.round(Math.max(0, Math.min(1, value)) * 255);
    }

    @Override
    public int touchpads(int slot) {
        return handles[slot] == MemoryUtil.NULL ? 0 : Math.max(0, SDL_GetNumGamepadTouchpads(handles[slot]));
    }

    @Override
    public int touchpadFingers(int slot, int touchpad) {
        return handles[slot] == MemoryUtil.NULL ? 0
                : Math.max(0, SDL_GetNumGamepadTouchpadFingers(handles[slot], touchpad));
    }

    @Override
    public boolean readFinger(int slot, int touchpad, int fingerIndex, float[] result) {
        long handle = handles[slot];
        if (handle == MemoryUtil.NULL || RealDevices.isIgnored())
            return false;
        long address = MemoryUtil.memAddress(finger);
        // Through the addresses: nothing allocated per finger
        if (!nSDL_GetGamepadTouchpadFinger(handle, touchpad, fingerIndex, address, address + 4, address + 8,
                address + 12))
            return false;
        result[0] = finger.get(0) != 0 ? 1 : 0;
        result[1] = finger.getFloat(4);
        result[2] = finger.getFloat(8);
        result[3] = finger.getFloat(12);
        return true;
    }

    @Override
    public void setPlayerIndex(int slot, int player) {
        // -1 turns the player LED off
        if (handles[slot] != MemoryUtil.NULL)
            SDL_SetGamepadPlayerIndex(handles[slot], player == Gamepad.NO_PLAYER ? -1 : player);
    }

    @Override
    public boolean read(int slot, boolean[] buttons, float[] axes) {
        long handle = handles[slot];
        if (RealDevices.isIgnored() || handle == MemoryUtil.NULL || !SDL_GamepadConnected(handle))
            return false;

        // Same order as the engine constants
        for (int button = 0; button < Gamepad.BUTTONS; ++button)
            buttons[button] = SDL_GetGamepadButton(handle, button);

        for (int axis = 0; axis < Gamepad.AXES; ++axis) {
            // -32768 to 32767 for a stick, 0 to 32767 for a trigger
            float value = SDL_GetGamepadAxis(handle, axis) / 32767f;
            axes[axis] = Math.max(Gamepad.isTrigger(axis) ? 0 : -1, Math.min(1, value));
        }
        return true;
    }

    @Override
    public boolean addMappings(String mappings) {
        // The lines of another platform are skipped by SDL (platform field), as in a gamecontrollerdb.txt
        ByteBuffer text = MemoryUtil.memUTF8(mappings, false);
        try {
            long stream = SDL_IOFromConstMem(text);
            return stream != MemoryUtil.NULL && SDL_AddGamepadMappingsFromIO(stream, true) >= 0;
        } finally {
            MemoryUtil.memFree(text);
        }
    }

    @Override
    public void free() {
        if (unsubscribe == null)
            return;

        for (int slot = 0; slot < SLOTS; ++slot)
            close(slot);
        unsubscribe.run();
        unsubscribe = null;
        callback = null;
        freeMemory();
    }

    private void freeMemory() {
        guid.free();
        MemoryUtil.memFree(guidText);
        MemoryUtil.memFree(finger);
    }
}
