package io.github.mightycode.mightylib.entities;

import java.util.Arrays;

/**
 * The handles of the entities the scripts of one engine reach: an index in the low 32 bits and a generation above
 * (never 0), so that a handle kept by a script after its entity left is refused. Finding the entity of a handle reads
 * two arrays; an index is reused once released, with the next generation. Main thread of the engine.
 */
final class EntityHandles {
    private static final long INDEX_MASK = 0xFFFFFFFFL;

    private Entity[] entities = new Entity[64];
    private int[] generations = new int[64];
    private int[] free = new int[64];
    private int freeCount;
    // Indexes used at least once: [0, used)
    private int used;
    private int live;

    /** The handle of the entity, given at its first call (until {@link #release}). */
    long handle(Entity entity) {
        long handle = entity.scriptHandle();
        if (handle != 0 && get(handle) == entity)
            return handle;

        int index;
        if (freeCount > 0) {
            index = free[--freeCount];
        } else {
            if (used == entities.length) {
                entities = Arrays.copyOf(entities, used * 2);
                generations = Arrays.copyOf(generations, used * 2);
            }
            index = used++;
            generations[index] = 1;
        }
        entities[index] = entity;
        ++live;
        handle = ((long) generations[index] << 32) | index;
        entity.setScriptHandle(handle);
        return handle;
    }

    /** The entity of a handle, {@code null} for one released (or never given). */
    Entity get(long handle) {
        long index = handle & INDEX_MASK;
        if (index >= used)
            return null;
        int at = (int) index;
        if (generations[at] != (int) (handle >>> 32))
            return null;
        return entities[at];
    }

    /**
     * Takes the handle of the entity back: refused from now on, its index given again with the next generation.
     *
     * @return the handle released, 0 when the entity had none
     */
    long release(Entity entity) {
        long handle = entity.scriptHandle();
        if (handle == 0 || get(handle) != entity)
            return 0;
        int index = (int) (handle & INDEX_MASK);
        entities[index] = null;
        int generation = generations[index] + 1;
        // The generation stays positive and never 0, so that no handle is 0
        generations[index] = generation <= 0 ? 1 : generation;
        if (freeCount == free.length)
            free = Arrays.copyOf(free, freeCount * 2);
        free[freeCount++] = index;
        --live;
        entity.setScriptHandle(0);
        return handle;
    }

    /** The handles given and not released. */
    int size() {
        return live;
    }
}
