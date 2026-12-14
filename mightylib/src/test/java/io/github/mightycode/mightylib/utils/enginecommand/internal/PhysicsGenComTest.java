package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The command physics: worlds, bodies, drawing, pause and steps
@ExtendWith(BareEngineExtension.class)
class PhysicsGenComTest {
    private static final float TICK = 1 / 60f;

    private Commands commands;
    private ArcadeWorld2D world;
    private ArcadeWorld2D level;
    private ArcadeBody player;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.current();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new PhysicsGenCom(() -> ArcadeWorlds.of(engine)),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));

        world = new ArcadeWorld2D().setPixelsPerUnit(16).setGravity(0, 60)
                .setGrid(new ArrayArcadeGrid(10, 10, 16).fill(0, 8, 10, 1, EArcadeCell.SOLID));
        player = world.createActor(1, 7, 0.5f, 1).setName("player");
        world.createActor(3, 1, 1, 1);
        level = new ArcadeWorld2D("level");
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    @Test
    void listsTheWorlds() {
        CommandResult result = run("physics");
        assertEquals("2 worlds\nworld: 2 bodies\nlevel: 0 bodies", result.getMessage());
        JSONArray worlds = result.getData().getJSONArray("worlds");
        assertEquals("world", worlds.getJSONObject(0).getString("name"));
        assertEquals(16, worlds.getJSONObject(0).getDouble("pixelsPerUnit"));
        assertEquals(16, worlds.getJSONObject(0).getJSONObject("grid").getInt("cellSize"));
        assertFalse(worlds.getJSONObject(1).has("grid"));
    }

    @Test
    void bodiesInJson() {
        world.step(TICK);
        CommandResult result = run("physics bodies world");
        assertEquals("2 bodies in 1 world", result.getMessage());

        JSONObject body = result.getData().getJSONArray("worlds").getJSONObject(0).getJSONArray("bodies")
                .getJSONObject(0);
        assertEquals("player", body.getString("name"));
        assertEquals("ACTOR", body.getString("role"));
        assertEquals(0, body.getInt("index"));
        assertEquals(16, body.getJSONArray("pixel").getInt(0));
        assertEquals(112, body.getJSONArray("pixel").getInt(1));
        assertEquals(1, body.getJSONArray("position").getDouble(0), 1e-6);
        assertEquals(8, body.getJSONArray("pixelSize").getInt(0));
        assertEquals("BOTTOM", body.getJSONArray("contacts").getString(0));
        assertEquals("actor", body.getJSONArray("categories").getString(0), "the categories by name");
        assertEquals(1, body.getJSONArray("categories").length());
        assertEquals("solid", body.getJSONArray("mask").getString(0));
        assertFalse(result.getData().getJSONArray("worlds").getJSONObject(0).getJSONArray("bodies")
                .getJSONObject(1).has("name"));

        assertEquals("2 bodies in 2 worlds", run("physics bodies").getMessage());
        assertFalse(commands.execute("physics bodies other").isSuccess());
    }

    @Test
    void drawOnAndOff() {
        run("physics draw on level");
        assertTrue(level.isDebugDrawEnabled());
        assertFalse(world.isDebugDrawEnabled());
        assertEquals("2 worlds\nworld: 2 bodies\nlevel: 0 bodies, drawn", run("physics").getMessage());

        run("physics draw on");
        assertTrue(world.isDebugDrawEnabled());
        assertEquals("Drawing off: world", run("physics draw off world").getMessage());
        assertFalse(world.isDebugDrawEnabled());
        assertTrue(level.isDebugDrawEnabled());
    }

    @Test
    void pauseStepsThenResume() {
        ArcadeBody falling = world.bodies().get(1);
        run("physics pause world");
        world.step(TICK);
        world.step(TICK);
        assertEquals(0, falling.velocityY(), "paused: step does nothing");
        assertTrue(run("physics").getMessage().contains("world: 2 bodies, paused"));

        assertEquals("1 step allowed: world", run("physics step").getMessage());
        world.step(TICK);
        world.step(TICK);
        assertEquals(1, falling.velocityY(), 1e-5, "one step only");

        run("physics step 3 world");
        for (int i = 0; i < 5; ++i)
            world.step(TICK);
        assertEquals(4, falling.velocityY(), 1e-5, "three more steps");

        run("physics resume");
        world.step(TICK);
        assertEquals(5, falling.velocityY(), 1e-5);
        assertFalse(commands.execute("physics step").isSuccess(), "no world paused");
        assertNotNull(player);
    }

    @Test
    void completesTheNamesOfTheWorlds() {
        List<String> words = commands.complete("physics bodies l").getCandidates();
        assertEquals(List.of("level"), words);
    }
}
