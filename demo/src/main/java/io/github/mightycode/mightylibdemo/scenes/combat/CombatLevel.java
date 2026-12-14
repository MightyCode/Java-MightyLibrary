package io.github.mightycode.mightylibdemo.scenes.combat;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

/**
 * The arena of Combat2D without GL: a floor and two walls, the player of Java ({@link CombatPlayer}), an enemy, a
 * lever and a dummy of Lua (scripts/demo/combat*.lua), a door that the lever opens. One step of the level: the
 * physics, then the entities and the hits of their combat. Made on the main thread of an engine whose resources
 * hold the batch {@link #BATCH}.
 */
public final class CombatLevel implements AutoCloseable {
    public static final String BATCH = "combat";
    /** The category of the things the player strikes and the enemy does not. */
    public static final String PROP = "prop";
    /** One step of the level, seconds. */
    public static final float STEP = 1f / 60f;
    /** One unit of the level is a tile of 16 pixels. */
    public static final float PIXELS_PER_UNIT = 16;
    public static final float WIDTH = 30, FLOOR = 10;
    // Units per second squared
    private static final float GRAVITY = 40;

    /** What the scene adds to the entities to show them (sprites); nothing in the tests. */
    public interface IDecor {
        void decorate(Entity entity, String kind);
    }

    private final EntityWorld world;
    private final ArcadeWorld2D physics;
    private final CombatPlayer player;
    private final Entity enemy;
    private final Entity lever;
    private final CombatDoor door;
    private final Entity dummy;
    private final CombatScript script = CombatScript.Tour();
    private final CombatInput scripted = new CombatInput();
    private long step;
    private boolean replaying = true;

    /**
     * @param withDummy the dummy, whose animation needs GL (false in the tests)
     */
    public CombatLevel(boolean withDummy, IDecor decor) {
        physics = new ArcadeWorld2D("combat").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY);
        world = new EntityWorld("combat");
        world.setPhysics(physics);

        solid("floor", -1, FLOOR, WIDTH + 2, 1, decor);
        solid("wallLeft", -1, 0, 1, FLOOR, decor);
        solid("wallRight", WIDTH, 0, 1, FLOOR, decor);
        player = new CombatPlayer(physics, 2, FLOOR - CombatPlayer.HEIGHT);
        decor.decorate(player, "player");
        // An actor: blocked by the solids only, it walks through the enemy
        world.add(player);

        lever = scripted("lever", 5.5f, FLOOR - 1, 0.5f, 1, "demo/combatlever", MapProperties.EMPTY, decor);
        enemy = scripted("enemy", 12, FLOOR - 1, 1, 1, "demo/combatenemy",
                MapProperties.builder().decimal("left", 9).decimal("right", 17).build(), decor);
        door = new CombatDoor(physics, 20, FLOOR - 4, 1, 4);
        decor.decorate(door, "door");
        world.add(door);
        dummy = withDummy ? scripted("dummy", 24, FLOOR - 1, 1, 1, "demo/combatdummy", MapProperties.EMPTY, decor)
                : null;
    }

    private void solid(String name, float x, float y, float width, float height, IDecor decor) {
        Entity solid = new Entity(name).setBox(x, y, width, height);
        solid.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        decor.decorate(solid, "solid");
        world.add(solid);
    }

    private Entity scripted(String name, float x, float y, float width, float height, String script,
                            MapProperties properties, IDecor decor) {
        Entity entity = new Entity(name).setBox(x, y, width, height);
        decor.decorate(entity, name);
        entity.add(new ScriptComponent(script, properties));
        world.add(entity);
        return entity;
    }

    /**
     * One step: the commands of the tour while it replays (the commands given otherwise), the physics, then the
     * entities and their hits. Main thread.
     *
     * @param commands the commands of the player once the tour stopped; null for none
     */
    public void step(CombatInput commands) {
        if (replaying && !script.write(step, scripted))
            replaying = false;
        if (replaying || commands == null)
            player.command(scripted);
        else
            player.command(commands);
        physics.step(STEP);
        world.update(STEP);
        ++step;
    }

    /** Stops the tour: the commands given to {@link #step} drive the player. */
    public void takeHand() {
        replaying = false;
        scripted.clear();
    }

    public boolean isReplaying() {
        return replaying;
    }

    /** The phase of the tour at this step, empty once it stopped. */
    public String phase() {
        return replaying ? script.phase(step) : "";
    }

    public CombatScript script() {
        return script;
    }

    public long steps() {
        return step;
    }

    public EntityWorld world() {
        return world;
    }

    public ArcadeWorld2D physics() {
        return physics;
    }

    public CombatPlayer player() {
        return player;
    }

    public Entity enemy() {
        return enemy;
    }

    public Entity lever() {
        return lever;
    }

    public CombatDoor door() {
        return door;
    }

    /** The dummy, null without it. */
    public Entity dummy() {
        return dummy;
    }

    /** The damage the enemy took and the hits it gave (its script), 0, 0 while its script does not run. */
    public int[] enemyStats() {
        IScriptCall call = call(enemy, "stats");
        if (call == null || !call.invoke(2))
            return new int[]{0, 0};
        return new int[]{(int) call.number(0), (int) call.number(1)};
    }

    /** The damage the dummy took (its script), 0 without dummy or while its script does not run. */
    public int dummyTaken() {
        IScriptCall call = dummy == null ? null : call(dummy, "stats");
        return call != null && call.invoke(1) ? (int) call.number(0) : 0;
    }

    /** The lever is on (its script), false while its script does not run. */
    public boolean isLeverOn() {
        IScriptCall call = call(lever, "isOn");
        return call != null && call.invoke(1) && call.bool(0);
    }

    // A function of the script of the entity with self given, null when its script does not run
    private static IScriptCall call(Entity entity, String function) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        IScriptFunction defined = script == null || script.isDisabled() ? null : script.function(function);
        return defined == null ? null : defined.call().arg(script.self());
    }

    @Override
    public void close() {
        world.clear();
        world.unregister();
        physics.unregister();
    }
}
