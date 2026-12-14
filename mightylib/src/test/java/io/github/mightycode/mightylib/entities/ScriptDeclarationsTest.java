package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.scripting.EScriptFieldType;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.ScriptFields;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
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

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The components a script declares for its entities (scripts of declared/scripts/declare): a table or a function of
 * the properties, read before init; every kind of field; a key, a field or a value refused at the line of the
 * declaration, the script disabled, no component added; a component already added by Java; once per script.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptDeclarationsTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;

    // The component of the test a script declares as "marker", seen as the sub-object marker
    static final class Marker extends EntityComponent {
        final DeclaredFields fields;

        Marker(DeclaredFields fields) {
            this.fields = fields;
        }
    }

    static final class Other extends EntityComponent {}

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private Resources resources;
    private EntityWorld world;

    private static IPlugin plugin(String namespace, java.util.function.Consumer<EngineRegistry> register) {
        return new IPlugin() {
            @Override
            public String namespace() {
                return namespace;
            }

            @Override
            public void register(EngineRegistry registry) {
                register.accept(registry);
            }
        };
    }

    @BeforeEach
    void setUp() throws InterruptedException {
        Logger.AddListener(listener);
        MainThreadTestAccess.setCurrentAsMain();
        IPlugin engine = plugin(Identifier.ENGINE_NAMESPACE,
                registry -> EngineEntityScripting.Register(registry.scripting()));
        IPlugin test = plugin("test", registry -> registry.scripting()
                .declarable("marker", ScriptFields.of("A marker of the test")
                                .field("count", EScriptFieldType.INTEGER, "A count")
                                .field("scale", EScriptFieldType.NUMBER, "A scale")
                                .field("on", EScriptFieldType.BOOLEAN, "On or off")
                                .field("label", EScriptFieldType.STRING, "A label")
                                .field("tags", EScriptFieldType.STRINGS, "Tags")
                                .field("box", EScriptFieldType.NUMBERS, "A box"),
                        (entity, fields) -> {
                            if ("refused".equals(fields.string("label", null)))
                                throw new ScriptException("the label refused is refused");
                            return new Marker(fields);
                        })
                .declarable("other", ScriptFields.of("Another component of the test")
                                .field("refuse", EScriptFieldType.BOOLEAN, "Refused"),
                        (entity, fields) -> {
                            if (fields.bool("refuse", false))
                                throw new ScriptException("refused");
                            return new Other();
                        })
                .component(Marker.class, "marker")
                .function("count", ScriptSignature.of("The count").returns("count", EScriptType.INTEGER),
                        (marker, call) -> call.result(marker.fields.integer("count", -1))));
        Registrations registrations = EngineRegistry.Collect(engine, List.of(test));
        service = ScriptTestAccess.open(registrations.scriptModules().toArray(new HostModule[0]));
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), registrations.entityScripting());
        resources = new Resources(new Resources.AllResourcesMethod(), 1, ResourceSources.builder()
                .add(ResourceSources.GAME_OWNER, new FolderSource(TestFiles.path("declared"))).build(),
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

    private Entity scripted(String script, MapProperties properties, EntityComponent... components) {
        Entity entity = new Entity(script).setBox(0, 0, 8, 8);
        for (EntityComponent component : components)
            entity.add(component);
        entity.add(new ScriptComponent("declare/" + script, properties));
        world.add(entity);
        return entity;
    }

    private Entity scripted(String script, EntityComponent... components) {
        return scripted(script, MapProperties.EMPTY, components);
    }

    // The script of the entity is disabled with a failure that starts so
    private void assertRefused(Entity entity, String failure) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        assertTrue(script.isDisabled(), "disabled");
        assertTrue(script.failure().startsWith(failure), script.failure());
        assertNull(entity.component(Marker.class), "no component added");
        assertNull(entity.component(Other.class), "no component added");
        assertTrue(messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains(failure)),
                messages(ELogLevel.ERROR).toString());
    }

    @Test
    void aTableOfEveryKindReadBeforeInit() {
        Entity entity = scripted("table");
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        assertFalse(entity.component(ScriptComponent.class).isDisabled());
        DeclaredFields fields = marker.fields;
        assertEquals("marker", fields.name());
        assertEquals(3, fields.integer("count", 0));
        assertEquals(1.5, fields.number("scale", 0));
        assertTrue(fields.bool("on", false));
        assertEquals("hi", fields.string("label", null));
        assertEquals(List.of("a", "b"), fields.strings("tags"));
        assertArrayEquals(new double[]{1, 2.5, 3, 4}, fields.numbers("box"));
        assertTrue(fields.has("box"));
        assertThrows(IllegalArgumentException.class, () -> fields.string("count", null), "another type: a bug");
        assertThrows(IllegalArgumentException.class, () -> fields.has("colour"), "not declared: a bug");

        // The sub-object is there in init
        IScriptCall seen = EntityScriptsTest.CallOf(entity.component(ScriptComponent.class), "seenCount");
        assertTrue(seen.invoke(1), messages(ELogLevel.ERROR).toString());
        assertEquals(3, seen.integer(0));
    }

    @Test
    void aFunctionOfTheProperties() {
        Entity entity = scripted("function", MapProperties.builder().integer("Count", 41).build());
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        assertEquals(42, marker.fields.integer("count", 0));
        assertEquals(List.of(), marker.fields.strings("tags"), "an empty list");
        assertNull(marker.fields.numbers("box"), "not written");
        assertEquals(7, marker.fields.number("scale", 7), "the value by default");
    }

    @Test
    void anErrorInTheFunctionAtItsLine() {
        assertRefused(scripted("failing"), "scripts/declare/failing.lua:4: boom");
    }

    @Test
    void keysFieldsAndValuesRefusedAtTheLineOfComponents() {
        assertRefused(scripted("unknownkey"), "scripts/declare/unknownkey.lua:2: components.markr: no component of "
                + "this name can be declared (declarable: marker, other)");
        assertRefused(scripted("unknownfield"), "scripts/declare/unknownfield.lua:3: components.marker.cuont: "
                + "unknown field (fields: count, scale, on, label, tags, box)");
        assertRefused(scripted("wrongtype"), "scripts/declare/wrongtype.lua:2: components.marker.count: an integer "
                + "expected, got string");
        assertRefused(scripted("wronglist"), "scripts/declare/wronglist.lua:2: components.marker.tags[2]: a string "
                + "expected, got number");
        assertRefused(scripted("notalist"), "scripts/declare/notalist.lua:2: components.marker.box: a list of "
                + "numbers expected, with the keys 1, 2, 3...");
        assertRefused(scripted("notatable"), "scripts/declare/notatable.lua:2: components is a table of components "
                + "or a function that returns one, not a number");
    }

    @Test
    void aValueTheReaderRefusesAndAllOrNone() {
        assertRefused(scripted("refused"), "scripts/declare/refused.lua:2: components.marker: the label refused is "
                + "refused");
        assertRefused(scripted("two"), "scripts/declare/two.lua:3: components.other: refused");
    }

    @Test
    void aComponentJavaAlreadyAddedIsDeclaredTwice() {
        Marker byJava = new Marker(null);
        Entity entity = scripted("plain", byJava);
        ScriptComponent script = entity.component(ScriptComponent.class);
        assertTrue(script.isDisabled());
        assertTrue(script.failure().startsWith("scripts/declare/plain.lua:2: components.marker: the entity already "
                + "has the component"), script.failure());
        assertTrue(script.failure().contains("declared twice"), script.failure());
        assertSame(byJava, entity.component(Marker.class));
    }

    @Test
    void declaredOnceWhenTheEntityComesBack() {
        Entity entity = scripted("plain");
        Marker marker = entity.component(Marker.class);
        assertNotNull(marker, messages(ELogLevel.ERROR).toString());
        world.remove(entity);
        world.update(0);
        world.add(entity);
        world.update(0);
        assertSame(marker, entity.component(Marker.class), "the same component kept");
        assertEquals(1, entity.components().stream().filter(component -> component instanceof Marker).count());
        assertFalse(entity.component(ScriptComponent.class).isDisabled(), entity.component(ScriptComponent.class)
                .failure());
        assertEquals(List.of(), messages(ELogLevel.ERROR));
    }
}
