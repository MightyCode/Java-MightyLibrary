package io.github.mightycode.mightylib.physics.arcade.internal;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.function.BooleanSupplier;

/** The access of the engine to the package-private members of the arcade physics (AccessSlot). */
public final class PhysicsAccess {
    private PhysicsAccess() {}

    public interface IArcadeWorldAccess {
        // Name, settings, grid, bodies, clock and drawing of the world
        JSONObject describe(ArcadeWorld2D world);

        // Each body: index, name, role, position in pixels and units, remainder, size, velocity, contacts, settings
        JSONArray describeBodies(ArcadeWorld2D world);

        // Each zone: index, name, owner, box in units and pixels, categories, whether enabled, bodies in it
        JSONArray describeZones(ArcadeWorld2D world);

        // Whether the body was put in its world after the zones were last read: none lists it before the next step
        boolean isUnreadByZones(ArcadeBody body);

        // A body out of the world, that leaves no trace there until ArcadeWorld2D.add: added soon, since the settings
        // of the world (pixels per unit, categories) can still change
        ArcadeBody makeBody(ArcadeWorld2D world, EArcadeRole role, float x, float y, float width, float height);

        // Keeps the events of a body from now on, while wanted (asked at each event, during the step); null: no more,
        // those kept are forgotten
        void keepEvents(ArcadeBody body, BooleanSupplier wanted);

        // Tells the events kept of a body, in their order, then forgets them: out of the step
        void tellEvents(ArcadeBody body, IArcadeListener listener);
    }

    private static final AccessSlot<IArcadeWorldAccess> ARCADE_WORLD = new AccessSlot<>(ArcadeWorld2D.class);

    public static IArcadeWorldAccess arcadeWorld() { return ARCADE_WORLD.get(); }

    public static void setArcadeWorld(IArcadeWorldAccess access) { ARCADE_WORLD.set(access); }
}
