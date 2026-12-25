package io.github.mightycode.mightylib.graphics.particles.internal;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * The particles created on the main thread of one engine, for the command particles and the statistics: weakly held,
 * in their order of creation, until unloaded or collected, each under a name unique among those listed (the name
 * asked, then the name followed by #2, #3...). Main thread.
 */
public final class ParticleSystems {
    private final List<WeakReference<Particles2D>> systems = new ArrayList<>();
    // Since the last reading by the main loop
    private long simulationNanos;
    private int drawn;
    private long refused;

    /** The particles of this engine, created at the first call. */
    public static ParticleSystems of(Engine engine) {
        return MainAccess.engine().attachment(engine, ParticleSystems.class, ParticleSystems::new);
    }

    /** Lists these particles; returns their name, unique among those listed. */
    public String register(Particles2D particles, String name) {
        List<Particles2D> alive = systems();
        String unique = name;
        for (int suffix = 2; Find(alive, unique) != null; ++suffix)
            unique = name + "#" + suffix;
        systems.add(new WeakReference<>(particles));
        return unique;
    }

    /** Takes these particles out of the list; does nothing when not listed. */
    public void unregister(Particles2D particles) {
        systems.removeIf(reference -> {
            Particles2D listed = reference.get();
            return listed == null || listed == particles;
        });
    }

    /** The particles still reachable, in their order of creation. */
    public List<Particles2D> systems() {
        List<Particles2D> alive = new ArrayList<>(systems.size());
        systems.removeIf(reference -> {
            Particles2D particles = reference.get();
            if (particles == null)
                return true;
            alive.add(particles);
            return false;
        });
        return alive;
    }

    /** {@code null} for none of this name. */
    public Particles2D find(String name) {
        return Find(systems(), name);
    }

    private static Particles2D Find(List<Particles2D> among, String name) {
        for (Particles2D particles : among) {
            if (particles.name().equals(name))
                return particles;
        }
        return null;
    }

    /** One step of the simulation of some particles took so long. */
    public void countStep(long nanos) {
        simulationNanos += nanos;
    }

    /** Particles written in the batch of a view. */
    public void countDrawn(int particles) {
        drawn += particles;
    }

    /** A particle not born, its emitter being full. */
    public void countRefused() {
        ++refused;
    }

    // Without iterator nor copy: called at each frame
    private int groups() {
        int groups = 0;
        for (int i = 0; i < systems.size(); ++i) {
            Particles2D particles = systems.get(i).get();
            if (particles != null)
                groups += particles.poolCount();
        }
        return groups;
    }

    private int alive() {
        int alive = 0;
        for (int i = 0; i < systems.size(); ++i) {
            Particles2D particles = systems.get(i).get();
            if (particles != null)
                alive += particles.aliveCount();
        }
        return alive;
    }

    /** At the start of each frame: what is alive, and what was counted since the last call. */
    public void takeFrame(EngineStats stats) {
        MainUtilsAccess.stats().countParticles(stats, groups(), alive(), drawn, refused, simulationNanos);
        drawn = 0;
        refused = 0;
        simulationNanos = 0;
    }
}
