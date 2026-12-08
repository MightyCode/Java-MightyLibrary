package io.github.mightycode.mightylib.physics.arcade.internal;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.json.JSONArray;
import org.json.JSONObject;

/** The access of the engine to the package-private members of the arcade physics (AccessSlot). */
public final class PhysicsAccess {
    private PhysicsAccess() {}

    public interface IArcadeWorldAccess {
        // Name, settings, grid, bodies, pause and drawing of the world
        JSONObject describe(ArcadeWorld2D world);

        // Each body: index, name, role, position in pixels and units, remainder, size, velocity, contacts, settings
        JSONArray describeBodies(ArcadeWorld2D world);

        // Paused: step does nothing, except the steps allowed by allowSteps
        void setPaused(ArcadeWorld2D world, boolean paused);

        boolean isPaused(ArcadeWorld2D world);

        // While paused, the next count calls to step run, then the pause goes on
        void allowSteps(ArcadeWorld2D world, int count);
    }

    private static final AccessSlot<IArcadeWorldAccess> ARCADE_WORLD = new AccessSlot<>(ArcadeWorld2D.class);

    public static IArcadeWorldAccess arcadeWorld() { return ARCADE_WORLD.get(); }

    public static void setArcadeWorld(IArcadeWorldAccess access) { ARCADE_WORLD.set(access); }
}
