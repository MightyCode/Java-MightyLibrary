package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.EArcadeSide;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;

/** The callbacks of the script of an entity about its body, called by its ArcadeBodyComponent during its update. */
public final class BodyCallbacks {
    /** A side of the body hit something: not onHit, a blow of the combat. */
    public static final String HIT = "onBodyHit";
    public static final String LAND = "onLand";
    public static final String LEAVE_GROUND = "onLeaveGround";
    public static final String CRUSH = "onCrush";
    public static final String EMBED = "onEmbed";

    private BodyCallbacks() {}

    /** onBodyHit(side, speed, other): other nil for a tile, or a body without entity in a world. */
    public static void hit(Entity entity, EArcadeSide side, float speed, ArcadeBody other) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null || script.function(HIT) == null)
            return;
        IScriptRef table = tableOf(script, other);
        try {
            IScriptCall call = script.call(HIT);
            if (call != null)
                invoke(call.arg(SideName(side)).arg((double) speed), table);
        } finally {
            release(table);
        }
    }

    public static void land(Entity entity) {
        invoke(entity, LAND);
    }

    public static void leaveGround(Entity entity) {
        invoke(entity, LEAVE_GROUND);
    }

    /** onCrush(solid): nil for a solid without entity in a world. */
    public static void crush(Entity entity, ArcadeBody solid) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null || script.function(CRUSH) == null)
            return;
        IScriptRef table = tableOf(script, solid);
        try {
            IScriptCall call = script.call(CRUSH);
            if (call != null)
                invoke(call, table);
        } finally {
            release(table);
        }
    }

    public static void embed(Entity entity) {
        invoke(entity, EMBED);
    }

    private static void invoke(Entity entity, String callback) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        IScriptCall call = script == null ? null : script.call(callback);
        if (call != null)
            call.invoke();
    }

    // The table of the entity of the body, null for none: taken before the call begins, a call being built allows no
    // other use of the script service
    private static IScriptRef tableOf(ScriptComponent script, ArcadeBody body) {
        return body != null && body.userData() instanceof Entity ? script.tableOf((Entity) body.userData()) : null;
    }

    // With the table as the last argument, nil for null
    private static void invoke(IScriptCall call, IScriptRef table) {
        if (table == null)
            call.argNone().invoke();
        else
            call.arg(table).invoke();
    }

    private static void release(IScriptRef table) {
        if (table != null)
            table.release();
    }

    // The name of a side for the scripts: onBodyHit, body:isOnWall, physics.rayCast
    public static String SideName(EArcadeSide side) {
        switch (side) {
            case LEFT:
                return "left";
            case RIGHT:
                return "right";
            case TOP:
                return "top";
            default:
                return "bottom";
        }
    }
}
