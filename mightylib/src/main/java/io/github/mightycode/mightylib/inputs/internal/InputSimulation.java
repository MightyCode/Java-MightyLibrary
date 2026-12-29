package io.github.mightycode.mightylib.inputs.internal;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import static io.github.mightycode.mightylib.inputs.Simulation.UNTIL_RELEASE;

/**
 * Simulated presses of ids (actions, keys or mouse buttons) from commands, scripts, replays,
 * stored then applied when the inputs of the next tick are computed (at its start).
 * A simulated press is seen by the whole next tick, exactly like a real one.
 * Main thread only.
 */
public final class InputSimulation {
    private static class SimulatedEvent {
        private final int actionId;
        // Number of ticks, UNTIL_RELEASE, or 0 to release
        private final int ticks;

        private SimulatedEvent(int actionId, int ticks) {
            this.actionId = actionId;
            this.ticks = ticks;
        }
    }

    // Stored events, applied at the next inputs update
    private final Queue<SimulatedEvent> pendingEvents;

    // Held actions with their remaining ticks (or UNTIL_RELEASE)
    private final Map<Integer, Integer> heldActions;

    private final Set<Integer> currentState;
    private final Set<Integer> oldState;

    public InputSimulation() {
        pendingEvents = new ArrayDeque<>();
        heldActions = new HashMap<>();
        currentState = new HashSet<>();
        oldState = new HashSet<>();
    }

    // Press the action during a number of ticks (or UNTIL_RELEASE) from the next tick
    public void press(int actionId, int ticks) {
        if (ticks <= 0 && ticks != UNTIL_RELEASE)
            throw new IllegalArgumentException("Number of ticks must be positive or Simulation.UNTIL_RELEASE");

        pendingEvents.add(new SimulatedEvent(actionId, ticks));
    }

    // Release the action from the next tick
    public void release(int actionId) {
        pendingEvents.add(new SimulatedEvent(actionId, 0));
    }

    // Release every held action and drop the presses not applied yet, from the next tick
    public void releaseAll() {
        pendingEvents.clear();
        for (Integer actionId : heldActions.keySet())
            pendingEvents.add(new SimulatedEvent(actionId, 0));
    }

    // Called when the inputs of the next tick are computed
    public void update() {
        // Nothing simulated (the common case, every tick of every device): nothing to walk, no iterator allocated
        if (heldActions.isEmpty() && pendingEvents.isEmpty() && currentState.isEmpty() && oldState.isEmpty())
            return;

        oldState.clear();
        if (!currentState.isEmpty())
            oldState.addAll(currentState);

        // Held actions end after their number of ticks
        Iterator<Map.Entry<Integer, Integer>> iterator = heldActions.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Integer> held = iterator.next();
            if (held.getValue() == UNTIL_RELEASE)
                continue;

            if (held.getValue() <= 1)
                iterator.remove();
            else
                held.setValue(held.getValue() - 1);
        }

        // New events count from the tick they are applied to
        SimulatedEvent event;
        while ((event = pendingEvents.poll()) != null) {
            if (event.ticks == 0)
                heldActions.remove(event.actionId);
            else
                heldActions.put(event.actionId, event.ticks);
        }

        currentState.clear();
        if (!heldActions.isEmpty())
            currentState.addAll(heldActions.keySet());
    }

    // The tick of a replay, in place of update: these ids are held, what was asked is dropped
    public void replay(Collection<Integer> held) {
        pendingEvents.clear();
        heldActions.clear();
        oldState.clear();
        oldState.addAll(currentState);
        currentState.clear();
        currentState.addAll(held);
    }

    // The ids held at this tick, in no order (read only view)
    public Set<Integer> held() {
        return Collections.unmodifiableSet(currentState);
    }

    public boolean getState(int actionId) {
        return currentState.contains(actionId);
    }

    // Whether any id is held at this tick
    public boolean isActive() {
        return !currentState.isEmpty();
    }

    public boolean pressed(int actionId) {
        return currentState.contains(actionId) && !oldState.contains(actionId);
    }

    public boolean released(int actionId) {
        return !currentState.contains(actionId) && oldState.contains(actionId);
    }

    public boolean isHeld(int actionId) {
        return heldActions.containsKey(actionId);
    }
}
