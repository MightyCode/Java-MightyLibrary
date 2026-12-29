package io.github.mightycode.mightylib.saves;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What a plugin declares of its section of the saves (EngineRegistry.saves): its version, its objects and the steps
 * that convert the older sections. Immutable.
 */
public final class SaveDeclaration {
    private final String namespace;
    private final int version;
    private final List<SavedObject<?>> objects;
    // By the version they convert: every one from the first to the one before the version
    private final Map<Integer, ISaveUpgrade> upgrades;

    /**
     * Created by the registry.
     *
     * @param upgrades by the version each one converts to the next
     * @throws IllegalStateException if a step is missing between 1 and the version, or converts from this version or a
     *                               later one
     */
    public SaveDeclaration(String namespace, int version, List<SavedObject<?>> objects,
                           Map<Integer, ISaveUpgrade> upgrades) {
        this.namespace = Objects.requireNonNull(namespace, "namespace");
        this.version = version;
        this.objects = List.copyOf(objects);
        this.upgrades = Map.copyOf(upgrades);

        for (int from = SaveSection.FIRST_VERSION; from < version; from++) {
            if (!upgrades.containsKey(from))
                throw new IllegalStateException("The saves of " + namespace + " are in version " + version
                        + ", but nothing converts those of the version " + from + ": upgrade(" + from + ", ...)");
        }
        for (int from : upgrades.keySet()) {
            if (from < SaveSection.FIRST_VERSION || from >= version)
                throw new IllegalStateException("The saves of " + namespace + " are in version " + version
                        + ": upgrade(" + from + ", ...) converts to a version they don't have");
        }
    }

    /** The one of the plugin, and of its section. */
    public String namespace() { return namespace; }

    /** The version of the sections this plugin writes; 1 when it says none. */
    public int version() { return version; }

    /** In the order of their declaration. */
    public List<SavedObject<?>> objects() { return objects; }

    // From a version before the one of the plugin, to the next
    ISaveUpgrade upgrade(int from) { return upgrades.get(from); }

    @Override
    public String toString() { return namespace + " version " + version + ", objects " + objects; }
}
