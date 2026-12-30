package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostFunction;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IHostFunction;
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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The values ENTITY and ENTITIES of the functions of Java the scripts call (module "world" of the test): an entity
 * given and returned as its table, nil, a table that is not an entity, a list in a new table or in the table out,
 * no allocation of Java; the entity that calls, nested.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptEntityValuesTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;
    private static final float TICK = 1 / 60f;

    // The functions of a test script that call the module as a script does
    private static final String HELPERS = String.join("\n",
            "local out = {}",
            "return {",
            "  same = function(e) return rawequal(world.same(e), e) end,",
            "  maybe = function(e) return world.maybe(e) == nil end,",
            "  given = function(e) return world.given(e) end,",
            "  all = function() return world.all() end,",
            "  count = function() return #world.all() end,",
            "  first = function() return world.all()[1] end,",
            "  into = function(t) local r = world.all(t) return rawequal(r, t), #t end,",
            "  loop = function(e, n) for i = 1, n do world.same(e) world.all(out) end end,",
            "  caller = function() return world.callerName() end,",
            "  call = function(f, ...) return f(...) end,",
            "  refused = function(e) world.same(e) end,",
            "  refusedOut = function(v) world.all(v) end,",
            "  refusedTail = function(e) return world.same(e) end,",
            "}");

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    // What world.all() gives
    private final List<Entity> population = new ArrayList<>();
    private LuaScriptService service;
    private EntityScripts scripts;
    private Resources resources;
    private EntityWorld world;
    private IScriptRef helpers;

    private static HostFunction Function(String name, ScriptSignature signature, IHostFunction body) {
        return new HostFunction("world", name, signature, body, "test");
    }

    @BeforeEach
    void setUp() throws InterruptedException {
        Engine.current().log().addListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        service = ScriptTestAccess.open(new HostModule("world", "test", List.of(
                Function("same", ScriptSignature.of("The entity given").argument("entity", EScriptType.ENTITY)
                                .returns("entity", EScriptType.ENTITY),
                        call -> ScriptComponent.result(call, ScriptComponent.entity(call, 0))),
                Function("maybe", ScriptSignature.of("The entity given, maybe none")
                                .optional("entity", EScriptType.ENTITY).returnsOptional("entity", EScriptType.ENTITY),
                        call -> ScriptComponent.result(call, ScriptComponent.entity(call, 0))),
                Function("given", ScriptSignature.of("The name of the entity given")
                                .optional("entity", EScriptType.ENTITY).returnsOptional("name", EScriptType.STRING),
                        call -> {
                            Entity entity = ScriptComponent.entity(call, 0);
                            call.result(entity == null ? null : entity.name());
                        }),
                Function("all", ScriptSignature.of("The population").returns("all", EScriptType.ENTITIES),
                        call -> ScriptComponent.results(call, population)),
                Function("callerName", ScriptSignature.of("The name of the entity that calls")
                                .returnsOptional("name", EScriptType.STRING),
                        call -> {
                            Entity caller = ScriptComponent.callingEntity(call);
                            call.result(caller == null ? null : caller.name());
                        }),
                Function("poke", ScriptSignature.of("Calls poked on the script of an entity")
                                .argument("target", EScriptType.ENTITY),
                        call -> {
                            ScriptComponent target = ScriptComponent.entity(call, 0)
                                    .component(ScriptComponent.class);
                            assertTrue(EntityScriptsTest.CallOf(target, "poked").invoke());
                        }))));
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), EntityScriptsTest.EngineApi());
        helpers = service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));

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
        Engine.current().log().removeListener(listener);
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private IScriptCall helper(String name) {
        IScriptFunction function = helpers.function(name);
        assertNotNull(function, name);
        return function.call();
    }

    private Entity added(String name) {
        Entity entity = new Entity(name);
        world.add(entity);
        return entity;
    }

    // The message of the error of a helper that fails, logged once
    private String failure(IScriptCall call) {
        logs.clear();
        assertFalse(call.invoke());
        List<String> errors = errors();
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0);
    }

    @Test
    void anEntityIsGivenAndReturnedAsItsTable() {
        IScriptRef lever = scripts.table(added("lever"));
        IScriptCall same = helper("same").arg(lever);
        assertTrue(same.invoke(1), errors().toString());
        assertTrue(same.bool(0));

        IScriptCall given = helper("given").arg(lever);
        assertTrue(given.invoke(1));
        assertEquals("lever", given.string(0));
        lever.release();
    }

    @Test
    void nilIsAcceptedForAnOptionalEntityOnly() {
        IScriptCall maybe = helper("maybe").argNone();
        assertTrue(maybe.invoke(1), errors().toString());
        assertTrue(maybe.bool(0));
        IScriptCall given = helper("given").argNone();
        assertTrue(given.invoke(1));
        assertTrue(given.isNone(0));

        String message = failure(helper("refused").argNone());
        assertTrue(message.contains("scripts/helpers.lua:13: world.same: argument 1 (entity): entity expected, got "
                + "nil"), message);
    }

    @Test
    void aTableThatIsNotAnEntityIsRefusedAtTheLineOfTheScript() {
        String message = failure(helper("refused").arg(helpers));
        assertTrue(message.contains("scripts/helpers.lua:13: world.same: argument 1 (entity): entity expected, got "
                + "table"), message);
        message = failure(helper("refused").arg(5L));
        assertTrue(message.contains("entity expected, got number"), message);

        // The table of an entity that left its world
        Entity lever = added("lever");
        IScriptRef table = scripts.table(lever);
        world.remove(lever);
        message = failure(helper("refused").arg(table));
        assertTrue(message.contains("scripts/helpers.lua:13: world.same: argument 1 (entity): entity removed"),
                message);
        // Refused under 'return world.same(e)': the line of the script is lost with its frame, and the message says so
        message = failure(helper("refusedTail").arg(5L));
        assertTrue(message.contains("world.same: argument 1 (entity): entity expected, got number (raised under a "
                + "'return f(...)'"), message);
        table.release();
    }

    @Test
    void entitiesComeInANewTableOrInTheTableOut() {
        Entity a = added("a");
        Entity b = added("b");
        population.add(a);
        population.add(b);
        // In no world: left out
        population.add(new Entity("free"));

        IScriptCall count = helper("count");
        assertTrue(count.invoke(1), errors().toString());
        assertEquals(2, count.integer(0));
        IScriptRef aTable = scripts.table(a);
        IScriptCall first = helper("first");
        assertTrue(first.invoke(1));
        IScriptRef firstTable = first.ref(0);
        IScriptFunction sameFunction = helpers.function("same");
        IScriptCall same = helper("call").arg(sameFunction).arg(firstTable);
        assertTrue(same.invoke(1));
        assertTrue(same.bool(0), "the table of the entity");
        IScriptCall given = helper("given").arg(firstTable);
        assertTrue(given.invoke(1));
        assertEquals("a", given.string(0));
        firstTable.release();
        aTable.release();

        // The table out: the same table, emptied beyond what is given
        IScriptRef out = service.load("scripts/out.lua", "return { 1, 2, 3, 4, 5 }".getBytes(StandardCharsets.UTF_8));
        IScriptCall into = helper("into").arg(out);
        assertTrue(into.invoke(2), errors().toString());
        assertTrue(into.bool(0));
        assertEquals(2, into.integer(1));
        population.clear();
        into = helper("into").arg(out);
        assertTrue(into.invoke(2));
        assertEquals(0, into.integer(1), "emptied");
        out.release();
    }

    @Test
    void theTableOutIsAPlainTable() {
        String message = failure(helper("refusedOut").arg(5L));
        assertTrue(message.contains("scripts/helpers.lua:14: world.all: argument 1 (out): a plain table or nil "
                + "expected, got number"), message);
        // The table of an entity or a table of the engine is never filled
        IScriptRef lever = scripts.table(added("lever"));
        message = failure(helper("refusedOut").arg(lever));
        assertTrue(message.contains("a table of the engine"), message);
        lever.release();
    }

    @Test
    void entitiesGivenAndReturnedAllocateNothingInJava() {
        for (int i = 0; i < 40; ++i)
            population.add(added("e" + i));
        IScriptRef lever = scripts.table(population.get(0));
        IScriptFunction loop = helpers.function("loop");
        // The buffer of the handles grows once
        assertTrue(loop.call().arg(lever).arg(10L).invoke(), errors().toString());
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                loop.call().arg(lever).arg(1L).invoke();
        }, 2000);
        lever.release();
    }

    @Test
    void theCallingEntityIsTheInnermostOne() {
        Entity a = new Entity("a");
        a.add(new ScriptComponent("test/caller"));
        Entity b = new Entity("b");
        b.add(new ScriptComponent("test/caller"));
        world.add(a);
        world.add(b);
        world.update(TICK);

        // A callback
        IScriptCall seen = EntityScriptsTest.CallOf(a.component(ScriptComponent.class), "seenInUpdate");
        assertTrue(seen.invoke(1), errors().toString());
        assertEquals("a", seen.string(0));

        // A call of the game that runs another one through Java
        IScriptCall run = EntityScriptsTest.CallOf(a.component(ScriptComponent.class), "run").arg(b.component(ScriptComponent.class)
                .self());
        assertTrue(run.invoke(3), errors().toString());
        assertEquals("a", run.string(0));
        assertEquals("b", run.string(1));
        assertEquals("a", run.string(2), "back to the outer entity");

        // Outside of a call of an entity
        IScriptCall caller = helper("caller");
        assertTrue(caller.invoke(1));
        assertTrue(caller.isNone(0));
    }
}
