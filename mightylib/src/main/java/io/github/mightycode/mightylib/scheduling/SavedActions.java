package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.scheduling.internal.SavedWaits;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The actions a game saves ({@link Scheduler#saved}): the time left before each one, by its name. Those of an entity are
 * kept with its state; for another scheduler, the game makes one, gives it ({@link Scheduler#keepIn}) and writes it with
 * its save. An object of a save, for example:
 * <pre>{@code
 * static final SavedObject<SavedActions> TIMERS = SavedObject.of("mygame:timers", SavedActions::new,
 *        SavedActions::FromJson, SavedActions::toJson);
 * }</pre>
 * JSON: {@code {"shut": {"left": 1.5}, "rain": {"left": 2, "period": 10}}}, in seconds.
 */
public final class SavedActions {
    // One asked: it waits in a scheduler, or since that one stopped (or the save was read) with the time it had left
    final class Entry {
        private final String name;
        private double left;
        final double period;
        private ScheduledAction live;

        private Entry(String name, double left, double period, ScheduledAction live) {
            this.name = name;
            this.left = left;
            this.period = period;
            this.live = live;
        }

        double left() {
            return live == null ? left : live.remaining();
        }

        // Until it is called for the last time, cancelled or, without scheduler, replaced or forgotten
        boolean isWaiting() {
            return live == null ? entries.get(name) == this : live.isPending();
        }

        boolean cancel() {
            if (!isWaiting())
                return false;
            if (live != null)
                live.cancel();
            entries.remove(name, this);
            return true;
        }

        // Its scheduler stops: it waits here
        void leave() {
            left = live.remaining();
            live = null;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    /** Without action. */
    public SavedActions() {}

    /** The names of the actions that wait. A copy. */
    public Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        entries.forEach((name, entry) -> {
            if (entry.isWaiting())
                names.add(name);
        });
        return Collections.unmodifiableSet(names);
    }

    /** Whether none waits. */
    public boolean isEmpty() {
        for (Entry entry : entries.values()) {
            if (entry.isWaiting())
                return false;
        }
        return true;
    }

    /** Forgets them all; those a scheduler has go on there, no longer saved. */
    public void clear() {
        entries.clear();
    }

    // Null when it does not wait
    Entry waiting(String name) {
        Entry entry = entries.get(name);
        return entry != null && entry.isWaiting() ? entry : null;
    }

    // In place of the one of this name, which is not called any more
    Entry keep(String name, ScheduledAction action, double period) {
        Entry old = entries.get(name);
        if (old != null)
            old.cancel();
        Entry entry = new Entry(name, 0, period, action);
        action.keptBy(entry);
        entries.put(name, entry);
        return entry;
    }

    /** What {@link #FromJson} reads. */
    public JSONObject toJson() {
        JSONObject json = new JSONObject();
        entries.forEach((name, entry) -> {
            if (entry.isWaiting())
                SavedWaits.Put(json, name, entry.left(), entry.period);
        });
        return json;
    }

    /**
     * Those written by {@link #toJson}.
     *
     * @throws IllegalArgumentException when it is not such a JSON
     */
    public static SavedActions FromJson(JSONObject json) {
        Objects.requireNonNull(json, "json");
        SavedActions actions = new SavedActions();
        try {
            SavedWaits.Read(json, (name, left, period) ->
                    actions.entries.put(name, actions.new Entry(name, left, period, null)));
        } catch (JSONException e) {
            throw new IllegalArgumentException("Not saved actions: " + e.getMessage(), e);
        }
        return actions;
    }

    @Override
    public String toString() {
        return names().toString();
    }
}
