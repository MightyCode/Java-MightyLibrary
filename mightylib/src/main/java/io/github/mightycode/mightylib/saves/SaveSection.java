package io.github.mightycode.mightylib.saves;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The part of a save that belongs to one namespace, the game or one of its mods ({@link GameSave#section}): its values,
 * its objects ({@link GameSave#get}) and the version of their layout.
 */
public final class SaveSection {
    static final int FIRST_VERSION = 1;

    // Changed by the conversions only, before the save is given
    private int version;
    private final SavedValues values = new SavedValues();
    // By name, each in one of the two: the JSON of those nothing asked, or that nothing declares any more...
    private final Map<String, JSONObject> unread = new LinkedHashMap<>();
    // ...and the objects of the game
    private final Map<String, Held<?>> held = new LinkedHashMap<>();

    // An object of the game and what writes it
    private static final class Held<T> {
        final SavedObject<T> object;
        final T value;

        Held(SavedObject<T> object, T value) {
            this.object = object;
            this.value = value;
        }

        JSONObject toJson() {
            return object.write(value);
        }
    }

    SaveSection(int version) {
        this.version = version;
    }

    /**
     * The version of the layout of its values and objects, written in the file; a new section has the one its plugin
     * declares (EngineRegistry.saves), 1 without.
     */
    public int version() {
        return version;
    }

    void setVersion(int version) {
        this.version = version;
    }

    public SavedValues values() {
        return values;
    }

    // ---- Objects ----

    <T> T get(SavedObject<T> object) {
        String name = object.identifier().path();
        Held<?> found = held.get(name);
        if (found != null) {
            refuseAnother(found, object);
            @SuppressWarnings("unchecked") // Held by this same constant
            T value = (T) found.value;
            return value;
        }

        JSONObject json = unread.get(name);
        T value = json == null ? object.create() : object.read(json);
        put(object, value);
        return value;
    }

    boolean has(SavedObject<?> object) {
        String name = object.identifier().path();
        Held<?> found = held.get(name);
        if (found != null)
            refuseAnother(found, object);
        return found != null || unread.containsKey(name);
    }

    <T> void set(SavedObject<T> object, T value) {
        Held<?> found = held.get(object.identifier().path());
        if (found != null)
            refuseAnother(found, object);
        put(object, value);
    }

    private <T> void put(SavedObject<T> object, T value) {
        String name = object.identifier().path();
        unread.remove(name);
        held.put(name, new Held<>(object, value));
    }

    // Its values may be of another class
    private static void refuseAnother(Held<?> found, SavedObject<?> object) {
        if (found.object != object)
            throw new IllegalStateException("Two SavedObject have the identifier " + object
                    + ": the game keeps one constant and uses it everywhere");
    }

    // The JSON of the objects not read yet, by name
    Map<String, JSONObject> unread() {
        return unread;
    }

    JSONObject objectsToJson() {
        JSONObject json = new JSONObject();
        for (Map.Entry<String, JSONObject> entry : unread.entrySet())
            json.put(entry.getKey(), entry.getValue());
        // A copy: the writing of an object may ask the save for another one, made then
        for (Held<?> each : new ArrayList<>(held.values()))
            json.put(each.object.identifier().path(), each.toJson());
        return json;
    }

    @Override
    public String toString() {
        Set<String> objects = new TreeSet<>(unread.keySet());
        objects.addAll(held.keySet());
        return "version " + version + " " + values + (objects.isEmpty() ? "" : ", objects " + objects);
    }
}
