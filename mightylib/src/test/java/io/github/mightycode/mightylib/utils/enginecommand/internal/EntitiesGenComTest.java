package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The command entities: worlds, entities filtered, one entity, signals, states, drawing
@ExtendWith(BareEngineExtension.class)
class EntitiesGenComTest {
    private static final float TICK = 1 / 60f;

    private Commands commands;
    private EntityWorld world;
    private Lever lever;
    // Kept: the worlds are listed weakly
    private EntityWorld menu;

    static final class Lever extends Entity {
        final List<String> received = new ArrayList<>();

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            received.add(signal + "=" + value);
            state().setBool("on", true);
        }
    }

    static final class Door extends Entity {}

    private static TileMap room() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(new Vector2i(4, 4), List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(
                MapObject.builder(1).className("Lever").name("lever").rectangle(0, 0, 16, 16)
                        .properties(MapProperties.builder().object("target", 2)
                                .list("both", MapPropertyList.builder().object(2).object(1).build()).build()).build(),
                MapObject.builder(2).className("Door").name("door").rectangle(32, 0, 16, 32).build()))));
        return map;
    }

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.current();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new EntitiesGenCom(() -> EntityWorlds.of(engine)),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));

        world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Lever()).setName(object.name()))
                .add("Door", (object, context) -> context.place(new Door()).setName(object.name()))
                .build());
        world.spawnMap(world.instance(room()), 0, 0);
        lever = (Lever) world.find("lever");
        Entity player = new Entity("player").setBox(100, 100, 1, 2);
        world.add(player);
        menu = new EntityWorld("menu");
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    @Test
    void listsTheWorlds() {
        CommandResult result = run("entities");
        assertEquals("2 worlds\nentities: 3 entities, 3 active\nmenu: 0 entities, 0 active", result.getMessage());
        assertEquals("entities", result.getData().getJSONArray("worlds").getJSONObject(0).getString("name"));
    }

    @Test
    void entitiesFiltered() {
        assertEquals(3, run("entities list").getData().getJSONArray("entities").length());
        JSONArray levers = run("entities list --type Lever").getData().getJSONArray("entities");
        assertEquals(1, levers.length());
        assertEquals("room#1", levers.getJSONObject(0).getString("id"));
        assertEquals(3, run("entities list --type Entity").getData().getJSONArray("entities").length(),
                "subclasses included");
        assertEquals(1, run("entities list --name door").getData().getJSONArray("entities").length());
        assertEquals(2, run("entities list --map room").getData().getJSONArray("entities").length());
        JSONArray inArea = run("entities list --area 90 90 20 20").getData().getJSONArray("entities");
        assertEquals(1, inArea.length());
        assertEquals("player", inArea.getJSONObject(0).getString("name"));
        assertEquals(0, run("entities list --world menu").getData().getJSONArray("entities").length());
        assertTrue(run("entities list --type Door").getMessage().startsWith("1 entity\nEntitiesGenComTest$Door"));
    }

    @Test
    void oneEntity() {
        CommandResult result = run("entities info room#1");
        JSONObject data = result.getData();
        assertEquals("Lever", data.getString("type").replace("EntitiesGenComTest$", ""));
        assertEquals("room#2", data.getJSONObject("links").getString("target"));
        assertEquals(0, data.getInt("layer"));
        assertTrue(result.getMessage().contains("link target -> room#2"), result.getMessage());
        assertEquals(List.of("room#2", "room#1"), data.getJSONObject("links").getJSONArray("both").toList(),
                "a list of objects: its entities");
        assertSame(lever, world.find(new EntityId("room", 1)));
        // By name
        assertEquals("room#2", run("entities info door").getData().getString("id"));
        assertFalse(commands.execute("entities info nobody").isSuccess());
    }

    @Test
    void thePendingActionsOfAnEntity() {
        assertFalse(run("entities info lever").getData().has("scheduler"), "none was asked for");

        lever.scheduler().after(2, () -> { }).named("close");
        world.update(0.5f);
        CommandResult result = run("entities info lever");
        JSONObject action = result.getData().getJSONArray("scheduler").getJSONObject(0);
        assertEquals("close", action.getString("name"));
        assertEquals("after", action.getString("kind"));
        assertEquals(1.5, action.getDouble("remaining"));
        assertTrue(result.getMessage().contains("scheduler: 1 action\n  close: after, 1.500 s"), result.getMessage());
    }

    @Test
    void aSignalSentByHand() {
        run("entities signal lever toggle");
        run("entities signal room#1 power 3");
        run("entities signal room#1 speed 1.5");
        run("entities signal room#1 open true");
        run("entities signal room#1 who ana");
        assertTrue(lever.received.isEmpty(), "delivered at the next update");
        world.update(TICK);
        assertEquals(List.of("toggle=null", "power=3", "speed=1.5", "open=true", "who=ana"), lever.received);
    }

    @Test
    void statesAndTheirReset() {
        run("entities signal lever toggle");
        world.update(TICK);
        world.states().map("room").setBool("completed", true);
        // No value: only its removal
        world.states().setRemovedForGood(new EntityId("room", 9), true).setRemovedForGood(new EntityId("cave", 4), true);

        JSONObject written = world.states().toJson();
        written.getJSONObject("tiles").put("cave", new JSONArray("[{\"layer\": 1, \"cells\": [0, 0]}]"));
        world.setStates(EntityStates.FromJson(written));

        CommandResult all = run("entities state --world entities");
        assertTrue(all.getMessage().contains("room#1: {\"values\":{\"on\":true}}"), all.getMessage());
        assertTrue(all.getMessage().contains("map room: {\"completed\":true}"), all.getMessage());
        assertTrue(all.getData().getJSONObject("entities").getJSONObject("cave#4").getBoolean("removedForGood"));
        assertTrue(all.getMessage().contains("tiles changed in cave: 1"), all.getMessage());
        assertEquals(Set.of("cave"), all.getData().getJSONObject("tiles").keySet());
        assertTrue(run("entities state room --world entities").getData().getJSONObject("tiles").isEmpty());
        JSONObject room = run("entities state room --world entities").getData().getJSONObject("entities");
        assertEquals(Set.of("room#1", "room#9"), room.keySet());
        assertFalse(commands.execute("entities state").isSuccess(), "two worlds: one must be named");

        run("entities state reset room --world entities");
        assertFalse(world.states().has(new EntityId("room", 1)));
        assertFalse(world.states().isRemovedForGood(new EntityId("room", 9)));
        assertTrue(world.states().isRemovedForGood(new EntityId("cave", 4)));
    }

    @Test
    void drawingSwitched() {
        run("entities draw on entities");
        assertTrue(world.isDebugDrawEnabled());
        run("entities draw off");
        assertFalse(world.isDebugDrawEnabled());
        assertFalse(commands.execute("entities draw on nowhere").isSuccess());
    }

    @Test
    void completesWorldsAndEntities() {
        assertEquals(List.of("entities", "menu"), commands.complete("entities draw on ").getCandidates());
        List<String> entities = commands.complete("entities info ").getCandidates();
        assertTrue(entities.containsAll(List.of("room#1", "lever", "room#2", "door", "player")), entities.toString());
    }

    @Test
    void refusedInRelease() {
        Commands release = new Commands(ECommandLevel.USER, ECommandLevel.USER);
        release.register(new EntitiesGenCom(() -> EntityWorlds.of(Engine.current())),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        ICommandSource console = ICommandSource.Named("console", release::getSessionLevel);
        assertFalse(release.execute("entities list", console).isSuccess());
        // The same source in a debug build
        assertTrue(commands.execute("entities list", ICommandSource.Named("console", commands::getSessionLevel))
                .isSuccess());
    }

    @Test
    void valuesOfTheSignals() {
        assertEquals(Boolean.TRUE, EntitiesGenCom.ParseValue("true"));
        assertEquals(3, EntitiesGenCom.ParseValue("3"));
        assertEquals(1.5f, EntitiesGenCom.ParseValue("1.5"));
        assertEquals("NaN", EntitiesGenCom.ParseValue("NaN"));
        assertEquals("ana", EntitiesGenCom.ParseValue("ana"));
    }

    @Test
    void theScriptOfAnEntityAndWhyItIsDisabled() {
        Entity scripted = new Entity("scripted");
        scripted.add(new ScriptComponent("mechanisms/lever"));
        world.add(scripted);

        CommandResult listed = run("entities list --name scripted");
        assertTrue(listed.getMessage().contains(", script mechanisms/lever (disabled: "), listed.getMessage());
        JSONObject script = listed.getData().getJSONArray("entities").getJSONObject(0).getJSONObject("script");
        assertEquals("mechanisms/lever", script.getString("name"));
        assertTrue(script.getBoolean("disabled"));
        assertFalse(script.getString("failure").isEmpty());
        assertTrue(run("entities list --name door").getData().getJSONArray("entities").getJSONObject(0)
                .isNull("script"), "no script");
        assertTrue(run("entities info scripted").getMessage().contains("ScriptComponent"));
    }
}
