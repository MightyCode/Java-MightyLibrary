package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputSimulation;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// The simulated actions and axes of one player in a window (commands, scripts, tests), by InputRegistry.index
final class PlayerSimulation {
    final InputSimulation actions = new InputSimulation();
    // The value of a simulated axis replaces the real one while it is held
    final InputSimulation axes = new InputSimulation();
    private final Map<Integer, Float> pendingAxisValues = new HashMap<>();
    private final Map<Integer, Float> axisValues = new HashMap<>();

    // The actions that read released until they are (InputManager.hideHeld)
    private final Set<Integer> heldBack = new HashSet<>();

    boolean isHeld(int action) { return actions.getState(action) && !hides(action); }

    boolean isPressed(int action) { return actions.pressed(action) && !hides(action); }

    boolean isReleased(int action) { return actions.released(action) && !hides(action); }

    private boolean hides(int action) { return !heldBack.isEmpty() && heldBack.contains(action); }

    void hideHeld(int action) {
        if (actions.getState(action))
            heldBack.add(action);
    }

    void updateActions() {
        actions.update();
        showReleased();
    }

    // The tick of a replay, in place of updateActions and updateAxes
    void replay(Collection<Integer> heldActions, Map<Integer, Float> heldAxes) {
        actions.replay(heldActions);
        showReleased();
        axes.replay(heldAxes.keySet());
        axisValues.putAll(heldAxes);
        pendingAxisValues.clear();
    }

    private void showReleased() {
        // Released at the previous tick already: its release was hidden too
        if (!heldBack.isEmpty())
            heldBack.removeIf(action -> !actions.released(action)
                    && (!actions.getState(action) || actions.pressed(action)));
    }

    void pressAxis(int index, float value, int ticks) {
        axes.press(index, ticks);
        pendingAxisValues.put(index, value);
    }

    // Value of an axis whose simulation is held (axes.getState)
    float axisValue(int index) {
        return axisValues.getOrDefault(index, 0f);
    }

    void updateAxes() {
        axes.update();
        axisValues.putAll(pendingAxisValues);
        pendingAxisValues.clear();
    }

    // An axis simulated at 0 is a stick left alone
    boolean hasInput() {
        if (actions.isActive())
            return true;
        if (!axes.isActive())
            return false;
        for (Map.Entry<Integer, Float> axis : axisValues.entrySet()) {
            if (axis.getValue() != 0 && axes.getState(axis.getKey()))
                return true;
        }
        return false;
    }

    void releaseAll() {
        actions.releaseAll();
        axes.releaseAll();
        pendingAxisValues.clear();
    }
}
