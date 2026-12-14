package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptTable;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the entities (AccessSlot). */
public final class EntitiesAccess {
    private EntitiesAccess() {}

    /** The entities a script creates, in the world of the calling entity (entities.spawn, self:spawn). */
    public interface IScriptSpawns {
        /**
         * An entity of a script at this top left corner (units): its table given as the result of the call at once,
         * the entity entering at the end of the pass.
         *
         * @param props null for none
         * @throws io.github.mightycode.mightylib.scripting.ScriptException for a script not loaded: an error of the
         *                                                                  script that calls
         */
        void spawn(IHostCall call, Entity caller, String script, float x, float y, ScriptTable props);

    }

    private static final AccessSlot<IScriptSpawns> SCRIPT_SPAWNS = new AccessSlot<>(ScriptComponent.class);

    public static IScriptSpawns scriptSpawns() { return SCRIPT_SPAWNS.get(); }

    public static void setScriptSpawns(IScriptSpawns access) { SCRIPT_SPAWNS.set(access); }
}
