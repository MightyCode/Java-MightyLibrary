package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/*
 * The lights of a lighting (its owner, null in the tests), without GL. They are drawn from a copy taken when the list changed: a light added while
 * they are drawn (by an anchor, a drawer) is drawn from the next drawing on, a light removed is skipped (its lighting
 * is no longer this one).
 */
final class LightList {
    private final Lighting2D owner;
    private final List<Light2D> lights = new ArrayList<>();
    private final List<Light2D> readOnly = Collections.unmodifiableList(lights);
    private Light2D[] drawn = new Light2D[8];
    private int drawnCount;
    private boolean changed;

    LightList(Lighting2D owner) {
        this.owner = owner;
    }

    Lighting2D owner() {
        return owner;
    }

    // False when already in it; a light of another lighting is refused (remove it there first)
    boolean add(Light2D light) {
        if (light == null)
            throw new IllegalArgumentException("A light added to a lighting is not null");
        if (light.list() == this)
            return false;
        if (light.list() != null)
            throw new IllegalArgumentException("The light is in another lighting: remove it there first");

        lights.add(light);
        light.setList(this);
        changed = true;
        return true;
    }

    boolean remove(Light2D light) {
        if (light == null || light.list() != this)
            return false;

        lights.remove(light);
        light.setList(null);
        changed = true;
        return true;
    }

    void clear() {
        for (Light2D light : lights)
            light.setList(null);
        lights.clear();
        changed = true;
    }

    List<Light2D> lights() {
        return readOnly;
    }

    int size() {
        return lights.size();
    }

    // The lights to draw now: count of the copy, read by drawnAt
    int startDrawing() {
        if (changed) {
            changed = false;
            if (drawn.length < lights.size())
                drawn = new Light2D[Math.max(lights.size(), drawn.length * 2)];
            else if (drawnCount > lights.size())
                // The lights left out of the copy are not kept alive by it
                Arrays.fill(drawn, lights.size(), drawnCount, null);
            drawnCount = lights.size();
            for (int i = 0; i < drawnCount; ++i)
                drawn[i] = lights.get(i);
        }
        return drawnCount;
    }

    // A light of the copy, null when it was removed since
    Light2D drawnAt(int index) {
        Light2D light = drawn[index];
        return light.list() == this ? light : null;
    }
}
