package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.internal.InputSimulation;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * State of one gamepad slot, seen by a whole tick (computed by GamepadManager.updateInputs, at its start).
 * Buttons and axes are the constants of this class ({@link #BUTTON_SOUTH}, {@link #AXIS_LEFT_X}...), the same for
 * every pad (mapping of SDL_GameControllerDB): the face buttons are named by their position, not by what is printed
 * on them.
 * Sticks : -1 to 1, y positive downward (like the window coordinates), radial dead zone applied.
 * Triggers : 0 (released) to 1 (fully pressed), dead zone applied.
 * Main thread only.
 */
public final class Gamepad implements IInputDevice {
    // The order of the buttons and axes of SDL3 (SDL_GAMEPAD_BUTTON_*, SDL_GAMEPAD_AXIS_*), so that the SDL source
    // copies them; another source translates its own order

    /** Bottom face button: A on an Xbox pad, B on a Nintendo pad, cross on a PlayStation pad. */
    public static final int BUTTON_SOUTH = 0;
    /** Right face button: B on an Xbox pad, A on a Nintendo pad, circle on a PlayStation pad. */
    public static final int BUTTON_EAST = 1;
    /** Left face button: X on an Xbox pad, Y on a Nintendo pad, square on a PlayStation pad. */
    public static final int BUTTON_WEST = 2;
    /** Top face button: Y on an Xbox pad, X on a Nintendo pad, triangle on a PlayStation pad. */
    public static final int BUTTON_NORTH = 3;
    public static final int BUTTON_BACK = 4;
    public static final int BUTTON_GUIDE = 5;
    public static final int BUTTON_START = 6;
    public static final int BUTTON_LEFT_STICK = 7;
    public static final int BUTTON_RIGHT_STICK = 8;
    public static final int BUTTON_LEFT_SHOULDER = 9;
    public static final int BUTTON_RIGHT_SHOULDER = 10;
    public static final int BUTTON_DPAD_UP = 11;
    public static final int BUTTON_DPAD_DOWN = 12;
    public static final int BUTTON_DPAD_LEFT = 13;
    public static final int BUTTON_DPAD_RIGHT = 14;
    /** Extra button of some pads: share (Xbox Series), microphone (DualSense), capture (Switch Pro). */
    public static final int BUTTON_MISC_1 = 15;
    /** Back paddles of some pads (Xbox Elite, PS5 Edge...), upper (1) and lower (2). */
    public static final int BUTTON_RIGHT_PADDLE_1 = 16;
    public static final int BUTTON_LEFT_PADDLE_1 = 17;
    public static final int BUTTON_RIGHT_PADDLE_2 = 18;
    public static final int BUTTON_LEFT_PADDLE_2 = 19;
    /** Click of the touchpad (PlayStation pads). */
    public static final int BUTTON_TOUCHPAD = 20;
    public static final int BUTTON_MISC_2 = 21;
    public static final int BUTTON_MISC_3 = 22;
    public static final int BUTTON_MISC_4 = 23;
    public static final int BUTTON_MISC_5 = 24;
    public static final int BUTTON_MISC_6 = 25;
    /** Number of buttons: the ids go from 0 to BUTTONS - 1. */
    public static final int BUTTONS = 26;

    public static final int AXIS_LEFT_X = 0;
    public static final int AXIS_LEFT_Y = 1;
    public static final int AXIS_RIGHT_X = 2;
    public static final int AXIS_RIGHT_Y = 3;
    public static final int AXIS_LEFT_TRIGGER = 4;
    public static final int AXIS_RIGHT_TRIGGER = 5;
    /** Number of axes: the ids go from 0 to AXES - 1. */
    public static final int AXES = 6;

    public static final float DEFAULT_STICK_DEAD_ZONE = 0.2f;
    public static final float DEFAULT_TRIGGER_DEAD_ZONE = 0.1f;

    // No player assigned
    public static final int NO_PLAYER = -1;

    // Names of the BUTTON_ / AXIS_ constants without their prefix, indexed by id
    private static final String[] BUTTON_NAMES = {
            "SOUTH", "EAST", "WEST", "NORTH", "BACK", "GUIDE", "START", "LEFT_STICK", "RIGHT_STICK",
            "LEFT_SHOULDER", "RIGHT_SHOULDER", "DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT", "MISC_1",
            "RIGHT_PADDLE_1", "LEFT_PADDLE_1", "RIGHT_PADDLE_2", "LEFT_PADDLE_2", "TOUCHPAD",
            "MISC_2", "MISC_3", "MISC_4", "MISC_5", "MISC_6"
    };
    private static final String[] AXIS_NAMES = {
            "LEFT_X", "LEFT_Y", "RIGHT_X", "RIGHT_Y", "LEFT_TRIGGER", "RIGHT_TRIGGER"
    };

    public static String buttonName(int button) {
        return BUTTON_NAMES[checkButton(button)];
    }

    public static String axisName(int axis) {
        return AXIS_NAMES[checkAxis(axis)];
    }

    // Every name accepted by parseButton
    public static List<String> buttonNames() {
        return Collections.unmodifiableList(Arrays.asList(BUTTON_NAMES));
    }

    public static List<String> axisNames() {
        return Collections.unmodifiableList(Arrays.asList(AXIS_NAMES));
    }

    /**
     * The label of a button on a model when the gamepad does not tell it (GLFW, virtual gamepads): the labels of an
     * Xbox pad for the models without their own; {@link EGamepadButtonLabel#UNKNOWN} for a button that is not a face
     * button and for a lone Joy-Con.
     */
    public static EGamepadButtonLabel buttonLabel(EGamepadType type, int button) {
        checkButton(button);
        if (button > BUTTON_NORTH)
            return EGamepadButtonLabel.UNKNOWN;

        switch (type) {
            case PS3:
            case PS4:
            case PS5:
                return PLAYSTATION_LABELS[button];
            case SWITCH_PRO:
            case JOYCON_PAIR:
                return NINTENDO_LABELS[button];
            case JOYCON_LEFT:
            case JOYCON_RIGHT:
                return EGamepadButtonLabel.UNKNOWN;
            default:
                return XBOX_LABELS[button];
        }
    }

    /**
     * The English name of a button on a model, for a help text or a binding screen: "Cross", "Options" on a PS5 pad,
     * "Menu" on an Xbox pad, "+" on a Nintendo pad. Never empty: the usual name ("Start") for a model that has no other
     * or is not known.
     */
    public static String buttonText(EGamepadType type, int button) {
        return GamepadTexts.OfButton(type, buttonLabel(type, button), button);
    }

    /**
     * The English name of a trigger or of a stick on a model: "R2", "RT", "ZR"; the same for the two axes of a stick
     * ("Left stick"). Never empty: the usual name ("Right trigger") for a model that is not known.
     */
    public static String axisText(EGamepadType type, int axis) {
        return GamepadTexts.OfAxis(type, checkAxis(axis));
    }

    /**
     * The English name of an axis pushed in a direction on a model: "Left stick up", "Right stick left"; a trigger keeps
     * its name ("RT").
     * @param direction {@link InputGamepadAxis#POSITIVE} (right, down) or {@link InputGamepadAxis#NEGATIVE} (left, up)
     * @throws IllegalArgumentException for another direction
     */
    public static String axisText(EGamepadType type, int axis, int direction) {
        if (direction != InputGamepadAxis.POSITIVE && direction != InputGamepadAxis.NEGATIVE)
            throw new IllegalArgumentException("Direction must be POSITIVE or NEGATIVE : " + direction);
        return GamepadTexts.OfAxis(type, checkAxis(axis), direction);
    }

    // Labels of SOUTH, EAST, WEST, NORTH
    private static final EGamepadButtonLabel[] XBOX_LABELS = {
            EGamepadButtonLabel.A, EGamepadButtonLabel.B, EGamepadButtonLabel.X, EGamepadButtonLabel.Y
    };
    private static final EGamepadButtonLabel[] NINTENDO_LABELS = {
            EGamepadButtonLabel.B, EGamepadButtonLabel.A, EGamepadButtonLabel.Y, EGamepadButtonLabel.X
    };
    private static final EGamepadButtonLabel[] PLAYSTATION_LABELS = {
            EGamepadButtonLabel.CROSS, EGamepadButtonLabel.CIRCLE, EGamepadButtonLabel.SQUARE, EGamepadButtonLabel.TRIANGLE
    };

    // Name of buttonName (case-insensitive) or the id
    public static int parseButton(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        for (int button = 0; button < BUTTONS; ++button) {
            if (BUTTON_NAMES[button].equals(upper))
                return button;
        }

        try {
            return checkButton(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unknown gamepad button ->" + text + "<-, use one of " + String.join(", ", BUTTON_NAMES));
        }
    }

    // Name of axisName (case-insensitive) or the id
    public static int parseAxis(String text) {
        String upper = text.toUpperCase(Locale.ROOT);
        for (int axis = 0; axis < AXES; ++axis) {
            if (AXIS_NAMES[axis].equals(upper))
                return axis;
        }

        try {
            return checkAxis(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Unknown gamepad axis ->" + text + "<-, use one of " + String.join(", ", AXIS_NAMES));
        }
    }

    private final int id;
    private final boolean virtual;

    private boolean connected;
    private boolean connectedThisTick;
    // How many times a pad was connected here: its names may be those of another model
    private int connections;
    private boolean disconnectedThisTick;
    private String name;
    private String guid;
    // False for a joystick without a gamepad mapping : it is connected but reports nothing
    private boolean mapped;
    private EGamepadType type = EGamepadType.UNKNOWN;
    // Label of each button, of the last connection
    private final EGamepadButtonLabel[] labels = new EGamepadButtonLabel[BUTTONS];
    // IGamepadSource.CAP_* of the last connection (a virtual gamepad can do everything)
    private int capabilities;

    // Rumble effects, their output of the tick (GamepadRumble.LOW...) and what was last sent to the pad
    final GamepadRumble rumble = new GamepadRumble();
    final float[] rumbleOutput = new float[GamepadRumble.OUTPUTS];
    final float[] rumbleSent = new float[GamepadRumble.OUTPUTS];
    // Seconds since the motors, the triggers were last sent
    float motorsSentAgo;
    float triggersSentAgo;

    // Sensors asked on, and on at the source; values of the tick (x, y, z)
    boolean sensorsRequested;
    boolean sensorsApplied;
    final float[] gyro = new float[3];
    final float[] gyroDelta = new float[3];
    final float[] accel = new float[3];
    // Color of the light, NaN in red while none is set; sent again at each connection
    final float[] light = {Float.NaN, 0, 0};
    boolean lightToSend;

    // Touchpads: their number and finger places for this connection, and each finger of the tick
    // {down, x, y, pressure}, at most MAX_TOUCHPADS x MAX_FINGERS
    static final int MAX_TOUCHPADS = 2;
    static final int MAX_FINGERS = 4;
    int touchpads;
    final int[] touchpadFingers = new int[MAX_TOUCHPADS];
    final float[][][] fingers = new float[MAX_TOUCHPADS][MAX_FINGERS][4];
    private final float[][][] simulatedFingers = new float[MAX_TOUCHPADS][MAX_FINGERS][3];
    private final int[][] simulatedFingerTicks = new int[MAX_TOUCHPADS][MAX_FINGERS];

    // Simulated sensors: values and ticks left (0 when not simulated)
    private final float[] simulatedGyro = new float[3];
    private final float[] simulatedAccel = new float[3];
    private int simulatedGyroTicks;
    private int simulatedAccelTicks;

    int player;

    private final boolean[] buttons = new boolean[BUTTONS];
    private final boolean[] oldButtons = new boolean[BUTTONS];
    // Axes after the dead zones
    private final float[] axes = new float[AXES];
    private final float[] oldAxes = new float[AXES];

    private float stickDeadZone = DEFAULT_STICK_DEAD_ZONE;
    private float triggerDeadZone = DEFAULT_TRIGGER_DEAD_ZONE;

    // Simulated buttons and axes (commands, scripts, virtual gamepads), applied at the next update
    private final InputSimulation buttonSimulation = new InputSimulation();
    private final InputSimulation axisSimulation = new InputSimulation();
    private final Map<Integer, Float> pendingAxisValues = new HashMap<>();
    private final float[] simulatedAxisValues = new float[AXES];
    // Axes before the dead zones, reused by each update
    private final float[] source = new float[AXES];

    Gamepad(int id, boolean virtual) {
        this.id = id;
        this.virtual = virtual;
        this.player = NO_PLAYER;
        this.name = "";
        this.guid = "";
        Arrays.fill(labels, EGamepadButtonLabel.UNKNOWN);
    }

    // Id of the slot : below GamepadManager.REAL_SLOTS for a real gamepad, above for a virtual one
    public int getId() { return id; }
    public boolean isVirtual() { return virtual; }

    public boolean isConnected() { return connected; }
    public boolean connectedThisTick() { return connectedThisTick; }
    public boolean disconnectedThisTick() { return disconnectedThisTick; }
    int connections() { return connections; }
    public boolean isMapped() { return mapped; }
    public String getName() { return name; }
    public String getGuid() { return guid; }

    /** Model of the gamepad, of its last connection ({@link EGamepadType#UNKNOWN} through GLFW). */
    public EGamepadType getType() { return type; }

    /**
     * What is printed on the button of this gamepad ({@link #BUTTON_SOUTH} is A on an Xbox pad, B on a Nintendo pad):
     * to show the right prompt. {@link EGamepadButtonLabel#UNKNOWN} for a button that is not a face button.
     */
    public EGamepadButtonLabel buttonLabel(int button) {
        return labels[checkButton(button)];
    }

    /**
     * The English name of the button on this gamepad, by its label and its model ({@link #buttonText(EGamepadType, int)}
     * for a model): "press Cross to start".
     */
    public String buttonText(int button) {
        return GamepadTexts.OfButton(type, buttonLabel(button), button);
    }

    /** The English name of the trigger or of the stick on this gamepad ({@link #axisText(EGamepadType, int)}). */
    public String axisText(int axis) { return axisText(type, axis); }

    /**
     * The English name of the axis pushed in a direction on this gamepad
     * ({@link #axisText(EGamepadType, int, int)}).
     */
    public String axisText(int axis, int direction) { return axisText(type, axis, direction); }

    // Player of the gamepad, NO_PLAYER if none
    public int getPlayer() { return player; }

    public float getStickDeadZone() { return stickDeadZone; }
    public float getTriggerDeadZone() { return triggerDeadZone; }

    public Gamepad setStickDeadZone(float deadZone) {
        stickDeadZone = checkDeadZone(deadZone);
        return this;
    }

    public Gamepad setTriggerDeadZone(float deadZone) {
        triggerDeadZone = checkDeadZone(deadZone);
        return this;
    }

    private static float checkDeadZone(float deadZone) {
        if (deadZone < 0 || deadZone >= 1)
            throw new IllegalArgumentException("Dead zone must be in [0, 1[ : " + deadZone);
        return deadZone;
    }

    // Called by the manager when the connection is known, the state applies from the next update
    void connect(String name, String guid, boolean mapped, EGamepadType type) {
        this.connected = true;
        this.connectedThisTick = true;
        ++connections;
        this.name = name == null ? "" : name;
        this.guid = guid == null ? "" : guid;
        this.mapped = mapped;
        this.type = type == null ? EGamepadType.UNKNOWN : type;
        for (int button = 0; button < BUTTONS; ++button)
            labels[button] = buttonLabel(this.type, button);
    }

    void setCapabilities(int capabilities) {
        this.capabilities = capabilities;
    }

    boolean hasCapability(int capability) {
        return virtual || (capabilities & capability) != 0;
    }

    // The label given by the source for a button, over the one of the model; null keeps it
    void setButtonLabel(int button, EGamepadButtonLabel label) {
        if (label != null)
            labels[button] = label;
    }

    void disconnect() {
        connected = false;
        disconnectedThisTick = true;
        // The effects of a pad that left end with it: none plays when it comes back
        rumble.clear();
        sensorsApplied = false;
        clearSensors();
        clearFingers();
        // Given again to the pad when it comes back
        lightToSend = !Float.isNaN(light[0]);
        Arrays.fill(rumbleOutput, 0);
        Arrays.fill(rumbleSent, 0);
    }

    // End of the tick : connection flags last one tick
    void clearConnectionFlags() {
        connectedThisTick = false;
        disconnectedThisTick = false;
    }

    /**
     * Compute the state of the next tick.
     * @param rawButtons buttons read from the device, null if nothing is read (disconnected, unmapped, virtual)
     * @param rawAxes axes read from the device (sticks from -1 to 1, triggers from 0 to 1), null if nothing is read
     */
    void update(boolean[] rawButtons, float[] rawAxes) {
        System.arraycopy(buttons, 0, oldButtons, 0, BUTTONS);
        System.arraycopy(axes, 0, oldAxes, 0, AXES);

        buttonSimulation.update();
        axisSimulation.update();
        // Guarded: an iterator per tick and per pad otherwise, for the rare tick that sets a simulated axis
        if (!pendingAxisValues.isEmpty()) {
            for (Map.Entry<Integer, Float> pending : pendingAxisValues.entrySet())
                simulatedAxisValues[pending.getKey()] = pending.getValue();
            pendingAxisValues.clear();
        }

        boolean readable = connected && rawButtons != null && rawAxes != null;
        for (int button = 0; button < BUTTONS; ++button)
            buttons[button] = (readable && rawButtons[button]) || buttonSimulation.getState(button);

        if (readable)
            System.arraycopy(rawAxes, 0, source, 0, AXES);
        else
            Arrays.fill(source, 0);

        // Simulated values replace the real ones
        for (int axis = 0; axis < AXES; ++axis) {
            if (axisSimulation.getState(axis))
                source[axis] = simulatedAxisValues[axis];
        }

        applyStickDeadZone(source, AXIS_LEFT_X, AXIS_LEFT_Y);
        applyStickDeadZone(source, AXIS_RIGHT_X, AXIS_RIGHT_Y);
        axes[AXIS_LEFT_TRIGGER] = applyTriggerDeadZone(source[AXIS_LEFT_TRIGGER]);
        axes[AXIS_RIGHT_TRIGGER] = applyTriggerDeadZone(source[AXIS_RIGHT_TRIGGER]);
    }

    // ---- Replay ----

    void capture(DeviceFrame.Pad pad) {
        pad.slot = id;
        pad.type = type;
        pad.mapped = mapped;
        pad.name = name;
        pad.guid = guid;
        pad.player = player;
        for (int button = 0; button < BUTTONS; ++button)
            pad.buttons |= buttons[button] ? 1 << button : 0;
        System.arraycopy(source, 0, pad.axes, 0, AXES);
        System.arraycopy(gyro, 0, pad.sensors, 0, 3);
        System.arraycopy(gyroDelta, 0, pad.sensors, 3, 3);
        System.arraycopy(accel, 0, pad.sensors, 6, 3);

        int count = 0;
        for (int touchpad = 0; touchpad < touchpads; ++touchpad)
            count += touchpadFingers[touchpad];
        pad.touchpads = Arrays.copyOf(touchpadFingers, touchpads);
        pad.fingers = new float[count * 4];
        int at = 0;
        for (int touchpad = 0; touchpad < touchpads; ++touchpad) {
            for (int finger = 0; finger < touchpadFingers[touchpad]; ++finger, at += 4)
                System.arraycopy(fingers[touchpad][finger], 0, pad.fingers, at, 4);
        }
    }

    // The tick of a recording, simulations included: what is simulated meanwhile is dropped
    void replay(DeviceFrame.Pad pad) {
        buttonSimulation.releaseAll();
        axisSimulation.releaseAll();
        pendingAxisValues.clear();
        boolean[] pressed = new boolean[BUTTONS];
        for (int button = 0; button < BUTTONS; ++button)
            pressed[button] = (pad.buttons & 1 << button) != 0;
        update(pressed, pad.axes);

        System.arraycopy(pad.sensors, 0, gyro, 0, 3);
        System.arraycopy(pad.sensors, 3, gyroDelta, 0, 3);
        System.arraycopy(pad.sensors, 6, accel, 0, 3);
        clearFingers();
        int at = 0;
        for (int touchpad = 0; touchpad < Math.min(touchpads, pad.touchpads.length); ++touchpad) {
            for (int finger = 0; finger < pad.touchpads[touchpad]; ++finger, at += 4)
                System.arraycopy(pad.fingers, at, fingers[touchpad][finger], 0, 4);
        }
    }

    // Radial dead zone, the rest rescaled to start from 0 : no jump at the border, diagonals kept
    private void applyStickDeadZone(float[] source, int axisX, int axisY) {
        float x = source[axisX];
        float y = source[axisY];
        float length = (float) Math.sqrt(x * x + y * y);

        if (length <= stickDeadZone) {
            axes[axisX] = 0;
            axes[axisY] = 0;
            return;
        }

        float scaled = Math.min(1, (length - stickDeadZone) / (1 - stickDeadZone));
        axes[axisX] = x / length * scaled;
        axes[axisY] = y / length * scaled;
    }

    // Trigger from 0 to 1, the dead zone removed
    private float applyTriggerDeadZone(float raw) {
        float value = Math.max(0, Math.min(1, raw));
        if (value <= triggerDeadZone)
            return 0;

        return (value - triggerDeadZone) / (1 - triggerDeadZone);
    }

    public static boolean isTrigger(int axis) {
        return axis == AXIS_LEFT_TRIGGER || axis == AXIS_RIGHT_TRIGGER;
    }

    public boolean getButton(int button) {
        return buttons[checkButton(button)];
    }

    public boolean buttonPressed(int button) {
        checkButton(button);
        return buttons[button] && !oldButtons[button];
    }

    public boolean buttonReleased(int button) {
        checkButton(button);
        return !buttons[button] && oldButtons[button];
    }

    // Held at the previous tick
    boolean oldButton(int button) { return oldButtons[button]; }

    public float getAxis(int axis) {
        return axes[checkAxis(axis)];
    }

    public float getOldAxis(int axis) {
        return oldAxes[checkAxis(axis)];
    }

    public Vector2f getLeftStick(Vector2f result) {
        return result.set(axes[AXIS_LEFT_X], axes[AXIS_LEFT_Y]);
    }

    public Vector2f getRightStick(Vector2f result) {
        return result.set(axes[AXIS_RIGHT_X], axes[AXIS_RIGHT_Y]);
    }

    // True if any button is held or any axis is out of its dead zone : "press any button to join"
    public boolean isAnyInputActive() {
        for (boolean button : buttons) {
            if (button)
                return true;
        }

        for (float axis : axes) {
            if (axis != 0)
                return true;
        }

        return false;
    }

    public boolean anyButtonPressed() {
        for (int button = 0; button < BUTTONS; ++button) {
            if (buttons[button] && !oldButtons[button])
                return true;
        }

        return false;
    }

    // ---- Rumble ----

    /** True when the pad has rumble motors (SDL tells it; never through GLFW; always for a virtual gamepad). */
    public boolean canRumble() {
        return connected && hasCapability(IGamepadSource.CAP_RUMBLE);
    }

    /** True when the triggers of the pad rumble on their own (Xbox One and Series pads; always for a virtual gamepad). */
    public boolean canRumbleTriggers() {
        return connected && hasCapability(IGamepadSource.CAP_TRIGGER_RUMBLE);
    }

    /**
     * Rumbles the two motors at a constant intensity for a duration of engine time, from the next tick. Several effects
     * play at once: each motor takes the strongest one. The rumble stops when no window of the engine has the focus,
     * while {@code GamepadManager.pauseRumble} holds and when the pad leaves.
     *
     * @param low intensity of the low frequency motor (the left one, heavy), 0 to 1
     * @param high intensity of the high frequency motor (the right one, light), 0 to 1
     * @param seconds duration, above 0
     * @return the handle of the effect (for {@link #stopRumble(int)}), 0 when the pad cannot rumble or is not connected
     * @throws IllegalArgumentException for an intensity outside 0 to 1 or a duration not above 0
     */
    public int rumble(float low, float high, float seconds) {
        return rumble(low, high, seconds, 0);
    }

    /**
     * The same, with a linear fade to 0 over the last {@code fade} seconds of the effect (0 to {@code seconds}): an
     * explosion that dies out.
     */
    public int rumble(float low, float high, float seconds, float fade) {
        GamepadRumble.Check(low, high, seconds, fade);
        return canRumble() ? rumble.add(false, low, high, seconds, fade) : 0;
    }

    /**
     * Rumbles the motors of the triggers (left and right, 0 to 1) for a duration of engine time: the same rules as
     * {@link #rumble(float, float, float)}.
     *
     * @return the handle of the effect, 0 when the triggers of the pad cannot rumble
     */
    public int rumbleTriggers(float left, float right, float seconds) {
        return rumbleTriggers(left, right, seconds, 0);
    }

    /** The same, with a linear fade to 0 over the last {@code fade} seconds of the effect. */
    public int rumbleTriggers(float left, float right, float seconds, float fade) {
        GamepadRumble.Check(left, right, seconds, fade);
        return canRumbleTriggers() ? rumble.add(true, left, right, seconds, fade) : 0;
    }

    /** Stops one effect from the next tick; false when it already ended (or for 0). */
    public boolean stopRumble(int handle) {
        return rumble.stop(handle);
    }

    /** Stops every effect of this gamepad from the next tick. */
    public void stopRumble() {
        rumble.clear();
    }

    /** True while the effect plays (paused or silenced by the focus included). */
    public boolean isRumbling(int handle) {
        return rumble.isPlaying(handle);
    }

    /** Intensity sent this tick to the low frequency motor, 0 to 1: the strongest effect, scaled, 0 when silenced. */
    public float getRumbleLow() { return rumbleOutput[GamepadRumble.LOW]; }

    /** Intensity sent this tick to the high frequency motor, 0 to 1. */
    public float getRumbleHigh() { return rumbleOutput[GamepadRumble.HIGH]; }

    /** Intensity sent this tick to the motor of the left trigger, 0 to 1. */
    public float getRumbleLeftTrigger() { return rumbleOutput[GamepadRumble.LEFT_TRIGGER]; }

    /** Intensity sent this tick to the motor of the right trigger, 0 to 1. */
    public float getRumbleRightTrigger() { return rumbleOutput[GamepadRumble.RIGHT_TRIGGER]; }

    // ---- Motion sensors ----

    /** True when the pad has this sensor (SDL tells it; never through GLFW; always for a virtual gamepad). */
    public boolean hasSensor(EGamepadSensor sensor) {
        int capability = sensor == EGamepadSensor.GYRO ? IGamepadSource.CAP_GYRO : IGamepadSource.CAP_ACCEL;
        return connected && hasCapability(capability);
    }

    /**
     * Turns the gyroscope and the accelerometer of this pad on or off from the next tick (off by default: they cost
     * battery and samples). Kept when the pad reconnects.
     */
    public void setSensorsEnabled(boolean enabled) {
        sensorsRequested = enabled;
    }

    public boolean isSensorsEnabled() { return sensorsRequested; }

    /**
     * Rotation speed of the last sample of the gyroscope, radians per second around x (pitch), y (yaw) and z (roll):
     * the frame of {@link EGyroAxis}. 0 when off.
     */
    public Vector3f getGyro(Vector3f result) {
        return result.set(gyro[0], gyro[1], gyro[2]);
    }

    /**
     * Angle the pad turned during the last tick, in radians around x, y, z: the sum of every sample received (speed
     * times the interval to the previous sample), so that no rotation is lost. What aiming with the gyroscope uses.
     */
    public Vector3f getGyroDelta(Vector3f result) {
        return result.set(gyroDelta[0], gyroDelta[1], gyroDelta[2]);
    }

    /** The angle of the last tick around one axis, in radians ({@link #getGyroDelta}). */
    public float getGyroDelta(EGyroAxis axis) {
        return gyroDelta[axis.ordinal()];
    }

    /** Acceleration of the last sample, meters per second squared on x, y, z (gravity included: about 9.8 down). */
    public Vector3f getAccel(Vector3f result) {
        return result.set(accel[0], accel[1], accel[2]);
    }

    /**
     * Simulates the gyroscope at a rotation speed (radians per second) during a number of ticks from the next one,
     * whether the sensors are on or not: the angle of each tick is the speed times its duration.
     */
    public void simulateGyro(float x, float y, float z, int ticks) {
        checkTicks(ticks);
        simulatedGyro[0] = x;
        simulatedGyro[1] = y;
        simulatedGyro[2] = z;
        simulatedGyroTicks = ticks;
    }

    /** Simulates the accelerometer (meters per second squared) during a number of ticks from the next one. */
    public void simulateAccel(float x, float y, float z, int ticks) {
        checkTicks(ticks);
        simulatedAccel[0] = x;
        simulatedAccel[1] = y;
        simulatedAccel[2] = z;
        simulatedAccelTicks = ticks;
    }

    private static void checkTicks(int ticks) {
        if (ticks < 1)
            throw new IllegalArgumentException("Number of ticks must be at least 1 : " + ticks);
    }

    // The simulated values over the read ones, for the tick that starts (deltaSeconds: its duration)
    void applySensorSimulation(float deltaSeconds) {
        if (simulatedGyroTicks > 0) {
            --simulatedGyroTicks;
            for (int i = 0; i < 3; ++i) {
                gyro[i] = simulatedGyro[i];
                gyroDelta[i] = simulatedGyro[i] * deltaSeconds;
            }
        }
        if (simulatedAccelTicks > 0) {
            --simulatedAccelTicks;
            System.arraycopy(simulatedAccel, 0, accel, 0, 3);
        }
    }

    void clearSensors() {
        Arrays.fill(gyro, 0);
        Arrays.fill(gyroDelta, 0);
        Arrays.fill(accel, 0);
    }

    // ---- Light ----

    /** True when the pad has a color light (DualShock 4, DualSense; always for a virtual gamepad). */
    public boolean hasLight() {
        return connected && hasCapability(IGamepadSource.CAP_RGB_LED);
    }

    /**
     * Color of the light of the pad from the next tick, each channel 0 to 1: kept and given again when the pad
     * reconnects. Nothing happens on a pad without light.
     * @throws IllegalArgumentException for a channel outside 0 to 1
     */
    public void setLightColor(float red, float green, float blue) {
        if (!(red >= 0 && red <= 1) || !(green >= 0 && green <= 1) || !(blue >= 0 && blue <= 1))
            throw new IllegalArgumentException("Light channels must be between 0 and 1 : " + red + ", " + green
                    + ", " + blue);
        light[0] = red;
        light[1] = green;
        light[2] = blue;
        lightToSend = true;
    }

    /** The color given by {@link #setLightColor}, in x, y, z; false (result unchanged) while none was given. */
    public boolean getLightColor(Vector3f result) {
        if (Float.isNaN(light[0]))
            return false;
        result.set(light[0], light[1], light[2]);
        return true;
    }

    // ---- Touchpad ----

    /** Number of touchpads (PlayStation pads: 1; a virtual gamepad: 1; 0 without). Its click is BUTTON_TOUCHPAD. */
    public int touchpads() {
        return connected ? touchpads : 0;
    }

    /** Number of fingers a touchpad follows at once (2 on a DualSense), 0 for a touchpad out of range. */
    public int touchpadFingers(int touchpad) {
        return touchpad >= 0 && touchpad < touchpads() ? touchpadFingers[touchpad] : 0;
    }

    /**
     * A finger on a touchpad during this tick: x and y from 0 to 1 from the top left corner of the touchpad, pressure in
     * z (1 when the pad does not measure it).
     * @return true when the finger is down (result set), false otherwise (result unchanged)
     */
    public boolean getTouchpadFinger(int touchpad, int finger, Vector3f result) {
        if (finger < 0 || finger >= touchpadFingers(touchpad))
            return false;
        float[] state = fingers[touchpad][finger];
        if (state[0] == 0)
            return false;
        result.set(state[1], state[2], state[3]);
        return true;
    }

    // Whether a button, a stick, a trigger or a finger acts at this tick (InputManager.idleTime)
    boolean hasInput() {
        if (isAnyInputActive())
            return true;
        for (int pad = 0; pad < touchpads(); ++pad) {
            for (int finger = 0; finger < touchpadFingers(pad); ++finger) {
                if (fingers[pad][finger][0] != 0)
                    return true;
            }
        }
        return false;
    }

    /**
     * Puts a finger down on a touchpad at x, y (0 to 1 from the top left) during a number of ticks from the next one.
     * @throws IllegalArgumentException for a touchpad or finger the pad does not have, or a place outside 0 to 1
     */
    public void simulateTouch(int touchpad, int finger, float x, float y, int ticks) {
        checkTicks(ticks);
        if (finger < 0 || finger >= touchpadFingers(touchpad))
            throw new IllegalArgumentException("No finger " + finger + " on the touchpad " + touchpad + " of " + this);
        if (!(x >= 0 && x <= 1) || !(y >= 0 && y <= 1))
            throw new IllegalArgumentException("A touch is between 0 and 1 : " + x + ", " + y);
        simulatedFingers[touchpad][finger][0] = x;
        simulatedFingers[touchpad][finger][1] = y;
        simulatedFingers[touchpad][finger][2] = 1;
        simulatedFingerTicks[touchpad][finger] = ticks;
    }

    // The touchpads of this connection (a virtual gamepad has one of two fingers)
    void setTouchpads(int count, int[] fingersOfEach) {
        touchpads = Math.min(MAX_TOUCHPADS, count);
        for (int pad = 0; pad < MAX_TOUCHPADS; ++pad)
            touchpadFingers[pad] = pad < touchpads ? Math.min(MAX_FINGERS, fingersOfEach[pad]) : 0;
    }

    void applyTouchSimulation() {
        for (int pad = 0; pad < touchpads; ++pad) {
            for (int finger = 0; finger < touchpadFingers[pad]; ++finger) {
                if (simulatedFingerTicks[pad][finger] <= 0)
                    continue;
                --simulatedFingerTicks[pad][finger];
                float[] state = fingers[pad][finger];
                state[0] = 1;
                System.arraycopy(simulatedFingers[pad][finger], 0, state, 1, 3);
            }
        }
    }

    void clearFingers() {
        for (float[][] pad : fingers) {
            for (float[] finger : pad)
                Arrays.fill(finger, 0);
        }
    }

    // Press a button during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick
    public void simulateButton(int button, int ticks) {
        buttonSimulation.press(checkButton(button), ticks);
    }

    public void simulateButtonRelease(int button) {
        buttonSimulation.release(checkButton(button));
    }

    /**
     * Set an axis during a number of ticks (or Simulation.UNTIL_RELEASE) from the next tick, in the range
     * of getAxis (sticks from -1 to 1, triggers from 0 to 1). The dead zones still apply.
     */
    public void simulateAxis(int axis, float value, int ticks) {
        checkAxis(axis);
        float min = isTrigger(axis) ? 0 : -1;
        if (value < min || value > 1)
            throw new IllegalArgumentException("Axis value must be between " + min + " and 1 : " + value);

        axisSimulation.press(axis, ticks);
        pendingAxisValues.put(axis, value);
    }

    public void simulateAxisRelease(int axis) {
        axisSimulation.release(checkAxis(axis));
    }

    /** Releases every simulated button and axis from the next tick. */
    public void simulateReleaseAll() {
        buttonSimulation.releaseAll();
        axisSimulation.releaseAll();
        pendingAxisValues.clear();
    }

    private static int checkButton(int button) {
        if (button < 0 || button >= BUTTONS)
            throw new IllegalArgumentException("Gamepad button must be between 0 and " + (BUTTONS - 1) + " : " + button);
        return button;
    }

    private static int checkAxis(int axis) {
        if (axis < 0 || axis >= AXES)
            throw new IllegalArgumentException("Gamepad axis must be between 0 and " + (AXES - 1) + " : " + axis);
        return axis;
    }

    @Override
    public String toString() {
        return "Gamepad " + id + (virtual ? " (virtual)" : "") + " : " + name
                + (player == NO_PLAYER ? "" : ", player " + player);
    }
}
