package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputsAccess;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/*
 * What the devices of a window gave to one tick, simulations included: the keyboard, the mouse, the gamepads and the
 * simulated actions and axes of each player. Read from the managers once they are updated, given back to them in place
 * of the devices by a replay: all that is above (bindings, focus, screens, GUI, console) runs as it did.
 *
 * Written as its differences from the frame of the previous tick (a tick where nothing moves is one byte), read back
 * over that frame. Main thread.
 */
final class DeviceFrame implements InputsAccess.IDeviceFrame {
    private static final int KEYS = 1;
    private static final int TYPED = 1 << 1;
    private static final int CURSOR = 1 << 2;
    private static final int BUTTONS = 1 << 3;
    private static final int SCROLL = 1 << 4;
    private static final int PADS = 1 << 5;
    private static final int SIMULATED = 1 << 6;
    private static final int FOCUS = 1 << 7;

    // Bits of a gamepad
    private static final int PAD_AXES = 1;
    private static final int PAD_SENSORS = 1 << 1;
    private static final int PAD_FINGERS = 1 << 2;
    private static final int PAD_MAPPED = 1 << 3;

    // Far above what a tick can hold: a damaged file must not fill the memory
    private static final int MAX_COUNT = 1 << 16;
    private static final int MAX_TEXT = 16 * 1024 * 1024;

    // ---- Keyboard ----
    final BitSet keys = new BitSet(KeyboardManager.KEYS);
    List<KeyEvent> keyEvents = List.of();
    String text = "";

    // ---- Mouse ----
    // Window pixels, then virtual coordinates: the window of the replay may have another size
    float windowX, windowY;
    float virtualX, virtualY;
    float deltaX, deltaY;
    boolean moved;
    boolean inView = true;
    int buttons;
    float scrollX, scrollY;

    // The main window had the focus of the system
    boolean focused = true;

    List<Pad> pads = List.of();
    List<Simulated> simulated = List.of();

    // ---- Held when the scene started, and hidden until their release (InputManager.hideHeld) ----
    final BitSet hiddenKeys = new BitSet();
    final BitSet hiddenButtons = new BitSet();
    boolean padsHidden;
    double idleSeconds;

    // A connected gamepad, real or virtual
    static final class Pad {
        int slot;
        EGamepadType type = EGamepadType.UNKNOWN;
        boolean mapped;
        String name = "";
        String guid = "";
        int player = Gamepad.NO_PLAYER;
        int buttons;
        // Before the dead zones
        final float[] axes = new float[Gamepad.AXES];
        // Speed of the gyroscope, angle of the tick, acceleration: 3 values each
        final float[] sensors = new float[9];
        // By touchpad then finger: down, x, y, pressure. Empty without touchpad
        int[] touchpads = {};
        float[] fingers = {};

        boolean isSame(Pad other) {
            return slot == other.slot && type == other.type && mapped == other.mapped && player == other.player
                    && buttons == other.buttons && name.equals(other.name) && guid.equals(other.guid)
                    && Arrays.equals(axes, other.axes) && Arrays.equals(sensors, other.sensors)
                    && Arrays.equals(touchpads, other.touchpads) && Arrays.equals(fingers, other.fingers);
        }

        void write(DataOutput out) throws IOException {
            boolean withAxes = !isZero(axes);
            boolean withSensors = !isZero(sensors);
            boolean withFingers = !isZero(fingers);
            out.writeByte(slot);
            out.writeByte((withAxes ? PAD_AXES : 0) | (withSensors ? PAD_SENSORS : 0)
                    | (withFingers ? PAD_FINGERS : 0) | (mapped ? PAD_MAPPED : 0));
            out.writeUTF(type.name());
            out.writeUTF(name);
            out.writeUTF(guid);
            out.writeShort(player);
            out.writeInt(buttons);
            out.writeByte(touchpads.length);
            for (int fingersOfPad : touchpads)
                out.writeByte(fingersOfPad);
            if (withAxes)
                writeFloats(out, axes);
            if (withSensors)
                writeFloats(out, sensors);
            if (withFingers)
                writeFloats(out, fingers);
        }

        static Pad Read(DataInput in) throws IOException {
            Pad pad = new Pad();
            pad.slot = in.readUnsignedByte();
            if (pad.slot >= GamepadManager.SLOTS)
                throw new IOException("Gamepad slot " + pad.slot);
            int parts = in.readUnsignedByte();
            pad.mapped = (parts & PAD_MAPPED) != 0;
            pad.type = TypeOf(in.readUTF());
            pad.name = in.readUTF();
            pad.guid = in.readUTF();
            pad.player = in.readShort();
            pad.buttons = in.readInt();
            int touchpads = in.readUnsignedByte();
            if (touchpads > Gamepad.MAX_TOUCHPADS)
                throw new IOException(touchpads + " touchpads");
            pad.touchpads = new int[touchpads];
            int fingers = 0;
            for (int touchpad = 0; touchpad < touchpads; ++touchpad) {
                pad.touchpads[touchpad] = in.readUnsignedByte();
                if (pad.touchpads[touchpad] > Gamepad.MAX_FINGERS)
                    throw new IOException(pad.touchpads[touchpad] + " fingers on a touchpad");
                fingers += pad.touchpads[touchpad];
            }
            pad.fingers = new float[fingers * 4];
            if ((parts & PAD_AXES) != 0)
                readFloats(in, pad.axes);
            if ((parts & PAD_SENSORS) != 0)
                readFloats(in, pad.sensors);
            if ((parts & PAD_FINGERS) != 0)
                readFloats(in, pad.fingers);
            return pad;
        }

