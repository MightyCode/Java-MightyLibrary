package io.github.mightycode.mightylib.scripting;

import io.github.mightycode.mightylib.resources.map.MapProperties;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A flat table a script gave to an argument {@link EScriptType#TABLE}: its booleans, integers, numbers and strings as
 * properties (as those of an object of a map), and its entities apart, by name, as the handles of the script system
 * ({@link IHostCall#handle}). Valid after the call.
 */
public final class ScriptTable {
    private final MapProperties values;
    private final List<String> entityNames;
    private final long[] entityHandles;

    /**
     * @param values        the simple values
     * @param entityNames   the names of the entities, in the order of their handles
     * @param entityHandles their handles, never 0
     */
    public ScriptTable(MapProperties values, List<String> entityNames, long[] entityHandles) {
        this.values = Objects.requireNonNull(values, "values");
        this.entityNames = List.copyOf(entityNames);
        if (entityHandles.length != entityNames.size())
            throw new IllegalArgumentException(entityNames.size() + " names for " + entityHandles.length
                    + " handles");
        this.entityHandles = Arrays.copyOf(entityHandles, entityHandles.length);
    }

    /** The booleans, integers, numbers and strings of the table. */
    public MapProperties values() {
        return values;
    }

    /** The number of entities of the table. */
    public int entityCount() {
        return entityNames.size();
    }

    /** The name of the entity of this index, from 0. */
    public String entityName(int index) {
        return entityNames.get(index);
    }

    /** The handle of the entity of this index, from 0 ({@code ScriptComponent.entity} reads its entity). */
    public long entityHandle(int index) {
        return entityHandles[index];
    }

    @Override
    public String toString() {
        return "ScriptTable" + values + " entities " + entityNames;
    }
}
