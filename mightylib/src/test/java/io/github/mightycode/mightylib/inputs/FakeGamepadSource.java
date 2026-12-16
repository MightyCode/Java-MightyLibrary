package io.github.mightycode.mightylib.inputs;

import java.util.HashMap;
import java.util.Map;

// Gamepads plugged by the test, in the format of the engine (triggers from 0 to 1)
class FakeGamepadSource implements IGamepadSource {
    final Map<Integer, boolean[]> buttons = new HashMap<>();
    final Map<Integer, float[]> axes = new HashMap<>();
    final Map<Integer, Boolean> mapped = new HashMap<>();
    IConnectionCallback callback;

    void plug(int id, boolean isMapped) {
        buttons.put(id, new boolean[Gamepad.BUTTONS]);
        axes.put(id, new float[Gamepad.AXES]);
        mapped.put(id, isMapped);
        if (callback != null)
            callback.changed(id, true);
    }

    void unplug(int id) {
        buttons.remove(id);
        axes.remove(id);
        mapped.remove(id);
        if (callback != null)
            callback.changed(id, false);
    }

    @Override public EGamepadBackend backend() { return EGamepadBackend.SDL; }
    // Model of each plugged pad, UNKNOWN by default
    final Map<Integer, EGamepadType> types = new HashMap<>();
    // Every player index sent, "slot:player"
    final java.util.List<String> playerIndices = new java.util.ArrayList<>();

    // Capabilities of each plugged pad (IGamepadSource.CAP_*), none by default
    final Map<Integer, Integer> capabilities = new HashMap<>();
    // Every rumble sent: "slot motors|triggers a b ms"
    final java.util.List<String> rumbles = new java.util.ArrayList<>();

    @Override public int capabilities(int id) { return capabilities.getOrDefault(id, 0); }
    @Override public void rumble(int id, float low, float high, int milliseconds) {
        rumbles.add(id + " motors " + low + " " + high + " " + milliseconds);
    }
    @Override public void rumbleTriggers(int id, float left, float right, int milliseconds) {
        rumbles.add(id + " triggers " + left + " " + right + " " + milliseconds);
    }
    // Sensors: what the pad sends at the next read (gyro speed, angle, acceleration), the reads and the switches
    final Map<Integer, float[]> sensorValues = new HashMap<>();
    int sensorReads;
    final java.util.List<String> sensorSwitches = new java.util.ArrayList<>();

    @Override public void setSensorsEnabled(int id, boolean enabled) { sensorSwitches.add(id + " " + enabled); }
    @Override public boolean readSensors(int id, float[] gyro, float[] gyroAngle, float[] accel) {
        ++sensorReads;
        float[] values = sensorValues.get(id);
        if (values == null)
            return false;
        System.arraycopy(values, 0, gyro, 0, 3);
        System.arraycopy(values, 3, gyroAngle, 0, 3);
        System.arraycopy(values, 6, accel, 0, 3);
        return true;
    }
    // Lights sent "slot r g b"; touchpads: fingers of each pad of a slot, fingers down "slot pad finger" -> {x, y}
    final java.util.List<String> lights = new java.util.ArrayList<>();
    final Map<Integer, int[]> touchpads = new HashMap<>();
    final Map<String, float[]> fingersDown = new HashMap<>();

    @Override public void setLight(int id, float red, float green, float blue) {
        lights.add(id + " " + red + " " + green + " " + blue);
    }
    @Override public int touchpads(int id) { return touchpads.containsKey(id) ? touchpads.get(id).length : 0; }
    @Override public int touchpadFingers(int id, int pad) { return touchpads.get(id)[pad]; }
    @Override public boolean readFinger(int id, int pad, int finger, float[] result) {
        float[] place = fingersDown.get(id + " " + pad + " " + finger);
        result[0] = place == null ? 0 : 1;
        result[1] = place == null ? 0 : place[0];
        result[2] = place == null ? 0 : place[1];
        result[3] = place == null ? 0 : 0.5f;
        return true;
    }
    @Override public EGamepadType getType(int id) { return types.getOrDefault(id, EGamepadType.UNKNOWN); }
    @Override public void setPlayerIndex(int id, int player) { playerIndices.add(id + ":" + player); }
    @Override public void setConnectionCallback(IConnectionCallback callback) { this.callback = callback; }
    @Override public boolean isPresent(int id) { return buttons.containsKey(id); }
    @Override public boolean isGamepad(int id) { return mapped.getOrDefault(id, false); }
    @Override public String getName(int id) { return "Fake " + id; }
    @Override public String getGuid(int id) { return "guid" + id; }
    final java.util.List<String> addedMappings = new java.util.ArrayList<>();

    @Override public boolean addMappings(String mappings) { addedMappings.add(mappings); return !mappings.isEmpty(); }
    @Override public void free() { callback = null; }

    @Override
    public boolean read(int id, boolean[] outButtons, float[] outAxes) {
        if (!buttons.containsKey(id) || !mapped.get(id))
            return false;
        System.arraycopy(buttons.get(id), 0, outButtons, 0, Gamepad.BUTTONS);
        System.arraycopy(axes.get(id), 0, outAxes, 0, Gamepad.AXES);
        return true;
    }
}