        // A model of a later version: its labels are lost, nothing else
        private static EGamepadType TypeOf(String name) {
            for (EGamepadType type : EGamepadType.values()) {
                if (type.name().equals(name))
                    return type;
            }
            return EGamepadType.UNKNOWN;
        }
    }

    // The simulated actions and axes held by a player, by name: their index changes from a version to the next
    static final class Simulated {
        int player;
        final List<String> actions = new ArrayList<>();
        final List<String> axes = new ArrayList<>();
        final List<Float> values = new ArrayList<>();

        boolean isEmpty() { return actions.isEmpty() && axes.isEmpty(); }

        boolean isSame(Simulated other) {
            return player == other.player && actions.equals(other.actions) && axes.equals(other.axes)
                    && values.equals(other.values);
        }

        void write(DataOutput out) throws IOException {
            out.writeShort(player);
            out.writeShort(actions.size());
            for (String action : actions)
                out.writeUTF(action);
            out.writeShort(axes.size());
            for (int i = 0; i < axes.size(); ++i) {
                out.writeUTF(axes.get(i));
                out.writeFloat(values.get(i));
            }
        }

        static Simulated Read(DataInput in) throws IOException {
            Simulated simulated = new Simulated();
            simulated.player = in.readUnsignedShort();
            for (int left = in.readUnsignedShort(); left > 0; --left)
                simulated.actions.add(in.readUTF());
            for (int left = in.readUnsignedShort(); left > 0; --left) {
                simulated.axes.add(in.readUTF());
                simulated.values.add(in.readFloat());
            }
            return simulated;
        }
    }

    Pad pad(int slot) {
        for (int i = 0; i < pads.size(); ++i) {
            if (pads.get(i).slot == slot)
                return pads.get(i);
        }
        return null;
    }

    Simulated simulated(int player) {
        for (int i = 0; i < simulated.size(); ++i) {
            if (simulated.get(i).player == player)
                return simulated.get(i);
        }
        return null;
    }

    // ---- Differences ----

    @Override
    public void write(DataOutput out, InputsAccess.IDeviceFrame previous) throws IOException {
        DeviceFrame before = (DeviceFrame) previous;
        boolean typed = !keyEvents.isEmpty() || !text.isEmpty();
        boolean cursor = moved || deltaX != 0 || deltaY != 0 || inView != before.inView
                || windowX != before.windowX || windowY != before.windowY
                || virtualX != before.virtualX || virtualY != before.virtualY;
        boolean scroll = scrollX != 0 || scrollY != 0;
        boolean padsChanged = !arePadsSame(before);
        boolean simulatedChanged = !isSimulatedSame(before);

        out.writeByte((keys.equals(before.keys) ? 0 : KEYS) | (typed ? TYPED : 0) | (cursor ? CURSOR : 0)
                | (buttons == before.buttons ? 0 : BUTTONS) | (scroll ? SCROLL : 0) | (padsChanged ? PADS : 0)
                | (simulatedChanged ? SIMULATED : 0) | (focused == before.focused ? 0 : FOCUS));
        if (!keys.equals(before.keys))
            writeBits(out, keys);
        if (typed)
            writeTyped(out);
        if (cursor)
            writeCursor(out);
        if (buttons != before.buttons)
            out.writeInt(buttons);
        if (scroll) {
            out.writeFloat(scrollX);
            out.writeFloat(scrollY);
        }
        if (padsChanged) {
            out.writeByte(pads.size());
            for (Pad pad : pads)
                pad.write(out);
        }
        if (simulatedChanged) {
            out.writeShort(simulated.size());
            for (Simulated player : simulated)
                player.write(out);
        }
    }

    // Over the frame of the previous tick: what is not written stays, except what lasts one tick
    @Override
    public void read(DataInput in) throws IOException {
        int changes = in.readUnsignedByte();
        if ((changes & KEYS) != 0)
            readBits(in, keys, KeyboardManager.KEYS);
        keyEvents = List.of();
        text = "";
        if ((changes & TYPED) != 0)
            readTyped(in);
        moved = false;
        deltaX = 0;
        deltaY = 0;
        if ((changes & CURSOR) != 0)
            readCursor(in);
        if ((changes & BUTTONS) != 0)
            buttons = in.readInt();
        boolean scroll = (changes & SCROLL) != 0;
        scrollX = scroll ? in.readFloat() : 0;
        scrollY = scroll ? in.readFloat() : 0;
        if ((changes & PADS) != 0) {
            List<Pad> read = new ArrayList<>();
            for (int left = in.readUnsignedByte(); left > 0; --left)
                read.add(Pad.Read(in));
            pads = read;
        }
        if ((changes & SIMULATED) != 0) {
            List<Simulated> read = new ArrayList<>();
            for (int left = in.readUnsignedShort(); left > 0; --left)
                read.add(Simulated.Read(in));
            simulated = read;
        }
        if ((changes & FOCUS) != 0)
            focused = !focused;
    }

