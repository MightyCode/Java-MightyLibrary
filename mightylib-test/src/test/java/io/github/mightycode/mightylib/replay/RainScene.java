package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeZone;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scenes.Scene;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

// A small whole game of its own kind: drops fall at random on a cart that the arrows push, a click freezes the time, the
// best score and the ground dug by the drops are in the save. The mistakes that break a replay are asked by its fields
final class RainScene extends Scene {
    static final Option<Integer> DROPS = Option.integer("test_rain:drops", 1, 1, 5);
    static final Identifier SCORE = Identifier.parse("test_rain:score");
    static final String SLOT = "rain";
    private static final float SPEED = 120;
    private static final float GROUND = 200;
    private static final int CELL = 16;
    private static final int CELLS = 40;

    // A draw outside of the streams of the engine
    static boolean unseeded;
    // The tick that throws; 0 for none
    static int failsAt;

    private final List<Entity> drops = new ArrayList<>();
    private EntityWorld world;
    // One row, each cell dug where a drop falls
    private TileMapInstance ground;
    // Before the first tick: the ground of the save
    int dugAtLaunch;
    private ArcadeWorld2D physics;
    private ArcadeBody cart;
    // Notices the cart, tells nothing
    ArcadeZone shelter;
    private SeededRandom random;
    // The tick that asks for another scene; 0 for none
    int leavesAt;
    int score;
    int ticks;
    float place;

    static void reset() {
        unseeded = false;
        failsAt = 0;
    }

    private SavedValues saved() {
        if (!engine().saves().hasCurrent())
            engine().saves().create(SLOT);
        return engine().saves().current().section("test_rain").values();
    }

    @Override
    public void launch(String[] args) {
        random = engine().random().game();
        physics = new ArcadeWorld2D();
        cart = physics.createActor(100 + random.range(0, 50), GROUND, 16, 8);
        shelter = physics.createZone(100, GROUND, 60, 8);
        saved();
        world = new EntityWorld().setPhysics(physics).setStates(engine().saves().current().states());
        TileMap map = new TileMap("ground", "ground");
        map.setLayers(new Vector2i(CELLS, 1), List.of(new TileLayer(new Vector2i(CELLS, 1))));
        ground = world.spawnMap(world.instance(map), 0, GROUND).tiles();
        dugAtLaunch = dug();
        engine().replays().addCheck(SCORE, hash -> hash.add(score).add(saved().getInt("best", 0)));
    }

    int dug() {
        return ground.changes().count();
    }

    void dig(int cell) {
        ground.setTileType(0, cell, 0, -1);
    }

    private void addDrop() {
        Entity drop = new Entity().setBox(random.range(0f, 300f), 0, 2, 2);
        drops.add(drop);
        world.add(drop);
    }

    @Override
    public void update() {
        super.update();
        ++ticks;
        if (ticks == failsAt)
            throw new IllegalStateException("the cart broke");

        if (ticks == leavesAt)
            sceneManager().setNewScene(new RainScene(), new String[0]);

        float way = (inputs().getKeyboardManager().getKeyState(GLFW_KEY_RIGHT) ? 1 : 0)
                - (inputs().getKeyboardManager().getKeyState(GLFW_KEY_LEFT) ? 1 : 0);
        cart.setVelocity(way * SPEED, 0);
        if (inputs().getMouseManager().buttonPressed(GLFW_MOUSE_BUTTON_LEFT))
            engine().time().game().freeze(0.1f);
        for (int i = 0; i < engine().options().get(DROPS); ++i) {
            if (random.chance(0.1f))
                addDrop();
        }
        physics.step();
        world.update();
        place = cart.x();

        float moved = SPEED * engine().time().deltaTime();
        for (int i = drops.size() - 1; i >= 0; --i) {
            Entity drop = drops.get(i);
            drop.setPosition(unseeded ? (float) Math.random() : drop.x(), drop.y() + moved);
            if (drop.y() < GROUND)
                continue;
            dig((int) drop.x() / CELL);
            if (Math.abs(drop.x() - cart.x()) < 40)
                catchDrop();
            drops.remove(i);
            world.remove(drop);
        }
    }

    private void catchDrop() {
        ++score;
        if (score <= saved().getInt("best", 0))
            return;
        saved().setInt("best", score);
        CompletableFuture<Void> ignored = engine().saves().write();
    }
}
