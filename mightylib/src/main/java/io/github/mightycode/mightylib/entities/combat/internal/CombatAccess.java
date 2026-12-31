package io.github.mightycode.mightylib.entities.combat.internal;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.EntityCombat;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the combat (AccessSlot). */
public final class CombatAccess {
    private CombatAccess() {}

    /** What a world asks of its combat. */
    public interface ICombat {
        /** The combat of the world (EntityWorld.combat makes it once). */
        EntityCombat create(EntityWorld world);

        /**
         * Counts down the times of the hurtboxes of the active entities, then collects the hits of the active
         * hitboxes and delivers them (EntityWorld.update, after the entities, before the signals).
         *
         * @param seconds the duration of the pass
         */
        void resolve(EntityCombat combat, float seconds);

        /** The box of the previous hitbox, whatever gives it (a script reloaded). */
        void copyBox(Hitbox hitbox, Hitbox previous);

        /** The times left and the direction of the last hit of the previous hurtbox (a script reloaded). */
        void copyLastHit(Hurtbox hurtbox, Hurtbox previous);
    }

    private static final AccessSlot<ICombat> COMBAT = new AccessSlot<>(EntityCombat.class);

    public static ICombat combat() { return COMBAT.get(); }

    public static void setCombat(ICombat access) { COMBAT.set(access); }
}