    // ---- The one before a take: whole ----

    @Override
    public void writeStart(DataOutput out) throws IOException {
        write(out, new DeviceFrame());
        writeBits(out, hiddenKeys);
        writeBits(out, hiddenButtons);
        out.writeBoolean(padsHidden);
        out.writeDouble(idleSeconds);
    }

    @Override
    public void readStart(DataInput in) throws IOException {
        read(in);
        readBits(in, hiddenKeys, KeyboardManager.KEYS);
        readBits(in, hiddenButtons, MouseManager.MOUSE_BUTTONS);
        padsHidden = in.readBoolean();
        idleSeconds = in.readDouble();
    }

    private boolean arePadsSame(DeviceFrame before) {
        if (pads.size() != before.pads.size())
            return false;
        for (int i = 0; i < pads.size(); ++i) {
            if (!pads.get(i).isSame(before.pads.get(i)))
                return false;
        }
        return true;
    }

    private boolean isSimulatedSame(DeviceFrame before) {
        if (simulated.size() != before.simulated.size())
            return false;
        for (int i = 0; i < simulated.size(); ++i) {
            if (!simulated.get(i).isSame(before.simulated.get(i)))
                return false;
        }
        return true;
    }

    private void writeTyped(DataOutput out) throws IOException {
        // Not writeUTF: the text pasted by an input method has no bound of 64 KiB
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        out.writeInt(utf8.length);
        out.write(utf8);
        out.writeShort(keyEvents.size());
        for (KeyEvent event : keyEvents) {
            out.writeShort(event.key());
            out.writeInt(event.scancode());
            out.writeByte(event.mods());
            out.writeBoolean(event.isRepeat());
            out.writeChar(event.letter());
            out.writeInt(event.textBefore(KeyEvent.AFTER_TEXT));
        }
    }

    private void readTyped(DataInput in) throws IOException {
        byte[] utf8 = new byte[TextLength(in.readInt())];
        in.readFully(utf8);
        text = new String(utf8, StandardCharsets.UTF_8);
        List<KeyEvent> read = new ArrayList<>();
        for (int left = in.readUnsignedShort(); left > 0; --left)
            read.add(new KeyEvent(in.readShort(), in.readInt(), in.readUnsignedByte(), in.readBoolean(),
                    in.readChar(), in.readInt()));
        keyEvents = List.copyOf(read);
    }

    private void writeCursor(DataOutput out) throws IOException {
        out.writeByte((moved ? 1 : 0) | (inView ? 2 : 0));
        out.writeFloat(windowX);
        out.writeFloat(windowY);
        out.writeFloat(virtualX);
        out.writeFloat(virtualY);
        out.writeFloat(deltaX);
        out.writeFloat(deltaY);
    }

    private void readCursor(DataInput in) throws IOException {
        int bits = in.readUnsignedByte();
        moved = (bits & 1) != 0;
        inView = (bits & 2) != 0;
        windowX = in.readFloat();
        windowY = in.readFloat();
        virtualX = in.readFloat();
        virtualY = in.readFloat();
        deltaX = in.readFloat();
        deltaY = in.readFloat();
    }

    private static void writeBits(DataOutput out, BitSet bits) throws IOException {
        out.writeShort(bits.cardinality());
        for (int bit = bits.nextSetBit(0); bit >= 0; bit = bits.nextSetBit(bit + 1))
            out.writeShort(bit);
    }

    private static void readBits(DataInput in, BitSet bits, int size) throws IOException {
        bits.clear();
        for (int left = in.readUnsignedShort(); left > 0; --left) {
            int bit = in.readUnsignedShort();
            if (bit >= size)
                throw new IOException("Key or button " + bit);
            bits.set(bit);
        }
    }

    private static void writeFloats(DataOutput out, float[] values) throws IOException {
        for (float value : values)
            out.writeFloat(value);
    }

    private static void readFloats(DataInput in, float[] values) throws IOException {
        for (int i = 0; i < values.length; ++i)
            values[i] = in.readFloat();
    }

    private static boolean isZero(float[] values) {
        for (float value : values) {
            if (value != 0)
                return false;
        }
        return true;
    }

    private static int TextLength(int bytes) throws IOException {
        if (bytes < 0 || bytes > MAX_TEXT)
            throw new IOException("Text of " + bytes + " bytes");
        return bytes;
    }

    private static int Count(int count) throws IOException {
        if (count < 0 || count > MAX_COUNT)
            throw new IOException("Length " + count);
        return count;
    }
}
