package io.github.mightycode.mightylib.physics.arcade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

// The zones of a world: read once the bodies are at their place, then told to their listeners. What each listener was
// told is compared with what is in its zone: an entry not told (its listener gone, an exception before it) is told at
// the next step, and each entry has one exit. No allocation once the arrays grew, nothing done without zone
final class ArcadeZones {
    private final List<ArcadeZone> zones = new ArrayList<>();
    private final List<ArcadeZone> view = Collections.unmodifiableList(zones);
    // Mark of the bodies of a list compared with another one (ArcadeBody.zoneMark)
    private int mark;
    // Bodies that left the content of a zone other than by its reading
    private int dropped;

    // The exits then the entries being told
    private ArcadeZone[] eventZones = new ArcadeZone[16];
    private ArcadeBody[] eventBodies = new ArcadeBody[16];
    private int eventCount;

    List<ArcadeZone> view() {
        return view;
    }

    void add(ArcadeZone zone) {
        zone.inWorld = true;
        zones.add(zone);
    }

    void remove(ArcadeZone zone) {
        zones.remove(zone);
        zone.inWorld = false;
        empty(zone);
    }

    void empty(ArcadeZone zone) {
        for (int i = 0; i < zone.inside.size(); ++i)
            --zone.inside.get(i).zoneCount;
        dropped += zone.inside.size();
        zone.inside.clear();
    }

    // A body taken out of the world
    void drop(ArcadeBody body) {
        for (int i = 0; i < zones.size() && body.zoneCount > 0; ++i) {
            if (zones.get(i).inside.remove(body)) {
                --body.zoneCount;
                ++dropped;
            }
        }
    }

    void read(ArcadeSolver solver) {
        for (int i = 0; i < zones.size(); ++i) {
            ArcadeZone zone = zones.get(i);
            if (zone.isEnabled())
                zone.read(solver);
        }
    }

    // The exits of every zone, then the entries
    void tell() {
        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).listener != null)
                collectExits(zones.get(i));
        }
        if (eventCount > 0)
            tellExits();

        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).listener != null)
                collectEntries(zones.get(i));
        }
        if (eventCount > 0)
            tellEntries();
    }

    // Moves the bodies no longer in the zone from those told to the events
    private void collectExits(ArcadeZone zone) {
        List<ArcadeBody> told = zone.told;
        if (told.isEmpty())
            return;
        markAll(zone.inside);
        int kept = 0;
        for (int i = 0; i < told.size(); ++i) {
            ArcadeBody body = told.get(i);
            if (body.zoneMark == mark)
                told.set(kept++, body);
            else
                addEvent(zone, body);
        }
        for (int i = told.size() - 1; i >= kept; --i)
            told.remove(i);
    }

    private void collectEntries(ArcadeZone zone) {
        List<ArcadeBody> inside = zone.inside;
        if (inside.isEmpty())
            return;
        markAll(zone.told);
        for (int i = 0; i < inside.size(); ++i) {
            if (inside.get(i).zoneMark != mark)
                addEvent(zone, inside.get(i));
        }
    }

    private void markAll(List<ArcadeBody> bodies) {
        ++mark;
        for (int i = 0; i < bodies.size(); ++i)
            bodies.get(i).zoneMark = mark;
    }

    private void addEvent(ArcadeZone zone, ArcadeBody body) {
        if (eventCount == eventZones.length) {
            eventZones = Arrays.copyOf(eventZones, eventCount * 2);
            eventBodies = Arrays.copyOf(eventBodies, eventCount * 2);
        }
        eventZones[eventCount] = zone;
        eventBodies[eventCount++] = body;
    }

    private void tellExits() {
        int next = 0;
        try {
            while (next < eventCount) {
                ArcadeZone zone = eventZones[next];
                ArcadeBody body = eventBodies[next++];
                // Changed by the listener of another event: the exit is still to be told
                if (zone.inWorld && zone.listener != null)
                    zone.listener.onZoneExit(zone, body);
                else
                    zone.told.add(body);
            }
        } finally {
            for (; next < eventCount; ++next)
                eventZones[next].told.add(eventBodies[next]);
            clearEvents();
        }
    }

    private void tellEntries() {
        int droppedBefore = dropped;
        try {
            for (int i = 0; i < eventCount; ++i) {
                ArcadeZone zone = eventZones[i];
                ArcadeBody body = eventBodies[i];
                // A listener may have taken out the body or the zone, or disabled it
                if (zone.listener != null && (dropped == droppedBefore || zone.inside.contains(body))) {
                    zone.told.add(body);
                    zone.listener.onZoneEnter(zone, body);
                }
            }
        } finally {
            clearEvents();
        }
    }

    private void clearEvents() {
        Arrays.fill(eventZones, 0, eventCount, null);
        Arrays.fill(eventBodies, 0, eventCount, null);
        eventCount = 0;
    }
}
