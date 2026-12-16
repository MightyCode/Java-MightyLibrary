package io.github.mightycode.mightylib.physics.arcade.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The arcade worlds created on the main thread of one engine, for the command physics: weakly held (registering never
 * keeps a world alive), in their order of creation, until unregistered or collected, each under a name unique among
 * the worlds listed (the name asked, then the name followed by #2, #3...). Any thread.
 */
public final class ArcadeWorlds {
    private final List<WeakReference<ArcadeWorld2D>> worlds = new ArrayList<>();

    /** The worlds of this engine, created at the first call. */
    public static ArcadeWorlds of(Engine engine) {
        return MainAccess.engine().attachment(engine, ArcadeWorlds.class, ArcadeWorlds::new);
    }

    /** Registers the world (called by its constructor); returns its name, unique among the worlds alive. */
    public synchronized String register(ArcadeWorld2D world, String name) {
        List<ArcadeWorld2D> alive = worlds();
        String unique = name;
        for (int suffix = 2; isTaken(alive, unique); ++suffix)
            unique = name + "#" + suffix;

        worlds.add(new WeakReference<>(world));
        return unique;
    }

    private static boolean isTaken(List<ArcadeWorld2D> alive, String name) {
        for (ArcadeWorld2D world : alive) {
            if (world.name().equals(name))
                return true;
        }
        return false;
    }

    /** Takes the world out of the list (its name free again); does nothing for a world not listed. */
    public synchronized void unregister(ArcadeWorld2D world) {
        worlds.removeIf(reference -> {
            ArcadeWorld2D listed = reference.get();
            return listed == null || listed == world;
        });
    }

    /** The worlds still reachable, in their order of creation (the others forgotten). */
    public synchronized List<ArcadeWorld2D> worlds() {
        List<ArcadeWorld2D> alive = new ArrayList<>();
        worlds.removeIf(reference -> {
            ArcadeWorld2D world = reference.get();
            if (world == null)
                return true;
            alive.add(world);
            return false;
        });
        return alive;
    }

    /** The world alive of this name, {@code null} for none. */
    public synchronized ArcadeWorld2D find(String name) {
        for (ArcadeWorld2D world : worlds()) {
            if (world.name().equals(name))
                return world;
        }
        return null;
    }
}
