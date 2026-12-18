package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The data held one by one by named owners (Resources.reference, preload, release, releaseAll), beside the batches:
 * one reference per owner, data and urgency, with the GL element of the data. Main thread only (Resources posts the
 * calls).
 */
final class OwnerReferences {
    // Never the name of a batch: a batch reference is its name, or its name after the preload prefix
    static final String OWNER_REFERENCE_PREFIX = "owner:";

    // What an owner holds on a data with one urgency
    private static final class Held {
        final DataType data;
        final String reference;
        final boolean urgent;
        final GLElement glElement;

        Held(DataType data, String reference, boolean urgent, GLElement glElement) {
            this.data = data;
            this.reference = reference;
            this.urgent = urgent;
            this.glElement = glElement;
        }
    }

    private final Resources resources;
    // By owner, then by data and urgency, in the order they were taken
    private final Map<String, Map<String, Held>> byOwner = new HashMap<>();

    OwnerReferences(Resources resources) {
        this.resources = resources;
    }

    static String reference(String owner, boolean urgent) {
        return urgent ? OWNER_REFERENCE_PREFIX + owner : Resources.PRELOAD_REFERENCE_PREFIX + OWNER_REFERENCE_PREFIX + owner;
    }

    private static String key(DataType data, boolean urgent) {
        return (urgent ? "now " : "preload ") + data.getClass().getName() + " " + data.getDataName();
    }

    void hold(Class<? extends DataType> type, String name, String owner, boolean urgent) {
        DataType data = find(type, name, owner, urgent ? "reference" : "preload");
        if (data == null)
            return;

        Map<String, Held> held = byOwner.computeIfAbsent(owner, any -> new LinkedHashMap<>());
        String key = key(data, urgent);
        if (held.containsKey(key))
            return;

        String reference = reference(owner, urgent);
        resources.addReferenceAndUpdate(data, reference);
        held.put(key, new Held(data, reference, urgent, GLElementHolds.acquire(resources, data, urgent)));
    }

    // Both urgencies; nothing if the owner does not hold the data
    void release(Class<? extends DataType> type, String name, String owner) {
        Map<String, Held> held = byOwner.get(owner);
        if (held == null)
            return;

        Iterator<Held> iterator = held.values().iterator();
        while (iterator.hasNext()) {
            Held one = iterator.next();
            if (type.isInstance(one.data) && one.data.getDataName().equals(name)) {
                iterator.remove();
                drop(one);
            }
        }
        if (held.isEmpty())
            byOwner.remove(owner);
    }

    void releaseAll(String owner) {
        Map<String, Held> held = byOwner.remove(owner);
        if (held == null)
            return;

        for (Held one : held.values())
            drop(one);
    }

    // The names of the data of this type the owner holds now (urgent) or in advance, in the order they were taken
    List<String> held(String owner, Class<? extends DataType> type, boolean urgent) {
        List<String> names = new ArrayList<>();
        Map<String, Held> held = byOwner.get(owner);
        if (held == null)
            return names;

        for (Held one : held.values()) {
            if (one.urgent == urgent && type.isInstance(one.data))
                names.add(one.data.getDataName());
        }

        return names;
    }

    private void drop(Held one) {
        resources.removeReferenceAndUpdate(one.data, one.reference);
        GLElementHolds.release(resources, one.glElement, one.urgent);
    }

    private DataType find(Class<? extends DataType> type, String name, String owner, String action) {
        Map<String, DataType> ofType = resources.registry().get(type);
        DataType data = ofType == null ? null : ofType.get(name);
        if (data == null)
            Logger.Error(Logger.CATEGORY_RESOURCES, "Can't " + action + " " + type.getSimpleName() + " " + name
                    + " for " + owner + ": " + (ofType == null ? "no loader serves this type" : "unknown name"));

        return data;
    }
}
