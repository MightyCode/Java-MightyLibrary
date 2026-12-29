package io.github.mightycode.mightylib.inputs;

// The gamepads as the bindings of a window read them: without the buttons and the axes held back (HeldBack), those of
// each slot apart. An axis held back reads 0
final class HeldGamepads {
    // Any push at all
    private static final float ANY_THRESHOLD = Float.MIN_VALUE;

    private final HeldBack buttons;
    private final HeldBack axes;
    // An axis is held back until it is pushed less than the threshold in the direction
    private final int[] directions;
    private final float[] thresholds;

    // Hides nothing: the raw readings
    static final HeldGamepads NONE = new HeldGamepads(0);

    HeldGamepads(int slots) {
        buttons = new HeldBack(slots * Gamepad.BUTTONS);
        axes = new HeldBack(slots * Gamepad.AXES);
        directions = new int[slots * Gamepad.AXES];
        thresholds = new float[slots * Gamepad.AXES];
    }

    private static int buttonId(Gamepad gamepad, int button) { return gamepad.getId() * Gamepad.BUTTONS + button; }

    private static int axisId(Gamepad gamepad, int axis) { return gamepad.getId() * Gamepad.AXES + axis; }

    // ---- Readings: the gamepad checks the button and the axis first ----

    boolean button(Gamepad gamepad, int button) {
        return gamepad.getButton(button) && !buttons.hides(buttonId(gamepad, button));
    }

    boolean pressed(Gamepad gamepad, int button) {
        return gamepad.buttonPressed(button) && !buttons.hides(buttonId(gamepad, button));
    }

    boolean released(Gamepad gamepad, int button) {
        return gamepad.buttonReleased(button) && !buttons.hides(buttonId(gamepad, button));
    }

    float axis(Gamepad gamepad, int axis) {
        float value = gamepad.getAxis(axis);
        return axes.hides(axisId(gamepad, axis)) ? 0 : value;
    }

    float oldAxis(Gamepad gamepad, int axis) {
        float value = gamepad.getOldAxis(axis);
        return axes.hides(axisId(gamepad, axis)) ? 0 : value;
    }

    boolean isEmpty() { return buttons.isEmpty() && axes.isEmpty(); }

    // ---- Notes ----

    void startNotes() {
        buttons.startNotes();
        axes.startNotes();
    }

    boolean noteButton(Gamepad gamepad, int button) {
        return buttons.note(buttonId(gamepad, button), gamepad.getButton(button));
    }

    // Whatever the threshold of who reads it: until the axis is back at rest
    float noteAxis(Gamepad gamepad, int axis) {
        float value = gamepad.getAxis(axis);
        return noteAxis(gamepad, axis, value < 0 ? -1 : 1, ANY_THRESHOLD) ? value : 0;
    }

    boolean noteAxis(Gamepad gamepad, int axis, int direction, float threshold) {
        int id = axisId(gamepad, axis);
        if (!axes.note(id, gamepad.getAxis(axis) * direction >= threshold))
            return false;
        directions[id] = direction;
        thresholds[id] = threshold;
        return true;
    }

    boolean endNotes(boolean hide) {
        boolean button = buttons.endNotes(hide);
        return axes.endNotes(hide) || button;
    }

    // ---- Seen again ----

    // Once the gamepads of the tick are known
    void update(GamepadManager gamepads) {
        if (isEmpty())
            return;

        for (int slot = 0; slot < GamepadManager.SLOTS; ++slot) {
            Gamepad gamepad = gamepads.getGamepad(slot);
            // The release of its disconnection is hidden, then it is forgotten
            boolean gone = !GamepadManager.isUpdated(gamepad);
            for (int button = 0; button < Gamepad.BUTTONS; ++button) {
                if (gone || !gamepad.oldButton(button))
                    buttons.show(buttonId(gamepad, button));
            }
            for (int axis = 0; axis < Gamepad.AXES; ++axis) {
                int id = axisId(gamepad, axis);
                if (gone || gamepad.getOldAxis(axis) * directions[id] < thresholds[id])
                    axes.show(id);
            }
        }
    }
}
