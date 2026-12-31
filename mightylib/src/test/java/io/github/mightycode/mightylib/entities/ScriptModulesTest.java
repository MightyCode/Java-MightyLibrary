package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.scripting.ScriptTable;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The modules log and entities of the engine (test/modules.lua): a line of the log with the line of the script and
 * the calling entity, the queries in the world of the calling entity, refused outside of a call of an entity.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptModulesTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private Resources resources;
    private EntityWorld world;
    // What probe.keep and probe.maybe received, read during the call
    private ScriptTable kept;
    private boolean keptNothing;
    private Entity keptOwner;

    @BeforeEach
    void setUp() throws InterruptedException {
        Logger.AddListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineEntityScripting.Register(registry.scripting());
                EngineScriptModules.Register(registry.scripting(), () -> null, null, () -> null);
            }
        };
        IPlugin test = new IPlugin() {
            @Override
            public String namespace() {
                return "test";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.scripting().module("probe")
                        .function("keep", ScriptSignature.of("Keeps a flat table")
                                .argument("props", EScriptType.TABLE), call -> {
                                    kept = call.table(0);
                                    for (int index = 0; index < kept.entityCount(); ++index)
                                        keptOwner = ScriptComponent.entity(call, kept, index);
                                })
                        .function("maybe", ScriptSignature.of("Keeps a flat table or nothing")
                                .optional("props", EScriptType.TABLE), call -> keptNothing = call.table(0) == null);
            }
        };
        Registrations registrations = EngineRegistry.Collect(engine, List.of(test));
        service = ScriptTestAccess.open(registrations.scriptModules().toArray(new HostModule[0]));
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), registrations.entityScripting());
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
        world = new EntityWorld();
        world.setScriptSource(new ScriptSource(resources, scripts));
    }

    @AfterEach
    void tearDown() {
        world.clear();
        resources.unload();
        service.terminate();
        Logger.RemoveListener(listener);
    }

    private List<String> messages(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private Entity scripted(String name, float x, float y) {
        Entity entity = new Entity(name).setBox(x, y, 8, 8);
        entity.add(new ScriptComponent("test/modules"));
        world.add(entity);
        return entity;
    }

    private IScriptCall call(Entity entity, String function) {
        IScriptCall call = EntityScriptsTest.CallOf(entity.component(ScriptComponent.class), function);
        assertNotNull(call, function);
        return call;
    }

    @Test
    void aLineOfTheLogHasTheLineOfTheScriptAndTheCallingEntity() {
        Entity lever = scripted("lever", 0, 0);
        assertTrue(call(lever, "say").arg("pulled").invoke(), messages(ELogLevel.ERROR).toString());
        List<String> lines = messages(ELogLevel.INFO).stream().filter(line -> line.contains("pulled"))
                .collect(Collectors.toList());
        assertEquals(List.of("scripts/test/modules.lua:5: Entity \"lever\": pulled"), lines);

        // The other levels, outside of a call of an entity: no entity in the line
        IScriptRef levels = service.load("scripts/levels.lua", ("return { run = function() log.debug('d') "
                + "log.warn('w') log.error('e') end }").getBytes(StandardCharsets.UTF_8));
        assertTrue(levels.function("run").invoke());
        assertTrue(messages(ELogLevel.WARNING).contains("scripts/levels.lua:1: w"), messages(ELogLevel.WARNING)
                .toString());
        assertTrue(messages(ELogLevel.ERROR).contains("scripts/levels.lua:1: e"));
        levels.release();
    }

    @Test
    void theQueriesAreInTheWorldOfTheCallingEntity() {
        Entity a = scripted("a", 0, 0);
        scripted("b", 100, 0);
        world.add(new Entity("plain").setBox(4, 4, 2, 2));

        IScriptCall find = call(a, "find").arg("b");
        assertTrue(find.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals("b", find.string(0));
        IScriptCall none = call(a, "find").arg("nobody");
        assertTrue(none.invoke(1));
        assertTrue(none.isNone(0));

        IScriptCall count = call(a, "count").arg("test/modules");
        assertTrue(count.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals(2, count.integer(0));

        IScriptCall around = call(a, "around").arg(0.0).arg(0.0).arg(20.0).arg(20.0);
        assertTrue(around.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals(2, around.integer(0), "a and plain");
    }

    // ---- Module physics, body:fits and body:isInWorld ----

    // A physics world of one pixel per unit, a solid cell of 16 pixels at (2, 0): from 32 to 48 across
    private ArcadeWorld2D physics() {
        ArcadeWorld2D physics = new ArcadeWorld2D().setPixelsPerUnit(1)
                .setGrid(new ArrayArcadeGrid(10, 10, 16).set(2, 0, EArcadeCell.SOLID));
        world.setPhysics(physics);
        return physics;
    }

    private static Entity scriptedEntity(String name, float x, float y) {
        Entity entity = new Entity(name).setBox(x, y, 8, 8);
        entity.add(new ScriptComponent("test/modules"));
        return entity;
    }

    private Entity withBody(Entity entity, ArcadeWorld2D physics, EArcadeRole role) {
        entity.add(new ArcadeBodyComponent(physics, role));
        world.add(entity);
        return entity;
    }

    private String bodies(Entity caller, double x, double y, double width, double height, String... categories) {
        IScriptCall call = call(caller, "bodies").arg(x).arg(y).arg(width).arg(height);
        for (String category : categories)
            call.arg(category);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call.string(0);
    }

    @Test
    void physicsFindsTheEntitiesOfTheBodies() {
        ArcadeWorld2D physics = physics();
        Entity a = withBody(scriptedEntity("a", 0, 0), physics, EArcadeRole.ACTOR);
        withBody(new Entity("crate").setBox(4, 4, 8, 8), physics, EArcadeRole.KINEMATIC);
        withBody(new Entity("far").setBox(100, 0, 8, 8), physics, EArcadeRole.ACTOR);
        // A body without entity, overlapping: left out
        physics.createActor(2, 2, 4, 4);
        // The caller left out, a body touching the area not found
        assertEquals("crate", bodies(a, 0, 0, 20, 20));
        assertEquals("", bodies(a, 12, 0, 20, 20));
        assertEquals("crate,far", bodies(a, 0, 0, 200, 20));

        // By names of categories (a kinematic body is solid, an actor an actor)
        assertEquals("crate", bodies(a, 0, 0, 200, 20, "solid"));
        assertEquals("far", bodies(a, 0, 0, 200, 20, "actor"));
        assertEquals("crate,far", bodies(a, 0, 0, 200, 20, "actor", "solid"));
    }

    @Test
    void physicsErrorsAtTheLineOfTheScript() {
        Entity a = scripted("a", 0, 0);
        // Without a physics world
        assertFalse(call(a, "fitsAt").arg(0.0).arg(0.0).arg(8.0).arg(8.0).invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("modules.lua:56:")
                && line.contains("no physics world")), messages(ELogLevel.ERROR).toString());

        physics();
        assertFalse(call(a, "bodies").arg(0.0).arg(0.0).arg(8.0).arg(8.0).arg("lava").invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("modules.lua:49:")
                && line.contains("physics.bodiesIn: unknown collision category 'lava' (categories: solid, actor)")),
                messages(ELogLevel.ERROR).toString());
        assertFalse(call(a, "fitsAt").arg(0.0).arg(0.0).arg(0.1).arg(8.0).invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("physics.fits: A box is at "
                + "least one pixel")), messages(ELogLevel.ERROR).toString());
    }

    @Test
    void anEntityOfSeveralBoxesIsFoundOnce() {
        ArcadeWorld2D physics = physics();
        Entity a = scripted("a", 0, 0);
        Entity door = new Entity("door").setBox(8, 0, 4, 12);
        ArcadeBodyComponent body = door.add(new ArcadeBodyComponent(physics.createKinematic(8, 0, 4, 4)));
        body.addPart(physics.createKinematic(8, 8, 4, 4));
        world.add(door);
        IScriptCall call = call(a, "bodies").arg(0.0).arg(0.0).arg(20.0).arg(20.0);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals("door", call.string(0));
    }

    @Test
    void physicsFitsInTheGrid() {
        physics();
        Entity a = scripted("a", 0, 0);
        IScriptCall free = call(a, "fitsAt").arg(24.0).arg(0.0).arg(8.0).arg(8.0);
        assertTrue(free.invoke(1), messages(ELogLevel.ERROR).toString());
        assertTrue(free.bool(0));
        IScriptCall blocked = call(a, "fitsAt").arg(25.0).arg(0.0).arg(8.0).arg(8.0);
        assertTrue(blocked.invoke(1));
        assertFalse(blocked.bool(0));
    }

    private boolean crosses(Entity caller, double x0, double y0, double x1, double y1, String... categories) {
        IScriptCall call = call(caller, "crosses").arg(x0).arg(y0).arg(x1).arg(y1);
        for (String category : categories)
            call.arg(category);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call.bool(0);
    }

    @Test
    void aLineOfSightIsStoppedByTheGridAndTheSolids() {
        ArcadeWorld2D physics = physics();
        Entity a = scripted("a", 0, 0);
        // The solid cell from 32 to 48, or below it
        assertTrue(crosses(a, 4, 8, 100, 8));
        assertFalse(crosses(a, 4, 40, 100, 40));
        assertFalse(crosses(a, 4, 8, 40, 8), "what the line ends in is not crossed");

        // A closed door below, counted by its categories; an actor never
        withBody(new Entity("crate").setBox(20, 36, 8, 8), physics, EArcadeRole.ACTOR);
        assertFalse(crosses(a, 4, 40, 100, 40));
        withBody(new Entity("door").setBox(60, 32, 8, 16), physics, EArcadeRole.KINEMATIC);
        assertTrue(crosses(a, 4, 40, 100, 40));
        assertTrue(crosses(a, 4, 40, 100, 40, "actor", "solid"));
        assertFalse(crosses(a, 4, 40, 100, 40, "actor"));
        assertTrue(crosses(a, 4, 8, 100, 8, "actor"), "the grid always counts");

        assertFalse(call(a, "crosses").arg(0.0).arg(0.0).arg(8.0).arg(8.0).arg("lava").invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("modules.lua:69:")
                && line.contains("physics.crossesSolid: unknown collision category 'lava'")),
                messages(ELogLevel.ERROR).toString());
        assertFalse(call(a, "crosses").arg(0.0).arg(0.0).arg(Double.NaN).arg(8.0).invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("physics.crossesSolid: "
                + "Position not finite")), messages(ELogLevel.ERROR).toString());
    }

    private String ray(Entity caller, double x0, double y0, double x1, double y1, String... categories) {
        IScriptCall call = call(caller, "ray").arg(x0).arg(y0).arg(x1).arg(y1);
        for (String category : categories)
            call.arg(category);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call.string(0);
    }

    @Test
    void aRayGivesThePointTheSideAndTheEntity() {
        ArcadeWorld2D physics = physics();
        Entity a = withBody(scriptedEntity("a", 0, 0), physics, EArcadeRole.ACTOR);
        // The solid cell from 32 to 48, or nothing below it
        assertEquals("32.0 4.0 left nil", ray(a, 4, 4, 100, 4));
        assertEquals("nil nil nil nil", ray(a, 4, 40, 100, 40));

        withBody(new Entity("crate").setBox(60, 36, 8, 8), physics, EArcadeRole.ACTOR);
        assertEquals("60.0 40.0 left crate", ray(a, 4, 40, 100, 40));
        assertEquals("68.0 40.0 right crate", ray(a, 100, 40, 4, 40, "actor"));
        assertEquals("nil nil nil nil", ray(a, 4, 40, 100, 40, "solid"));
        // Its own body never, a body without entity without name
        assertEquals("nil nil nil nil", ray(a, 4, 40, 4, -10));
        physics.createKinematic(0, 20, 8, 4);
        assertEquals("4.0 24.0 bottom nil", ray(a, 4, 40, 4, -10));

        assertFalse(call(a, "ray").arg(0.0).arg(0.0).arg(8.0).arg(8.0).arg("lava").invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("physics.rayCast: unknown "
                + "collision category 'lava'")), messages(ELogLevel.ERROR).toString());
        assertFalse(call(a, "ray").arg(0.0).arg(0.0).arg(Double.NaN).arg(8.0).invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("physics.rayCast: "
                + "Position not finite")), messages(ELogLevel.ERROR).toString());
    }

    @Test
    void theEntitiesOfAPoint() {
        ArcadeWorld2D physics = physics();
        Entity a = withBody(scriptedEntity("a", 0, 0), physics, EArcadeRole.ACTOR);
        withBody(new Entity("crate").setBox(4, 4, 8, 8), physics, EArcadeRole.KINEMATIC);
        assertEquals("crate", at(a, 6, 6));
        assertEquals("crate", at(a, 6, 6, "actor", "solid"));
        assertEquals("", at(a, 6, 6, "actor"), "the caller is left out");
        assertEquals("", at(a, 12, 6));
        assertFalse(call(a, "bodiesAt").arg(Double.NaN).arg(0.0).invoke(1));
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("physics.bodiesAt: "
                + "Position not finite")), messages(ELogLevel.ERROR).toString());
    }

    private String at(Entity caller, double x, double y, String... categories) {
        IScriptCall call = call(caller, "bodiesAt").arg(x).arg(y);
        for (String category : categories)
            call.arg(category);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call.string(0);
    }

    @Test
    void theBodyFitsWhereItIsOrAtItsEntityOutOfTheWorld() {
        ArcadeWorld2D physics = physics();
        Entity a = withBody(scriptedEntity("a", 24, 0), physics, EArcadeRole.ACTOR);
        IScriptCall fits = call(a, "bodyFits");
        assertTrue(fits.invoke(1), messages(ELogLevel.ERROR).toString());
        assertTrue(fits.bool(0));

        // Carried: out of the physics world, the entity moved onto the solid cell
        ArcadeBodyComponent body = a.component(ArcadeBodyComponent.class);
        body.setSolid(false);
        a.setPosition(30, 0);
        IScriptCall carried = call(a, "bodyFits");
        assertTrue(carried.invoke(1), messages(ELogLevel.ERROR).toString());
        assertFalse(carried.bool(0));
        a.setPosition(20, 0);
        IScriptCall down = call(a, "bodyFits");
        assertTrue(down.invoke(1));
        assertTrue(down.bool(0));
    }

    @Test
    void theBodyOfAnEntityOfJavaIsInTheWorldOrNot() {
        ArcadeWorld2D physics = physics();
        Entity a = scripted("a", 0, 0);
        Entity door = withBody(new Entity("door").setBox(40, 40, 8, 16), physics, EArcadeRole.KINEMATIC);
        IScriptCall in = call(a, "inWorld").arg("door");
        assertTrue(in.invoke(1), messages(ELogLevel.ERROR).toString());
        assertTrue(in.bool(0));
        door.component(ArcadeBodyComponent.class).setSolid(false);
        IScriptCall open = call(a, "inWorld").arg("door");
        assertTrue(open.invoke(1));
        assertFalse(open.bool(0));
    }

    @Test
    void aFlatTableIsReadWithItsEntitiesApart() {
        Entity a = scripted("a", 0, 0);
        Entity b = scripted("b", 100, 0);
        assertTrue(call(a, "give").arg("b").invoke(), messages(ELogLevel.ERROR).toString());
        MapProperties values = kept.values();
        assertEquals(EPropertyType.INT, values.type("count"));
        assertEquals(3, values.getLong("count", 0));
        assertEquals(EPropertyType.FLOAT, values.type("scale"));
        assertEquals(1.5, values.getDouble("scale", 0));
        assertEquals("hi", values.getString("label", null));
        assertTrue(values.getBool("on", false));
        assertFalse(values.has("owner"), "an entity apart");
        assertEquals(1, kept.entityCount());
        assertEquals("owner", kept.entityName(0));
        assertSame(b, keptOwner);

        assertTrue(call(a, "giveNothing").invoke(), messages(ELogLevel.ERROR).toString());
        assertTrue(keptNothing, "an optional table left out");
    }

    @Test
    void whatIsNotAFlatTableIsRefusedAtTheLine() {
        Entity a = scripted("a", 0, 0);
        assertFalse(call(a, "giveNested").invoke());
        assertFalse(call(a, "giveFunction").invoke());
        assertFalse(call(a, "giveList").invoke());
        assertFalse(call(a, "giveNumber").invoke());
        List<String> errors = messages(ELogLevel.ERROR);
        assertTrue(errors.stream().anyMatch(line -> line.contains("scripts/test/modules.lua:31: probe.keep: "
                + "argument 1 (props): field 'inner': a number, a string, a boolean or an entity expected (a flat "
                + "table), got table")), errors.toString());
        assertTrue(errors.stream().anyMatch(line -> line.contains("modules.lua:35: probe.keep: argument 1 (props): "
                + "field 'act': a number, a string, a boolean or an entity expected (a flat table), got function")),
                errors.toString());
        assertTrue(errors.stream().anyMatch(line -> line.contains("modules.lua:39: probe.keep: argument 1 (props): "
                + "the keys are names, got number 1")), errors.toString());
        assertTrue(errors.stream().anyMatch(line -> line.contains("modules.lua:43: probe.keep: argument 1 (props): "
                + "table expected, got number")), errors.toString());
    }

    @Test
    void aTableIsAnArgumentOnly() {
        IPlugin returning = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.scripting().module("probe").function("give", ScriptSignature.of("Returns a table")
                        .returns("props", EScriptType.TABLE), call -> { });
            }
        };
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                () -> EngineRegistry.Collect(returning, List.of()));
        assertTrue(refused.getMessage().contains("of type TABLE: an argument only"), refused.getMessage());

        // A call of the game passes no table to a callback
        IPlugin calledBack = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.scripting().callback("onLoot", ScriptSignature.of("Told of a loot")
                        .argument("loot", EScriptType.TABLE));
            }
        };
        refused = assertThrows(IllegalArgumentException.class, () -> EngineRegistry.Collect(calledBack, List.of()));
        assertTrue(refused.getMessage().contains("The callback onLoot takes the argument loot of type TABLE"),
                refused.getMessage());
    }

    @Test
    void outsideOfACallOfAnEntityTheQueriesAreRefused() {
        IScriptRef helper = service.load("scripts/outside.lua",
                "return { run = function() local found = entities.find('a') return found end }".getBytes(StandardCharsets.UTF_8));
        IScriptFunction run = helper.function("run");
        assertFalse(run.invoke());
        List<String> errors = messages(ELogLevel.ERROR);
        assertTrue(errors.get(errors.size() - 1).contains("scripts/outside.lua:1: no entity world here"),
                errors.toString());
        helper.release();
    }
}
