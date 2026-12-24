package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputSimulation;

import java.util.HashMap;
import java.util.Map;

// The simulated actions and axes of one player in a window (commands, scripts, tests), by InputRegistry.index
final class PlayerSimulation {
    final InputSimulation actions = new InputSimulation();
    // The value of a simulated axis replaces the real one while it is held
    final InputSimulation axes = new InputSimulation();
    private final Map<Integer, Float> pendingAxisValues = new HashMap<>();
    private final Map<Integer, Float> axisValues = new HashMap<>();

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

    void releaseAll() {
        actions.releaseAll();
        axes.releaseAll();
        pendingAxisValues.clear();
    }
}
