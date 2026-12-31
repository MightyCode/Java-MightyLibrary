package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.entities.ArcadeZoneComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityComponent;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.ShakeComponent;
import io.github.mightycode.mightylib.entities.TilesComponent;
import io.github.mightycode.mightylib.entities.combat.EntityCombat;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.scheduling.Scheduler;
import io.github.mightycode.mightylib.scripting.IHostCall;
import io.github.mightycode.mightylib.scripting.ScriptTable;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the engine to the package-private members of the entities (AccessSlot). */
public final class EntitiesAccess {
    private EntitiesAccess() {}

    /** The entities a script creates, in the world of the calling entity (spawn, effect, burst). */
    public interface IScriptSpawns {
        /**
         * An entity of a script at this top left corner (units): its table given as the result of the call at once,
         * the entity entering at the end of the pass; nil and nothing made while the room of the caller is removed or
         * its world cleared.
         *
         * @param props null for none
         * @throws io.github.mightycode.mightylib.scripting.ScriptException for a script not loaded: an error of the
         *                                                                  script that calls
         */
        void spawn(IHostCall call, Entity caller, String script, float x, float y, ScriptTable props);

        /**
         * A one-shot effect: an entity without script that plays this clip of a set once, the origin of its frames at
         * this point (units), removed at the end of the clip; made by the world of the caller (EntityWorld.effect).
         *
         * @param options null for none: scale, scaleX, scaleY, flipX, flipY, layer, depth, speed, velocityX,
         *                velocityY, and the entity attachTo
         * @throws io.github.mightycode.mightylib.scripting.ScriptException for a set not loaded, a clip unknown or
         *                                                                  one that loops, an option unknown or
         *                                                                  refused
         */
        void effect(IHostCall call, Entity caller, String set, String clip, float x, float y, ScriptTable options);

        /**
         * A particle effect played once at this point (units) by the particles of the world of the caller, at its
         * layer and its depth.
         *
         * @param options null for none: layer, depth, rotation (degrees), scale, scaleX, scaleY, tint, clip, region,
         *                velocityX, velocityY
         * @throws io.github.mightycode.mightylib.scripting.ScriptException for an effect not loaded or one that emits
         *                                                                  without end, an option unknown or refused
         */
        void burst(Entity caller, String effect, float x, float y, ScriptTable options);

        /**
         * The resources the scripts of the world of the entity are read in (its script source, else the engine of
         * the thread), the sets of animations they name included; null for none.
         */
        Resources resourcesOf(Entity entity);

        /**
         * False while the room of the calling entity is removed or its world cleared, or once it is in no world: what
         * its script makes then would stay after its room.
         */
        boolean takesCreatedBy(Entity caller);
    }

    /** What the commands ask of the scripts of the entities. */
    public interface IScriptReloads {
        /**
         * The next version taken of the script of the entity runs {@code init} again for every entity of the script,
         * in place of {@code onReload}; nothing for an entity whose script does not run. Main thread.
         */
        void restart(Entity entity);
    }

    /** What the combat of a world (entities.combat) asks of its world. */
    public interface IWorldHits {
        /**
         * The onHit (landed false: the target) or onHitLanded (landed true: the attacker) of each attached component
         * of the entity, in their order, then of the entity, while it stays in its world; a hook that throws removes
         * the entity (ERROR). Called by the resolution of the world, during its pass.
         */
        void deliverHit(Entity entity, Hit hit, boolean landed);

        /** The rank of the entity in its world: the order of its addition. */
        long order(Entity entity);

        /** The combat of the world, null while none was made (EntityWorld.combat makes it): for the readers. */
        EntityCombat existingCombat(EntityWorld world);
    }

    /** What the commands read of an entity. */
    public interface IEntityState {
        /** The scheduler of the entity, null while none was asked for (Entity.scheduler makes it). */
        Scheduler existingScheduler(Entity entity);
    }

    /** What the declarations of the engine keep of a component made again by a reload (IDeclarationReader.keep). */
    public interface IComponentStates {
        /** onAwake was called: before it, what starts with the entity (a sound, a route) has not started. */
        boolean isAwoken(EntityComponent component);

        /** The entities already told in by the zone that this one replaces: they do not enter again. */
        void resumeZone(ArcadeZoneComponent zone, List<Entity> told);

        /** The box of the previous zone, nothing when it has none of its own. */
        void copyZoneBox(ArcadeZoneComponent zone, ArcadeZoneComponent previous);

        /** The visibility and the cut of the previous tiles, with their offset and their size when asked. */
        void copyTiles(TilesComponent tiles, TilesComponent previous, boolean offset, boolean size);

        /** The flash of the component, taken from it: its removal does not stop it. */
        SpriteFlash takeFlash(FlashComponent flash);

        void resumeFlash(FlashComponent flash, SpriteFlash state);

        /** The shake running, null for none. */
        Shaking2D shaking(ShakeComponent shake);
    }

    private static final AccessSlot<IComponentStates> COMPONENT_STATES = new AccessSlot<>(ScriptComponent.class);

    public static IComponentStates componentStates() { return COMPONENT_STATES.get(); }

    public static void setComponentStates(IComponentStates access) { COMPONENT_STATES.set(access); }

    private static final AccessSlot<IScriptSpawns> SCRIPT_SPAWNS = new AccessSlot<>(ScriptComponent.class);
    private static final AccessSlot<IScriptReloads> SCRIPT_RELOADS = new AccessSlot<>(ScriptComponent.class);
    private static final AccessSlot<IWorldHits> WORLD_HITS = new AccessSlot<>(EntityWorld.class);

    private static final AccessSlot<IEntityState> ENTITY_STATE = new AccessSlot<>(Entity.class);

    public static IEntityState entityState() { return ENTITY_STATE.get(); }

    public static void setEntityState(IEntityState access) { ENTITY_STATE.set(access); }

    public static IWorldHits worldHits() { return WORLD_HITS.get(); }

    public static void setWorldHits(IWorldHits access) { WORLD_HITS.set(access); }

    public static IScriptSpawns scriptSpawns() { return SCRIPT_SPAWNS.get(); }

    public static void setScriptSpawns(IScriptSpawns access) { SCRIPT_SPAWNS.set(access); }

    public static IScriptReloads scriptReloads() { return SCRIPT_RELOADS.get(); }

    public static void setScriptReloads(IScriptReloads access) { SCRIPT_RELOADS.set(access); }
}
