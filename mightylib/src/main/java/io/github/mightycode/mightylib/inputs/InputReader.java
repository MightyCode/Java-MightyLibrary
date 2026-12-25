package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;

/*
 * The actions and axes of a window for one reader: everyone (the readings without player), a player, or a device
 * alone. The bindings, the focus, the blocking and the count of the ticks are those of the InputManager; the reader
 * gives what the bindings read (its source) and what is simulated for it, and has its own memory of the presses.
 */
abstract class InputReader implements IInputs {
    final InputManager inputs;
    private final PressMemory presses = new PressMemory();
    private final HoldTimes holds = new HoldTimes();

    InputReader(InputManager inputs) {
        this.inputs = inputs;
    }

    abstract IInputSource source();

    // The simulated actions and axes of the reader, by InputRegistry.index
    abstract boolean isSimulatedHeld(int action);
    abstract boolean isSimulatedPressed(int action);
    abstract boolean isSimulatedReleased(int action);
    abstract boolean isAxisSimulated(int axis);
    // Read when isAxisSimulated only
    abstract float simulatedAxis(int axis);

    @Override
    public boolean getState(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null)
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            return binding.getState(source()) || isSimulatedHeld(index);
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public float getValue(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null)
            return 0;

        boolean raw = inputs.beginRead(action);
        try {
            return isSimulatedHeld(index) ? 1 : binding.getValue(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public boolean inputPressed(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null || inputs.areEdgesDropped())
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            // One action, real or simulated: pressed by one while the other held it, it is not pressed again
            if (binding.actionPressed(source()))
                return !wasSimulatedHeld(index);
            return isSimulatedPressed(index) && !binding.getOldState(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    @Override
    public boolean inputReleased(InputAction action) {
        int index = inputs.registry().index(action);
        ActionInput binding = inputs.shownBinding(action);
        if (binding == null || inputs.areEdgesDropped())
            return false;

        boolean raw = inputs.beginRead(action);
        try {
            // Released by the last of the two that holds it
            if (binding.actionReleased(source()))
                return !isSimulatedHeld(index);
            return isSimulatedReleased(index) && !binding.getState(source());
        } finally {
            inputs.endRead(raw);
        }
    }

    // Simulated at the previous tick
    private boolean wasSimulatedHeld(int action) {
        return isSimulatedReleased(action) || (isSimulatedHeld(action) && !isSimulatedPressed(action));
    }

    @Override
    public boolean isInput(InputAction action, EInputState state) {
        // An action not bound is never in any state
        if (action == null)
            return false;
        inputs.registry().index(action);
        if (!inputs.isBound(action))
            return false;

        switch (state) {
            case Press:
                return getState(action);
            case Release:
                return !getState(action);
            case Pressed:
                return inputPressed(action);
            case Released:
                return inputReleased(action);
            default:
                return false;
        }
    }

    @Override
    public float getAxis(InputAxis axis) {
        int index = inputs.registry().index(axis);
        AxisInput binding = inputs.shownBinding(axis);
        if (binding == null)
            return 0;

        return isAxisSimulated(index) ? simulatedAxis(index) : binding.axisBinding().getAxis(source());
    }

    @Override
    public boolean pressedWithin(InputAction action, int ticks) {
        checkTicks(ticks);
        int index = inputs.registry().index(action);
        if (inputs.hides(action))
            return false;

        return ticks == 0 ? presses.isPressedAt(index, inputs.tick())
                : presses.isPressedWithin(index, ticks, inputs.gameTicks());
    }

    @Override
    public boolean consumePressed(InputAction action, int ticks) {
        if (!pressedWithin(action, ticks))
            return false;

        presses.forget(inputs.registry().index(action));
        return true;
    }

    @Override
    public float heldTime(InputAction action) {
        int index = inputs.registry().index(action);
        return inputs.shownBinding(action) == null ? 0 : holds.get(index);
    }

    static void checkTicks(int ticks) {
        if (ticks < 0)
            throw new IllegalArgumentException("A number of ticks is positive or zero, not " + ticks);
    }

    // The press of the tick that starts, if any (InputManager.updateInputs)
    void rememberPress(InputAction action) {
        if (inputPressed(action))
            presses.remember(inputs.registry().index(action), inputs.tick(), inputs.gameTicks());
    }

    // A press remembered at the start of this tick that a focus change hid since is not remembered either (a press
    // under the console would act when it closes)
    void forgetHiddenPress(InputAction action) {
        int index = inputs.registry().index(action);
        if (presses.isPressedAt(index, inputs.tick()) && !inputPressed(action))
            presses.forget(index);
    }

    void forgetPresses() {
        presses.forgetAll();
    }

    // The action at the tick that starts, realSeconds after the previous one (InputManager.updateInputs)
    void updateHold(InputAction action, float realSeconds) {
        holds.update(inputs.registry().index(action), getState(action), realSeconds);
    }

    void forgetHolds() {
        holds.forgetAll();
    }
}
