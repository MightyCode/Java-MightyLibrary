package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The components seen as sub-objects of self (a component of the test declared as "counter"): its functions, nil
// without it, a second one by a name of its own, a dead sub-object once removed, a subclass, no allocation
@ExtendWith(BareEngineExtension.class)
class ScriptComponentsTest {
    private static final String HELPERS = String.join("\n",
            "local held = {}",
            "return {",
            "  get = function(e) return e.counter:get() end,",
            "  add = function(e, n) e.counter:add(n) end,",
            "  has = function(e, name) return e[name] ~= nil end,",
            "  same = function(e) return rawequal(e.counter, e.counter) end,",
            "  keep = function(e) held.counter = e.counter end,",
            "  useKept = function() local value = held.counter:get() return value end,",
            "  shadow = function(e) return e.shadow:get() end,",
            "  write = function(e) e.counter = 1 end,",
            "  writeSub = function(e) e.counter.value = 1 end,",
            "  loop = function(e, n) local sum = 0 for i = 1, n do sum = sum + e.counter:get() end return sum end,",
            "}");

    static class Counter extends EntityComponent {
        int value;

        Counter(int value) {
            this.value = value;
        }
    }

    static final class BigCounter extends Counter {
        BigCounter() {
            super(100);
        }
    }

    // Of a class no plugin declared
    static final class Lamp extends EntityComponent {}

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private LuaScriptService service;
    private EntityScripts scripts;
    private IScriptRef helpers;
    private final EntityWorld world = new EntityWorld();

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
        service = ScriptTestAccess.open();
        scripts = new EntityScripts(service, EntityScriptsTest.Glue(), EntityScriptsTest.Api(scripting -> scripting
                .component(Counter.class, "counter")
                .function("get", ScriptSignature.of("The value").returns("value", EScriptType.INTEGER),
                        (counter, call) -> call.result((long) counter.value))
                .function("add", ScriptSignature.of("Adds to the value").argument("n", EScriptType.INTEGER),
                        (counter, call) -> counter.value += call.intValue(0))));
        helpers = service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        world.clear();
        service.terminate();
        Engine.current().log().removeListener(listener);
    }

    private List<String> messages(ELogLevel level) {
        return logs.stream().filter(entry -> entry.level() == level).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private Entity added(EntityComponent... components) {
        Entity entity = new Entity("e");
        for (EntityComponent component : components)
            entity.add(component);
        world.add(entity);
        return entity;
    }

    // A helper called with the table of the entity first, its first result kept
    private IScriptCall call(String helper, Entity entity, Object... arguments) {
        IScriptRef table = scripts.table(entity);
        IScriptFunction function = helpers.function(helper);
        assertNotNull(function, helper);
        IScriptCall call = function.call().arg(table);
        for (Object argument : arguments)
            call.arg((long) (Integer) argument);
        table.release();
        return call;
    }

    private long integer(String helper, Entity entity) {
        IScriptCall call = call(helper, entity);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        return call.integer(0);
    }

    private boolean bool(String helper, Entity entity, String name) {
        IScriptRef table = scripts.table(entity);
        IScriptCall call = helpers.function(helper).call().arg(table).arg(name);
        assertTrue(call.invoke(1), messages(ELogLevel.ERROR).toString());
        boolean result = call.bool(0);
        table.release();
        return result;
    }

    private String lastError() {
        List<String> errors = messages(ELogLevel.ERROR);
        assertFalse(errors.isEmpty());
        return errors.get(errors.size() - 1);
    }

    @Test
    void aComponentIsASubObjectWithItsFunctions() {
        Counter counter = new Counter(2);
        Entity entity = added(counter);
        assertEquals(2, integer("get", entity));
        assertTrue(call("add", entity, 3).invoke(), messages(ELogLevel.ERROR).toString());
        assertEquals(5, counter.value);
        assertEquals(5, integer("get", entity));
        IScriptCall same = call("same", entity);
        assertTrue(same.invoke(1));
        assertTrue(same.bool(0), "the same sub-object at each read");
    }

    @Test
    void nilWithoutTheComponentAndAClassNotDeclaredIsNotSeen() {
        Entity entity = added(new Lamp());
        assertFalse(bool("has", entity, "counter"));
        assertFalse(bool("has", entity, "lamp"));
    }

    @Test
    void aSecondComponentOfANameIsSeenByANameOfItsOwn() {
        Counter shadow = new Counter(7);
        shadow.setScriptName("shadow");
        Entity entity = added(new Counter(1), shadow, new Counter(9));
        assertEquals(1, integer("get", entity), "the first one");
        assertEquals(7, integer("shadow", entity));
        List<String> warnings = messages(ELogLevel.WARNING);
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("not the next one") && warnings.get(0).contains("setScriptName"),
                warnings.get(0));
        // Said once
        assertEquals(1, integer("get", entity));
        assertEquals(1, messages(ELogLevel.WARNING).size());

        Entity named = new Entity("named");
        named.add(new Counter(0));
        assertThrows(IllegalStateException.class, () -> named.components().get(0).setScriptName("late"));
        assertThrows(IllegalArgumentException.class, () -> new Counter(0).setScriptName("Bad"));
    }

    @Test
    void aRemovedComponentLeavesADeadSubObject() {
        Counter counter = new Counter(4);
        Entity entity = added(counter);
        assertTrue(call("keep", entity).invoke(), messages(ELogLevel.ERROR).toString());
        assertEquals(1, scripts.liveComponentHandles());
        entity.remove(counter);
        assertEquals(0, scripts.liveComponentHandles());

        assertFalse(helpers.function("useKept").call().invoke());
        assertTrue(lastError().contains("scripts/helpers.lua:8: component removed"), lastError());
        assertFalse(bool("has", entity, "counter"));
        entity.add(new Counter(8));
        assertEquals(8, integer("get", entity), "a new sub-object for the new component");

        world.remove(entity);
        assertEquals(0, scripts.liveComponentHandles(), "released with the entity");
    }

    @Test
    void aSubclassOfADeclaredClassIsSeenByItsName() {
        assertEquals(100, integer("get", added(new BigCounter())));
    }

    @Test
    void theNameOfAComponentIsKeptByTheEngine() {
        Entity entity = added(new Counter(1));
        assertFalse(call("write", entity).invoke());
        assertTrue(lastError().contains("'counter' is a component (self.counter): it cannot be set"), lastError());
        assertFalse(call("writeSub", entity).invoke());
        assertTrue(lastError().contains("a sub-object of a component is read-only"), lastError());

        IScriptRef script = service.load("scripts/lever.lua",
                "local Lever = {}\nLever.counter = 3\nreturn Lever".getBytes(StandardCharsets.UTF_8));
        EntityScripts.Type type = scripts.type(script, "scripts/lever.lua");
        assertTrue(type.failure.contains("the field 'counter' has the name of a component (self.counter)"),
                type.failure);
        script.release();
    }

    @Test
    void aSubObjectReadAtEachTickAllocatesNothing() {
        Entity entity = added(new Counter(1));
        IScriptRef table = scripts.table(entity);
        IScriptFunction loop = helpers.function("loop");
        assertTrue(loop.call().arg(table).arg(10L).invoke(1), messages(ELogLevel.ERROR).toString());
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                loop.call().arg(table).arg(1L).invoke();
        }, 2000);
        table.release();
    }
}
