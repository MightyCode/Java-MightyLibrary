package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The entity worlds created on the main thread of one engine, for the command entities: weakly held (registering never
 * keeps a world alive), in their order of creation, until unregistered or collected, each under a name unique among
 * the worlds listed (the name asked, then the name followed by #2, #3...). Any thread.
 */
public final class EntityWorlds {
    private final List<WeakReference<EntityWorld>> worlds = new ArrayList<>();

    /** The worlds of this engine, created at the first call. */
    public static EntityWorlds of(Engine engine) {
        return MainAccess.engine().attachment(engine, EntityWorlds.class, EntityWorlds::new);
    }

    /** Registers the world (called by its constructor); returns its name, unique among the worlds alive. */
    public synchronized String register(EntityWorld world, String name) {
        List<EntityWorld> alive = worlds();
        String unique = name;
        for (int suffix = 2; isTaken(alive, unique); ++suffix)
            unique = name + "#" + suffix;

        worlds.add(new WeakReference<>(world));
        return unique;
    }

    private static boolean isTaken(List<EntityWorld> alive, String name) {
        for (EntityWorld world : alive) {
            if (world.name().equals(name))
                return true;
        }
        return false;
    }

    /** Takes the world out of the list (its name free again); does nothing for a world not listed. */
    public synchronized void unregister(EntityWorld world) {
        worlds.removeIf(reference -> {
            EntityWorld listed = reference.get();
            return listed == null || listed == world;
        });
    }

    /** The worlds still reachable, in their order of creation (the others forgotten). */
    public synchronized List<EntityWorld> worlds() {
        List<EntityWorld> alive = new ArrayList<>();
        worlds.removeIf(reference -> {
            EntityWorld world = reference.get();
            if (world == null)
                return true;
            alive.add(world);
            return false;
        });
        return alive;
    }

    /** The world alive of this name, {@code null} for none. */
    public synchronized EntityWorld find(String name) {
        for (EntityWorld world : worlds()) {
            if (world.name().equals(name))
                return world;
        }
        return null;
    }
}
