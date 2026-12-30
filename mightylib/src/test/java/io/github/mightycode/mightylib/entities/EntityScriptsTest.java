package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.ScriptingSection;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The handles of the entities and the glue of their tables (entity.lua): identity, bare tables, stale handles
@ExtendWith(BareEngineExtension.class)
class EntityScriptsTest {
    // Functions of a test script that use the tables of the entities as a script does
    private static final String HELPERS = String.join("\n",
            "return {",
            "  same = function(a, b) return rawequal(a, b) end,",
            "  alive = function(e) return e:isAlive() end,",
            "  x = function(e) local x = e:x() return x end,",
            "  place = function(e) e:setPosition(3, 4) end,",
            "  write = function(e, key) e[key] = 1 end,",
            "  read = function(e, key) return e[key] end,",
            "  tail = function(e) return e:x() end,",
            "}");

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private IScriptRef helpers;

    // What the engine declares for the scripts of the entities, then what the test adds (plugin "test")
    static EntityScriptApi Api(Consumer<ScriptingSection> game) {
        IPlugin engine = Plugin(Identifier.ENGINE_NAMESPACE, EngineEntityScripting::Register);
        return EngineRegistry.Collect(engine, List.of(Plugin("test", game))).entityScripting();
    }

    static EntityScriptApi EngineApi() {
        return Api(scripting -> {});
    }

    private static IPlugin Plugin(String namespace, Consumer<ScriptingSection> register) {
        return new IPlugin() {
            @Override
            public String namespace() {
                return namespace;
            }

            @Override
            public void register(EngineRegistry registry) {
                register.accept(registry.scripting());
            }
        };
    }

    // A function of the script of an entity that is not a callback, called with self first; null when undefined
    static IScriptCall CallOf(ScriptComponent script, String name) {
        IScriptFunction function = script.function(name);
        return function == null ? null : function.call().arg(script.self());
    }

