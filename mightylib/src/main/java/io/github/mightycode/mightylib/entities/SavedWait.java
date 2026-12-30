package io.github.mightycode.mightylib.entities;

import java.util.Map;

// A wait of a script that its game saves (ScriptComponent.after, every): kept by the store of the states under the
// entity and the function, its time left written by the script at each update
final class SavedWait {
    // Those of its entity, by the name of their function: it leaves them once over
    private final Map<String, SavedWait> waits;
    private final String method;
    // Seconds of the time of its entity; the period is 0 for a wait that ends
    double left;
    final double period;

    SavedWait(Map<String, SavedWait> waits, String method, double left, double period) {
        this.waits = waits;
        this.method = method;
        this.left = left;
        this.period = period;
        waits.put(method, this);
    }

    // Nothing when another one took its place, or when its store forgot it
    void remove() {
        waits.remove(method, this);
    }
}
