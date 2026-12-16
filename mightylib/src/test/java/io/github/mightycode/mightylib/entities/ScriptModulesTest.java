package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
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