    static byte[] Glue() {
        String path = "/assets/mightylib/" + EntityScripts.GLUE_PATH;
        try (InputStream input = EntityScripts.class.getResourceAsStream(path)) {
            assertNotNull(input, path);
            return input.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
        service = ScriptTestAccess.open();
        scripts = new EntityScripts(service, Glue(), EngineApi());
        helpers = service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        Engine.current().log().removeListener(listener);
    }

    @Test
    void aGlueThatDoesNotStartLeavesTheServiceToTheNextOne() {
        LuaScriptService other = ScriptTestAccess.open();
        try {
            IllegalStateException failed = assertThrows(IllegalStateException.class, () -> new EntityScripts(other,
                    "return {}".getBytes(StandardCharsets.UTF_8), EngineApi()));
            assertTrue(failed.getMessage().contains("returns no function type"), failed.getMessage());
            assertNull(other.attachment(EntityScripts.class));
            assertDoesNotThrow(() -> new EntityScripts(other, Glue(), EngineApi()));
        } finally {
            other.terminate();
        }
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    // Calls a helper with these tables, its first result kept
    private IScriptCall call(String helper, IScriptRef... tables) {
        IScriptFunction function = helpers.function(helper);
        assertNotNull(function, helper);
        IScriptCall call = function.call();
        for (IScriptRef table : tables)
            call.arg(table);
        return call;
    }

    private boolean same(IScriptRef a, IScriptRef b) {
        IScriptCall call = call("same", a, b);
        assertTrue(call.invoke(1), errors().toString());
        return call.bool(0);
    }

    @Test
    void aHandleIsRefusedOnceReleasedAndItsIndexReused() {
        ScriptHandles<Entity> handles = ScriptHandles.Entities();
        Entity a = new Entity("a");
        long handle = handles.handle(a);
        assertNotEquals(0, handle);
        assertEquals(handle, handles.handle(a), "the same while not released");
        assertSame(a, handles.get(handle));
        assertEquals(1, handles.size());

        assertEquals(handle, handles.release(a));
        assertNull(handles.get(handle));
        assertEquals(0, handles.release(a), "released once");
        assertEquals(0, handles.size());

        Entity b = new Entity("b");
        long next = handles.handle(b);
        assertEquals(handle & 0xFFFFFFFFL, next & 0xFFFFFFFFL, "the index is reused");
        assertNotEquals(handle, next, "with the next generation");
        assertNull(handles.get(handle), "the old handle still refused");
        assertSame(b, handles.get(next));
        assertNull(handles.get(0));
        assertNull(handles.get(12345L), "never given");
    }

    @Test
    void manyHandlesGrowTheArrays() {
        ScriptHandles<Entity> handles = ScriptHandles.Entities();
        Entity[] entities = new Entity[500];
        long[] given = new long[entities.length];
        for (int i = 0; i < entities.length; ++i) {
            entities[i] = new Entity();
            given[i] = handles.handle(entities[i]);
        }
        for (int i = 0; i < entities.length; ++i)
            assertSame(entities[i], handles.get(given[i]));
    }

    @Test
    void anEntityWithoutScriptHasTheSameBareTable() {
        EntityWorld world = new EntityWorld();
        Entity lever = new Entity("lever");
        world.add(lever);
        IScriptRef first = scripts.table(lever);
        IScriptRef second = scripts.table(lever);
        assertTrue(same(first, second));
        assertEquals(1, scripts.liveTables());

        IScriptCall alive = call("alive", first);
        assertTrue(alive.invoke(1));
        assertTrue(alive.bool(0));

        lever.setPosition(5, 6);
        IScriptCall x = call("x", first);
        assertTrue(x.invoke(1));
        assertEquals(5.0, x.number(0));
        assertTrue(call("place", first).invoke());
        assertEquals(3f, lever.x());
        assertEquals(4f, lever.y());
        first.release();
        second.release();
    }

    @Test
    void theTableOfARemovedEntityIsDead() {
        EntityWorld world = new EntityWorld();
        Entity lever = new Entity("lever");
        world.add(lever);
        IScriptRef table = scripts.table(lever);
        long handle = lever.scriptHandle();
        world.remove(lever);

        assertNull(scripts.entity(handle), "the handle is refused");
        assertEquals(0, scripts.liveHandles());
        assertEquals(0, scripts.liveTables());
        IScriptCall alive = call("alive", table);
        assertTrue(alive.invoke(1));
        assertFalse(alive.bool(0));

        assertFalse(call("x", table).invoke(1));
        assertTrue(errors().get(errors().size() - 1).contains("scripts/helpers.lua:4: entity removed"),
                errors().toString());
        // 'return e:x()' is a tail call: the frame of the script is gone, the error says why it names no line
        assertFalse(call("tail", table).invoke(1));
        String lost = errors().get(errors().size() - 1);
        assertTrue(lost.contains("entity removed (raised under a 'return f(...)' that ends a function: this tail call "
                + "keeps no line; 'local r = f(...) return r' keeps it)"), lost);
        assertFalse(lost.contains("helpers.lua:8:"), lost);

        // Added again: a new table, not the old one
        world.add(lever);
        IScriptRef again = scripts.table(lever);
        assertFalse(same(table, again));
        table.release();
        again.release();
    }

    @Test
    void aMethodOfTheEngineCannotBeSet() {
        EntityWorld world = new EntityWorld();
        Entity lever = new Entity("lever");
        world.add(lever);
        IScriptRef table = scripts.table(lever);

        IScriptCall write = call("write", table).arg("x");
        assertFalse(write.invoke());
        assertTrue(errors().get(errors().size() - 1).contains("scripts/helpers.lua:6: 'x' is a method of the entities"),
                errors().toString());

        assertTrue(call("write", table).arg("hp").invoke(), "a field of the script is free");
        IScriptCall read = call("read", table).arg("hp");
        assertTrue(read.invoke(1));
        assertEquals(1, read.integer(0));
        table.release();
    }

    private IScriptRef load(String source) {
        return service.load("scripts/lever.lua", source.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theTypeOfAScriptReadsItsCallbacks() {
        IScriptRef script = load("local Lever = {}\nfunction Lever.init(self) end\nfunction Lever.update(self, dt) "
                + "end\nfunction Lever:onSignal(name) end\nLever.speed = 3\nreturn Lever");
        EntityScripts.Type type = scripts.type(script, "scripts/lever.lua");
        assertNull(type.failure);
        assertEquals((1L << scripts.callbackIndex("init")) | (1L << scripts.callbackIndex("update"))
                | (1L << scripts.callbackIndex("onSignal")), type.callbacks);

        EntityWorld world = new EntityWorld();
        Entity lever = new Entity("lever");
        world.add(lever);
        IScriptRef values = scripts.props();
        IScriptRef table = scripts.instance(type.meta, lever, values, false);
        assertNotNull(table);
        IScriptRef found = scripts.table(lever);
        assertTrue(same(table, found), "the table of the script is the table of the entity");

        IScriptCall speed = call("read", table).arg("speed");
        assertTrue(speed.invoke(1));
        assertEquals(3, speed.integer(0), "a field of the script read through self");
        IScriptCall method = call("x", table);
        assertTrue(method.invoke(1), errors().toString());
        script.release();
        values.release();
        table.release();
        found.release();
        type.meta.release();
    }

    @Test
    void aFunctionWithTheNameOfAMethodIsRefusedAtItsLine() {
        IScriptRef script = load("local Lever = {}\n\nfunction Lever:send()\nend\nreturn Lever");
        EntityScripts.Type type = scripts.type(script, "scripts/lever.lua");
        assertNull(type.meta);
        assertTrue(type.failure.startsWith("scripts/lever.lua:3: the function 'send' has the name of a method"),
                type.failure);

        IScriptRef notTable = load("return 3");
        EntityScripts.Type number = scripts.type(notTable, "scripts/lever.lua");
        assertNull(number.meta);
        assertTrue(number.failure.contains("returns a table, not a number"), number.failure);
        script.release();
        notTable.release();
    }
}
