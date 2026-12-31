package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.tiled.TiledMapReader;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.saves.SavedValues;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * Entities driven by Lua scripts (test resources "scripted/"): a map whose levers and doors are scripts, their state
 * kept, broken scripts disabled without stopping the world, the values that cross, no allocation per tick.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptComponentTest {
    private static final float TICK = 1 / 60f;
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private Resources resources;
    private TileMap map;
    private EntityWorld world;

    @BeforeEach
    void setUp() throws InterruptedException {
        Engine.current().log().addListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        service = ScriptTestAccess.open();
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), EntityScriptsTest.Api(scripting -> scripting
                .callback("onPoke", ScriptSignature.of("Poked").argument("strength", EScriptType.NUMBER)
                        .returns("felt", EScriptType.NUMBER))
                .callback("onTap", ScriptSignature.of("Tapped"))));
        resources = new Resources(new Resources.AllResourcesMethod(), 1, ResourceSources.builder()
                .add(ResourceSources.GAME_OWNER, new FolderSource(TestFiles.path("scripted"))).build(),
                List.of(new ScriptDataLoader(() -> service)), ResourceReaders.of(List.of()));
        resources.init();
        resources.load();
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading()) {
            if (System.currentTimeMillis() > end)
                fail("Scripts still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();

        map = new TileMap("levers", "maps/levers.tmj");
        new TiledMapReader().read(map, resources);
        world = newWorld();
    }

    @AfterEach
    void tearDown() {
        world.clear();
        resources.unload();
        service.terminate();
        Engine.current().log().removeListener(listener);
    }

    private EntityWorld newWorld() {
        EntityWorld made = new EntityWorld();
        made.setScriptSource(new ScriptSource(resources, scripts));
        return made;
    }

    private List<String> messages(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private Entity entity(int object) {
        Entity entity = world.find(new EntityId("levers", object));
        assertNotNull(entity, "object " + object);
        return entity;
    }

    private ScriptComponent script(int object) {
        ScriptComponent script = entity(object).component(ScriptComponent.class);
        assertNotNull(script, "the script of the object " + object);
        return script;
    }

    // A function of the script of the object called with self, its result kept
    private IScriptCall invoke(int object, String function, Object... arguments) {
        ScriptComponent script = script(object);
        IScriptFunction defined = script.function(function);
        assertNotNull(defined, function);
        IScriptCall call = defined.call().arg(script.self());
        for (Object argument : arguments) {
            if (argument instanceof String)
                call.arg((String) argument);
            else if (argument instanceof Integer)
                call.arg((long) (Integer) argument);
            else if (argument instanceof Double)
                call.arg((Double) argument);
            else if (argument instanceof Boolean)
                call.arg((Boolean) argument);
            else
                call.argNone();
        }
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call;
    }

    private boolean pull(int lever) {
        return invoke(lever, "pull").bool(0);
    }

    private boolean isOpen(int door) {
        return invoke(door, "isOpen").bool(0);
    }

    private long signalCount(int door) {
        return invoke(door, "signalCount").integer(0);
    }

    @Test
    void aLeverTogglesItsDoor() {
        world.spawnMap(world.instance(map), 0, 0);
        assertFalse(isOpen(3));
        assertTrue(pull(1));
        world.update(TICK);
        assertTrue(isOpen(3));
        assertEquals("toggle", invoke(3, "openedByName").string(0), "the sender, the table of the lever");
        assertTrue(pull(1));
        world.update(TICK);
        assertFalse(isOpen(3));
        assertEquals(2, signalCount(3));
        assertFalse(isOpen(4), "the other door");
    }

    @Test
    void aLeverOfTheKindOnceMovesOnce() {
        world.spawnMap(world.instance(map), 0, 0);
        assertTrue(pull(2));
        world.update(TICK);
        assertTrue(isOpen(4));
        assertFalse(pull(2), "props.Kind is once");
        world.update(TICK);
        assertTrue(isOpen(4));
        assertEquals(1, signalCount(4));
    }

    @Test
    void theSavedStateIsReadAgainWithoutSignal() {
        EntityGroup group = world.spawnMap(world.instance(map), 0, 0);
        assertTrue(pull(2));
        world.update(TICK);
        world.removeGroup(group);

        world.spawnMap(world.instance(map), 0, 0);
        assertTrue(isOpen(4), "the door reads its saved state");
        assertEquals(0, signalCount(4), "without any signal");
        assertFalse(pull(2), "the lever is still on");
        world.update(TICK);
        assertEquals(0, signalCount(4));
        assertEquals(Boolean.TRUE, world.states().of(new EntityId("levers", 2)).get("on"));

        // Reset: every state of the map forgotten
        world.removeGroup(world.find(new EntityId("levers", 2)).group());
        world.states().resetMap("levers");
        world.spawnMap(world.instance(map), 0, 0);
        assertFalse(isOpen(4));
        assertTrue(pull(2));
    }

    @Test
    void aLinkToAnEntityThatLeftIsNil() {
        world.spawnMap(world.instance(map), 0, 0);
        assertFalse(invoke(1, "target").isNone(0));
        world.remove(entity(3));
        assertTrue(invoke(1, "target").isNone(0), "read at each access");
        assertTrue(pull(1), "a signal through the link reaches nobody");
        world.update(TICK);
    }

    @Test
    void aBrokenScriptIsDisabledTheEntityStays() {
        world.spawnMap(world.instance(map), 0, 0);
        ScriptComponent syntax = script(5);
        assertTrue(syntax.isDisabled());
        assertTrue(syntax.failure().contains("scripts/broken/syntax.lua"), syntax.failure());
        ScriptComponent absent = script(6);
        assertTrue(absent.isDisabled());
        assertEquals("no script scripts/broken/absent.lua", absent.failure());
        assertNull(absent.function("anything"));

        ScriptComponent clash = script(8);
        assertTrue(clash.isDisabled());
        assertTrue(clash.failure().startsWith("scripts/broken/clash.lua:2: the function 'send' has the name of a "
                + "method of the entities"), clash.failure());

        ScriptComponent crash = script(7);
        assertFalse(crash.isDisabled());
        int errorsBefore = messages(ELogLevel.ERROR).size();
        world.update(TICK);
        assertTrue(crash.isDisabled());
        assertTrue(crash.failure().startsWith("scripts/broken/update.lua:4: boom"), crash.failure());
        List<String> errors = messages(ELogLevel.ERROR);
        assertEquals(errorsBefore + 1, errors.size(), errors.toString());
        String error = errors.get(errors.size() - 1);
        assertTrue(error.contains("crash") && error.contains("levers#7") && error.contains("broken/update")
                && error.contains("scripts/broken/update.lua:4: boom"), error);

        world.update(TICK);
        assertEquals(errorsBefore + 1, messages(ELogLevel.ERROR).size(), "no more call");
        assertTrue(entity(7).isInWorld());
        assertTrue(pull(1), "the other scripts go on");
    }

    @Test
    void aSignalSentFromInitIsAnError() {
        Entity early = new Entity("early");
        early.add(new ScriptComponent("broken/initsignal"));
        world.add(early);
        ScriptComponent script = early.component(ScriptComponent.class);
        assertTrue(script.isDisabled());
        assertTrue(script.failure().contains("scripts/broken/initsignal.lua:4: no signal is sent from init"),
                script.failure());
        assertTrue(early.isInWorld());
    }

    @Test
    void theScriptIsAddedAfterAFactoryUnlessItAddedOne() {
        List<String> made = new ArrayList<>();
        world.setFactories(EntityFactories.builder()
                .add("Lever", (object, context) -> {
                    made.add(object.name());
                    return context.place(new Entity("java " + object.name()));
                })
                .add("Door", (object, context) -> {
                    Entity door = context.place(new Entity("door"));
                    door.add(new ScriptComponent("test/values"));
                    return door;
                })
                .build());
        world.spawnMap(world.instance(map), 0, 0);
        assertEquals(List.of("toggle", "once"), made);
        assertEquals("java toggle", entity(1).name());
        assertEquals("mechanisms/lever", script(1).script());
        assertEquals(1, entity(3).components().size(), "the script of the factory only");
        assertEquals("test/values", script(3).script());
        assertNull(world.find(new EntityId("levers", 9)), "no factory nor script: data of the map");
        assertEquals("values", entity(10).name(), "an entity of the engine, named after its object");
    }

    @Test
    void thePropertiesOfTheObject() {
        world.spawnMap(world.instance(map), 0, 0);
        assertEquals("integer", invoke(10, "propType", "Power").string(0));
        assertEquals(3, invoke(10, "prop", "Power").integer(0));
        assertEquals("float", invoke(10, "propType", "Speed").string(0));
        assertEquals(1.5, invoke(10, "prop", "Speed").number(0), 1e-9);
        assertTrue(invoke(10, "prop", "Lit").bool(0));
        assertEquals(0xFF102030L, invoke(10, "prop", "Tint").integer(0), "ARGB");
        assertEquals("test/values", invoke(10, "prop", "LuaScript").string(0));
        assertEquals("doorA", invoke(10, "linkName", "door").string(0));
        assertTrue(invoke(10, "linkName", "light").isNone(0), "the light made no entity");

        IScriptCall write = EntityScriptsTest.CallOf(script(10), "writeProp");
        assertFalse(write.invoke());
        assertTrue(messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1)
                .contains("self.props is read-only"));
        assertFalse(script(10).isDisabled(), "a call of the game does not disable the script");
    }

    @Test
    void theListsOfTheObject() {
        world.spawnMap(world.instance(map), 0, 0);
        assertEquals("2:doorA,doorB", invoke(10, "doorNames").string(0),
                "a list of links: its entities in order, the light made none");
        assertTrue(invoke(10, "sameDoors").bool(0), "the same table at each access");
        assertEquals("6|6|3|a|true|3|2|7|0", invoke(10, "listValues").string(0),
                "a list of values: an object is its id, a class and a list are tables");

        assertTrue(invoke(10, "openDoors", true).bool(0));
        world.update(TICK);
        assertTrue(isOpen(3));
        assertTrue(isOpen(4), "sent to every entity of the list");

        world.remove(entity(3));
        world.update(TICK);
        assertEquals("1:doorB", invoke(10, "doorNames").string(0), "an entity that left: no longer in the list");
        world.remove(entity(4));
        world.update(TICK);
        assertEquals("0:", invoke(10, "doorNames").string(0));
        assertFalse(invoke(10, "openDoors", false).bool(0), "nothing sent");

        for (String write : List.of("writeList", "writeLinks")) {
            IScriptCall call = EntityScriptsTest.CallOf(script(10), write);
            assertFalse(call.invoke(), write);
            String last = messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1);
            assertTrue(last.contains(write.equals("writeList") ? "self.props.Values is read-only"
                    : "self.props.Doors is read-only"), last);
        }
    }

    @Test
    void theValuesOfTheSignalsForAScript() {
        world.spawnMap(world.instance(map), 0, 0);
        Entity values = entity(10);
        Entity door = entity(3);
        Object[] given = {3, 7L, 1.5f, 2.5, true, "text", door, null};
        String[] types = {"integer", "integer", "float", "float", "boolean", "string", "table", "nil"};
        for (int i = 0; i < given.length; ++i) {
            world.signals().send(values, "v", given[i], door);
            world.update(TICK);
            assertEquals(types[i], invoke(10, "lastType").string(0), String.valueOf(given[i]));
        }
        world.signals().send(values, "v", door, door);
        world.update(TICK);
        assertTrue(invoke(10, "lastIsSender").bool(0), "the same table for the same entity");

        world.signals().send(values, "odd", new Object(), null);
        world.signals().send(values, "odd", new Object(), null);
        world.update(TICK);
        assertEquals("nil", invoke(10, "lastType").string(0));
        assertEquals(1, messages(ELogLevel.WARNING).stream().filter(message -> message.contains("odd")).count());
    }

    @Test
    void theValuesAScriptGivesToJava() {
        world.spawnMap(world.instance(map), 0, 0);
        List<Object> received = new ArrayList<>();
        world.signals().subscribe("bus", (topic, value, sender) -> received.add(value));
        invoke(10, "publishAll");
        world.update(TICK);
        assertEquals(7, received.size(), received.toString());
        assertEquals(3, received.get(0));
        assertEquals(1.5f, received.get(1));
        assertEquals(true, received.get(2));
        assertEquals("text", received.get(3));
        assertSame(entity(10), received.get(4));
        assertNull(received.get(5));
        assertEquals(1L << 40, received.get(6), "beyond an int: a Long");

        IScriptCall table = EntityScriptsTest.CallOf(script(10), "publishTable");
        assertFalse(table.invoke());
        assertTrue(messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1)
                .contains("scripts/test/values.lua:58: publish: a table cannot be given"));
    }

    @Test
    void aSenderRemovedBeforeTheDeliveryIsNil() {
        world.spawnMap(world.instance(map), 0, 0);
        Entity values = entity(10);
        Entity door = entity(3);
        world.signals().send(values, "v", door, door);
        world.update(TICK);
        assertEquals("table", invoke(10, "senderType").string(0));
        int handles = scripts.liveHandles();

        world.signals().send(values, "v", door, door);
        assertTrue(world.remove(door));
        world.update(TICK);
        assertEquals("nil", invoke(10, "lastType").string(0), "a value removed is nil");
        assertEquals("nil", invoke(10, "senderType").string(0), "a sender removed is nil");
        assertEquals(handles - 1, scripts.liveHandles(), "no handle given again to the door");
        assertNull(door.scripts());
    }

    @Test
    void anEntityRemovedCannotBeGiven() {
        world.spawnMap(world.instance(map), 0, 0);
        Entity values = entity(10);
        Entity door = entity(3);
        world.signals().send(values, "v", door, null);
        world.update(TICK);
        assertTrue(world.remove(door));
        world.update(TICK);
        assertFalse(EntityScriptsTest.CallOf(script(10), "publishLast").invoke());
        assertTrue(messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1)
                .contains("publish: entity removed"));
    }

    @Test
    void theKeysOfTheEngineCannotBeReplaced() {
        world.spawnMap(world.instance(map), 0, 0);
        String[] functions = {"replaceProps", "replaceSaved", "rawsetMethod", "rawsetProps"};
        String[] expected = {"'props' is a field of the entities (self.props): it cannot be set",
                "'saved' is a field of the entities (self.saved): it cannot be set",
                "'send' is kept by the engine: it cannot be set", "'props' is kept by the engine: it cannot be set"};
        for (int i = 0; i < functions.length; ++i) {
            assertFalse(EntityScriptsTest.CallOf(script(10), functions[i]).invoke(), functions[i]);
            String last = messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1);
            assertTrue(last.contains(expected[i]), last);
        }
        assertFalse(script(10).isDisabled(), "a call of the game that fails does not disable the script");
        assertEquals("integer", invoke(10, "propType", "Power").string(0), "self.props is still the engine's");
        invoke(10, "save", "count", 2);
        assertEquals(2, world.states().of(new EntityId("levers", 10)).get("count"));
    }

    @Test
    void theSavedState() {
        world.spawnMap(world.instance(map), 0, 0);
        SavedValues state = world.states().of(new EntityId("levers", 10));
        invoke(10, "save", "count", 3);
        invoke(10, "save", "ratio", 0.5);
        invoke(10, "save", "seen", true);
        invoke(10, "save", "who", "me");
        assertEquals(3, state.get("count"));
        assertEquals(0.5f, state.get("ratio"));
        assertEquals(true, state.get("seen"));
        assertEquals("me", state.get("who"));
        assertEquals(3, invoke(10, "read", "count").integer(0));
        assertEquals("me", invoke(10, "read", "who").string(0));
        // Written by the code of the game, beyond what a script may write
        state.setLong("seed", 5_000_000_000L);
        assertEquals(5_000_000_000L, invoke(10, "read", "seed").integer(0));
        invoke(10, "save", "who", null);
        assertFalse(state.has("who"), "nil removes");
        assertTrue(invoke(10, "read", "absent").isNone(0));

        assertFalse(EntityScriptsTest.CallOf(script(10), "saveTable").invoke());
        assertTrue(messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1)
                .contains("a table cannot be saved"));
    }

    @Test
    void anEntityMadeByTheCodeHasNoSavedState() {
        Entity mover = new Entity("mover");
        mover.add(new ScriptComponent("test/values"));
        world.add(mover);
        IScriptCall save = EntityScriptsTest.CallOf(mover.component(ScriptComponent.class), "save").arg("x").arg(1L);
        assertFalse(save.invoke());
        assertTrue(messages(ELogLevel.ERROR).get(messages(ELogLevel.ERROR).size() - 1)
                .contains("the entity has no map id"));
    }

    @Test
    void anUpdateOfAScriptAllocatesNothing() {
        for (int i = 0; i < 50; ++i) {
            Entity mover = new Entity("mover");
            mover.add(new ScriptComponent("test/mover"));
            world.add(mover);
        }
        for (int i = 0; i < 100; ++i)
            world.update(TICK);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.update(TICK);
        }, 500);
        assertTrue(world.entities().get(0).x() > 0);
    }

    @Test
    void aCallbackOfTheGameIsCalledWhenDeclaredAndDefined() {
        Entity poke = new Entity("poke");
        poke.add(new ScriptComponent("test/poke"));
        world.add(poke);
        ScriptComponent script = poke.component(ScriptComponent.class);
        assertTrue(messages(ELogLevel.WARNING).stream().anyMatch(message -> message.contains(
                "scripts/test/poke.lua:8: the function 'onPokd' is not a declared callback")),
                messages(ELogLevel.WARNING).toString());

        IScriptCall call = script.call("onPoke").arg(3.0);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals(6.0, call.number(0));
        assertNull(script.call("onTap"), "declared, not defined: no call of Lua");
        IllegalArgumentException undeclared = assertThrows(IllegalArgumentException.class,
                () -> script.call("pull"));
        assertTrue(undeclared.getMessage().contains("declared: init, update, draw, onSignal, onAnimationEvent, "
                + "onAnimationEnd, onHit, onHitLanded, onRoutePoint, onBodyHit, onLand, onLeaveGround, onCrush, "
                + "onEmbed, onRemoved, onReload, onZoneEnter, onZoneExit, onPoke, onTap"), undeclared.getMessage());
        assertNotNull(script.function("onPokd"), "any function of the script by function(name)");
    }

    // A script calls the callback of another entity as a function of its table (a player and onInteract); a
    // callback declared but not defined by the other script reads as nil
    @Test
    void aScriptCallsTheCallbackOfAnotherEntity() {
        Entity poke = new Entity("poke");
        poke.add(new ScriptComponent("test/poke"));
        world.add(poke);
        Entity presser = new Entity("presser");
        presser.add(new ScriptComponent("test/presser"));
        world.add(presser);

        ScriptComponent script = presser.component(ScriptComponent.class);
        IScriptRef target = script.tableOf(poke);
        assertNotNull(target);
        try {
            IScriptCall call = script.function("press").call().arg(script.self()).arg(target);
            assertTrue(call.invoke(3), messages(ELogLevel.ERROR).toString());
            assertEquals(10.0, call.number(0));
            assertTrue(call.bool(1), "onTap declared, not defined: nil");
            assertTrue(call.bool(2));
        } finally {
            target.release();
        }
    }

    @Test
    void theTablesAreReleasedWithTheEntities() {
        EntityGroup group = world.spawnMap(world.instance(map), 0, 0);
        assertTrue(scripts.liveTables() > 0);
        world.removeGroup(group);
        assertEquals(0, scripts.liveTables());
        assertEquals(0, scripts.liveHandles());
        for (EntityScripts.ScriptType type : scripts.types())
            assertEquals(0, type.entities, type.name());
    }
}
