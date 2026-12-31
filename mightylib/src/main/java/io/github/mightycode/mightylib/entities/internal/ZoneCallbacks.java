package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;

/** The callbacks of the script of an entity about its zone, called by its ArcadeZoneComponent during its update. */
public final class ZoneCallbacks {
    public static final String ENTER = "onZoneEnter";
    public static final String EXIT = "onZoneExit";

    private ZoneCallbacks() {}

    /** onZoneEnter(other). */
    public static void enter(Entity entity, Entity other) {
        call(entity, ENTER, other);
    }

    /** onZoneExit(other): nil for an entity gone from its world, or about to. */
    public static void exit(Entity entity, Entity other) {
        call(entity, EXIT, other.isInWorld() ? other : null);
    }

    private static void call(Entity entity, String callback, Entity other) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        if (script == null || script.function(callback) == null)
            return;
        // Taken before the call begins: a call being built allows no other use of the script service
        IScriptRef table = other == null ? null : script.tableOf(other);
        try {
            IScriptCall call = script.call(callback);
            if (call == null)
                return;
            if (table == null)
                call.argNone().invoke();
            else
                call.arg(table).invoke();
        } finally {
            if (table != null)
                table.release();
        }
    }
}
