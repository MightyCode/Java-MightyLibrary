package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.HitFilters;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

/**
 * The example of the page about combat: a knight made in Java that strikes with a hitbox, a slime that walks and is
 * knocked back, then invincible for a while, a hit stop when a blow lands.
 */
public final class SwordFight {
    private SwordFight() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new FightPlugin());
    }

    // @start region=categories
    private static final class FightPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "fight";
        }

        @Override
        public void register(EngineRegistry registry) {
            // The categories of collision of the game: solid and actor are the engine's. They say who hits whom
            registry.physics().category("enemy");
        }
    }
    // @end

    /** A room of 20 x 4 units: a floor and two walls. */
    public static EntityWorld room(ArcadeWorld2D physics) {
        physics.setGravity(0, 30);
        physics.createKinematic(0, 4, 20, 1);
        physics.createKinematic(-1, 0, 1, 4);
        physics.createKinematic(20, 0, 1, 4);
        EntityWorld world = new EntityWorld("fight-room");
        world.setPhysics(physics);
        return world;
    }

    // @start region=knight
    /** The knight: a hurtbox on its body, a hitbox for its sword that is off until a strike. */
    public static final class Knight extends Entity {
        private final Hitbox sword;
        private final Hurtbox body;
        private float strikeLeft;
        private int landed;

        public Knight(ArcadeWorld2D physics, float x) {
            super("knight");
            setBox(x, 2, 1, 2);
            add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
            CollisionCategories categories = physics.collisionCategories();
            // The hurtbox is in the category actor by default, the hitbox hits every category by default: the
            // sword is limited to the enemies
            body = add(new Hurtbox()).setInvincibleTime(1);
            sword = add(new Hitbox(1, 0, 1.5f, 2)).setMask(categories.mask("enemy")).setDamage(2)
                    .setAttack("slash").setDirection(1, 0).setKnockback(8, 4, 0.25f).deactivate();
        }

        /** A strike: the sword hits for a tenth of a second, each enemy at most once. */
        public void strike() {
            sword.deactivate().activate();
            strikeLeft = 0.1f;
        }

        @Override
        protected void update(float seconds) {
            if (strikeLeft > 0 && (strikeLeft -= seconds) <= 0)
                sword.deactivate();
        }

        // @start region=hitstop
        @Override
        protected void onHitLanded(Hit hit) {
            ++landed;
            // The game stops for 60 real milliseconds: the blow weighs
            Engine.current().time().game().freeze(0.06f);
        }
        // @end

        public int landed() {
            return landed;
        }

        public Hurtbox hurtbox() {
            return body;
        }
    }
    // @end

    // @start region=slime
    /** A slime that walks to the left, unless a blow is pushing it. */
    public static final class Slime extends Entity {
        private final ArcadeBodyComponent body;
        private final Hurtbox hurtbox;
        private float damageTaken;

        public Slime(ArcadeWorld2D physics, String name, float x) {
            super(name);
            setBox(x, 3, 1, 1);
            body = add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
            hurtbox = add(new Hurtbox()).setCategories(physics.collisionCategories().bit("enemy"))
                    .setInvincibleTime(0.5f);
        }

        @Override
        protected void update(float seconds) {
            // The hit set the velocity of the body once: a controller that sets its own velocity at each tick would
            // erase the knockback at once
            if (hurtbox.knockbackRemaining() <= 0)
                // The body exists once the entity is in its world
                body.body().setVelocityX(-1);
        }

        @Override
        protected void onHit(Hit hit) {
            damageTaken += hit.damage();
        }

        public float damageTaken() {
            return damageTaken;
        }

        public Hurtbox hurtbox() {
            return hurtbox;
        }
    }
    // @end

    // @start region=filter
    /** The rules of the game on top of the engine's: a ghost is hurt by no sword. */
    public static void ghostsAreImmune(EntityWorld world) {
        world.combat().setFilter(HitFilters.DEFAULT.and((hitbox, hurtbox) ->
                !"slash".equals(hitbox.attack()) || !"ghost".equals(hurtbox.entity().name())));
    }
    // @end

    // @start region=walls
    /** No blow through a wall nor a closed door. */
    public static void wallsStopTheBlows(EntityWorld world, ArcadeWorld2D physics) {
        world.combat().setFilter(HitFilters.DEFAULT.and(HitFilters.NotThroughSolids(physics)));
    }
    // @end

    /** The body of an entity, for the tests. */
    static ArcadeBody bodyOf(Entity entity) {
        return entity.component(ArcadeBodyComponent.class).body();
    }
}
