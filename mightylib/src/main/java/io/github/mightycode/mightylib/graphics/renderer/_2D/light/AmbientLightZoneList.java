package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/*
 * The zones of ambient light of a lighting (its owner, null in the tests), without GL, like OccluderList: drawn from a
 * copy taken when the list changed, sorted by order (of the same order, the first added first), a zone added while they
 * are drawn (by an anchor) is drawn from the next drawing on, a zone removed is skipped.
 */
final class AmbientLightZoneList {
    private final Lighting2D owner;
    private final List<AmbientLightZone2D> zones = new ArrayList<>();
    private final List<AmbientLightZone2D> readOnly = Collections.unmodifiableList(zones);
    private AmbientLightZone2D[] drawn = new AmbientLightZone2D[4];
    private int drawnCount;
    private boolean changed;

    AmbientLightZoneList(Lighting2D owner) {
        this.owner = owner;
    }

    Lighting2D owner() {
        return owner;
    }

    // False when already in it; a zone of another lighting is refused (remove it there first)
    boolean add(AmbientLightZone2D zone) {
        if (zone == null)
            throw new IllegalArgumentException("A zone of ambient light added to a lighting is not null");
        if (zone.list() == this)
            return false;
        if (zone.list() != null)
            throw new IllegalArgumentException("The zone of ambient light is in another lighting: remove it there "
                    + "first");

        zones.add(zone);
        zone.setList(this);
        changed = true;
        return true;
    }

    boolean remove(AmbientLightZone2D zone) {
        if (zone == null || zone.list() != this)
            return false;

        zones.remove(zone);
        zone.setList(null);
        changed = true;
        return true;
    }

    void clear() {
        for (AmbientLightZone2D zone : zones)
            zone.setList(null);
        zones.clear();
        changed = true;
    }

    // The order of one of its zones changed: sorted again at the next drawing
    void orderChanged() {
        changed = true;
    }

    // In the order they were added
    List<AmbientLightZone2D> zones() {
        return readOnly;
    }

    // The zones to draw now, the ones that win last: count of the copy, read by drawnAt
    int startDrawing() {
        if (changed) {
            changed = false;
            int count = zones.size();
            if (drawn.length < count)
                drawn = new AmbientLightZone2D[Math.max(count, drawn.length * 2)];
            else if (drawnCount > count)
                Arrays.fill(drawn, count, drawnCount, null);
            drawnCount = count;
            // By insertion: stable, and nothing allocated
            for (int i = 0; i < count; ++i) {
                AmbientLightZone2D zone = zones.get(i);
                int at = i;
                while (at > 0 && drawn[at - 1].getOrder() > zone.getOrder()) {
                    drawn[at] = drawn[at - 1];
                    --at;
                }
                drawn[at] = zone;
            }
        }
        return drawnCount;
    }

    // A zone of the copy, null when it was removed since
    AmbientLightZone2D drawnAt(int index) {
        AmbientLightZone2D zone = drawn[index];
        return zone.list() == this ? zone : null;
    }
}
