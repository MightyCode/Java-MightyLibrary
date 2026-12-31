package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.ManualClock;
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

// The command physics: worlds and their clock, bodies, drawing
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
        assertEquals("2 worlds\nworld: 2 bodies, clock game\nlevel: 0 bodies, clock game", result.getMessage());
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
        assertFalse(body.getBoolean("embedded"));
        player.setPosition(1, 8);
        world.step(TICK);
        assertTrue(run("physics bodies world").getData().getJSONArray("worlds").getJSONObject(0)
                .getJSONArray("bodies").getJSONObject(0).getBoolean("embedded"), "in the floor");
        assertFalse(result.getData().getJSONArray("worlds").getJSONObject(0).getJSONArray("bodies")
                .getJSONObject(1).has("name"));

        assertEquals("2 bodies in 2 worlds", run("physics bodies").getMessage());
        assertFalse(commands.execute("physics bodies other").isSuccess());
    }

    @Test
    void zonesWithWhatTheyHold() {
        assertEquals("0 zones in 2 worlds", run("physics zones").getMessage());
        world.createZone(1, 7, 2, 1).setName("plate").setExcluded(null);
        world.createZone(0, 0, 1, 0.5f).setUserData("the owner").attachTo(player, 1, 0);
        level.createZone(0, 0, 8, 8).setEnabled(false);
        world.step(TICK);
        assertEquals("2 worlds\nworld: 2 bodies, 2 zones, clock game\nlevel: 0 bodies, 1 zone, clock game",
                run("physics").getMessage());
        assertEquals("3 zones in 2 worlds\nworld: plate at 1, 7, 2 x 1, detects actor, holds player\n"
                + "world: the owner at 2, 7, 1 x 0.5, detects actor, empty\n"
                + "level: #0 at 0, 0, 8 x 8, detects actor, disabled", run("physics zones").getMessage());

        CommandResult result = run("physics zones world");
        JSONArray zones = result.getData().getJSONArray("worlds").getJSONObject(0).getJSONArray("zones");
        assertEquals(2, zones.length());
        JSONObject plate = zones.getJSONObject(0);
        assertEquals(16, plate.getJSONArray("pixel").getInt(0));
        assertEquals(32, plate.getJSONArray("pixelSize").getInt(0));
        assertEquals("actor", plate.getJSONArray("categories").getString(0));
        assertTrue(plate.getBoolean("enabled"));
        assertEquals("player", plate.getJSONArray("bodies").getJSONObject(0).getString("name"));
        assertFalse(plate.has("attachedTo"));
        assertEquals(0, zones.getJSONObject(1).getInt("attachedTo"));
        assertFalse(commands.execute("physics zones other").isSuccess());
    }

    @Test
    void drawOnAndOff() {
        run("physics draw on level");
        assertTrue(level.isDebugDrawEnabled());
        assertFalse(world.isDebugDrawEnabled());
        assertEquals("2 worlds\nworld: 2 bodies, clock game\nlevel: 0 bodies, clock game, drawn",
                run("physics").getMessage());

        run("physics draw on");
        assertTrue(world.isDebugDrawEnabled());
        assertEquals("Drawing off: world", run("physics draw off world").getMessage());
        assertFalse(world.isDebugDrawEnabled());
        assertTrue(level.isDebugDrawEnabled());
    }

    // A world pauses with its clock: the command says it, and has no pause of its own any more
    @Test
    void listsTheClockOfEachWorld() {
        Clock clock = Engine.current().time().game().child();
        level.setClock(clock);
        clock.pause();
        clock.setScale(0.5f);
        assertEquals("2 worlds\nworld: 2 bodies, clock game\nlevel: 0 bodies, clock child paused x0.5",
                run("physics").getMessage());
        JSONObject data = run("physics").getData().getJSONArray("worlds").getJSONObject(1);
        assertEquals("child", data.getString("clock"));
        assertTrue(data.getBoolean("paused"));
        assertEquals(0.5, data.getDouble("scale"), 1e-6);

        level.setClock(new ManualClock());
        assertTrue(run("physics").getMessage().endsWith("level: 0 bodies, clock custom"));
        assertFalse(commands.execute("physics pause").isSuccess(), "no pause of its own");
        assertFalse(commands.execute("physics step").isSuccess());
        assertNotNull(player);
    }

    @Test
    void queryFindsTheBodiesOfABox() {
        // The player: pixels 16 to 24 across, 112 to 128 down; the solid row from 128 down
        JSONObject data = run("physics query --world world 0 6 4 2").getData();
        assertEquals("world", data.getString("world"));
        assertTrue(data.getBoolean("fits"));
        JSONArray bodies = data.getJSONArray("bodies");
        assertEquals(1, bodies.length());
        assertEquals(0, bodies.getJSONObject(0).getInt("index"));
        assertEquals("player", bodies.getJSONObject(0).getString("name"));
        assertEquals("ACTOR", bodies.getJSONObject(0).getString("role"));
        assertTrue(run("physics query --world world 0 6 4 2").getMessage().contains("1 body: player"));

        // Into the solid row
        data = run("physics query --world world 0 6 4 2.5").getData();
        assertFalse(data.getBoolean("fits"));
        assertTrue(run("physics query --world world 0 6 4 2.5").getMessage().contains("overlaps a solid cell"));
        // Touching the player only
        assertEquals(0, run("physics query --world world 1.5 6 4 2").getData().getJSONArray("bodies").length());
    }

    @Test
    void queryByNamesOfCategories() {
        assertEquals(2, run("physics query --world world 0 0 10 10").getData().getJSONArray("bodies").length());
        assertEquals(2, run("physics query --world world 0 0 10 10 actor").getData().getJSONArray("bodies")
                .length());
        assertEquals(0, run("physics query --world world 0 0 10 10 solid").getData().getJSONArray("bodies")
                .length());
        assertEquals(2, run("physics query 0 0 10 10 solid actor --world world").getData().getJSONArray("bodies")
                .length());
        CommandResult unknown = commands.execute("physics query --world world 0 0 10 10 crate");
        assertFalse(unknown.isSuccess());
        assertTrue(unknown.getMessage().contains("Unknown category crate"), unknown.getMessage());
    }

    @Test
    void queryOfTheOnlyWorldOrOfTheNamedOne() {
        // Two worlds: one must be named
        assertFalse(commands.execute("physics query 0 0 10 10").isSuccess());
        assertEquals(0, run("physics query --world level 0 0 10 10").getData().getJSONArray("bodies").length());
        assertTrue(run("physics query --world level 0 0 10 10").getData().getBoolean("fits"), "no grid");
        assertFalse(commands.execute("physics query --world other 0 0 10 10").isSuccess());
        level.unregister();
        assertEquals(2, run("physics query 0 0 10 10").getData().getJSONArray("bodies").length());
    }

    @Test
    void rayMeetsTheGridOrABody() {
        // Down on the player (pixels 16 to 24 across, 112 to 128 down, 16 pixels per unit), then beside it
        JSONObject data = run("physics ray --world world 1.25 0 1.25 9").getData();
        assertTrue(data.getBoolean("hit"));
        assertEquals("player", data.getJSONObject("body").getString("name"));
        assertEquals("TOP", data.getString("side"));
        assertEquals(7, data.getDouble("y"), 1e-6);
        assertEquals(7, data.getDouble("distance"), 1e-6);
        assertTrue(run("physics ray --world world 1.25 0 1.25 9").getMessage().contains("body player, side TOP"));

        data = run("physics ray --world world 1.25 0 1.25 9 solid").getData();
        assertFalse(data.has("body"));
        assertEquals(1, data.getInt("column"));
        assertEquals(8, data.getInt("row"));
        assertFalse(run("physics ray --world world 1.25 0 1.25 6").getData().getBoolean("hit"));
        assertTrue(run("physics ray --world world 1.25 0 1.25 6").getMessage().contains("nothing on the way"));

        assertFalse(commands.execute("physics ray --world world 0 0 1 1 crate").isSuccess());
        assertFalse(commands.execute("physics ray --world world 0 0 1 1e20").isSuccess());
    }

    @Test
    void queryOfAnInvalidBoxRefused() {
        CommandResult result = commands.execute("physics query --world world 0 0 0 1");
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("at least one pixel"), result.getMessage());
    }

    @Test
    void completesTheNamesOfTheWorlds() {
        List<String> words = commands.complete("physics bodies l").getCandidates();
        assertEquals(List.of("level"), words);
    }
}
