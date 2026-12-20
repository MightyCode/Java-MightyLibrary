package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/*
 * The occluders of a lighting (its owner, null in the tests), without GL, like LightList: drawn from a copy taken when
 * the list changed, an occluder added while they are drawn (by an anchor, a drawer) is drawn from the next drawing on,
 * an occluder removed is skipped.
 */
final class OccluderList {
    private final Lighting2D owner;
    private final List<Occluder2D> occluders = new ArrayList<>();
    private final List<Occluder2D> readOnly = Collections.unmodifiableList(occluders);
    private Occluder2D[] drawn = new Occluder2D[8];
    private int drawnCount;
    private boolean changed;

    OccluderList(Lighting2D owner) {
        this.owner = owner;
    }

    Lighting2D owner() {
        return owner;
    }

    // False when already in it; an occluder of another lighting is refused (remove it there first)
    boolean add(Occluder2D occluder) {
        if (occluder == null)
            throw new IllegalArgumentException("An occluder added to a lighting is not null");
        if (occluder.list() == this)
            return false;
        if (occluder.list() != null)
            throw new IllegalArgumentException("The occluder is in another lighting: remove it there first");

        occluders.add(occluder);
        occluder.setList(this);
        changed = true;
        return true;
    }

    boolean remove(Occluder2D occluder) {
        if (occluder == null || occluder.list() != this)
            return false;

        occluders.remove(occluder);
        occluder.setList(null);
        changed = true;
        return true;
    }

    void clear() {
        for (Occluder2D occluder : occluders)
            occluder.setList(null);
        occluders.clear();
        changed = true;
    }

    List<Occluder2D> occluders() {
        return readOnly;
    }

    int size() {
        return occluders.size();
    }

    // The occluders to draw now: count of the copy, read by drawnAt
    int startDrawing() {
        if (changed) {
            changed = false;
            if (drawn.length < occluders.size())
                drawn = new Occluder2D[Math.max(occluders.size(), drawn.length * 2)];
            else if (drawnCount > occluders.size())
                Arrays.fill(drawn, occluders.size(), drawnCount, null);
            drawnCount = occluders.size();
            for (int i = 0; i < drawnCount; ++i)
                drawn[i] = occluders.get(i);
        }
        return drawnCount;
    }

    // An occluder of the copy, null when it was removed since
    Occluder2D drawnAt(int index) {
        Occluder2D occluder = drawn[index];
        return occluder.list() == this ? occluder : null;
    }
}
