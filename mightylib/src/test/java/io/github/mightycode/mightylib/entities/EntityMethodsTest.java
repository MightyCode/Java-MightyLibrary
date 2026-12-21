package io.github.mightycode.mightylib.entities;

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

// The methods of the entities by class (a method of a game on its class and its subclasses only) and the callbacks
// of a game in the mask of a type
@ExtendWith(BareEngineExtension.class)
class EntityMethodsTest {
    private static final String HELPERS = String.join("\n",
            "return {",
            "  has = function(e, name) return e[name] ~= nil end,",
            "  pull = function(e) return e:pull() end,",
            "  dot = function(e) local pulls = e.pull(3) return pulls end,",
            "}");

    static class Lever extends Entity {
        int pulls;

        Lever() {
            super("lever");
        }
    }

    static final class BigLever extends Lever {}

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
                .entityMethod(Lever.class, "pull", ScriptSignature.of("Pulls the lever")
                        .returns("pulls", EScriptType.INTEGER), (lever, call) -> call.result((long) ++lever.pulls))
                .callback("onInteract", ScriptSignature.of("Someone interacts").argument("who", EScriptType.ENTITY))));
        helpers = service.load("scripts/helpers.lua", HELPERS.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        world.clear();
        service.terminate();
        Engine.current().log().removeListener(listener);
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private boolean has(Entity entity, String name) {
        IScriptRef table = scripts.table(entity);
        IScriptFunction function = helpers.function("has");
        IScriptCall call = function.call().arg(table).arg(name);
        assertTrue(call.invoke(1), errors().toString());
        boolean found = call.bool(0);
        table.release();
        return found;
    }

    private IScriptRef load(String source) {
        return service.load("scripts/lever.lua", source.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aMethodIsOnTheEntitiesOfItsClassAndOfItsSubclassesOnly() {
        Lever lever = new Lever();
        BigLever big = new BigLever();
        Entity plain = new Entity("plain");
        world.add(lever);
        world.add(big);
        world.add(plain);

        assertTrue(has(lever, "pull"));
        assertTrue(has(big, "pull"), "a subclass");
        assertFalse(has(plain, "pull"));
        assertTrue(has(plain, "x"), "the methods of Entity on every entity");
        assertTrue(has(big, "send"), "and those of the glue");

        IScriptRef table = scripts.table(big);
        IScriptFunction pull = helpers.function("pull");
        IScriptCall call = pull.call().arg(table);
        assertTrue(call.invoke(1), errors().toString());
        assertEquals(1, call.integer(0));
        assertEquals(1, big.pulls);

        // Called with '.'
        IScriptFunction dot = helpers.function("dot");
        assertFalse(dot.call().arg(table).invoke());
        String last = errors().get(errors().size() - 1);
        assertTrue(last.contains("scripts/helpers.lua:4: a method of an entity is called with ':' (self:pull()), "
                + "got number"), last);
        table.release();
    }

    // The methods of the engine on every entity, through the same injection point
    @Test
    void theMethodsOfTheEngine() {
        Entity carrier = new Entity("carrier").setBox(10, 20, 4, 2);
        Entity crate = new Entity("crate").setBox(0, 0, 1, 1);
        world.add(carrier);
        world.add(crate);
        IScriptRef engine = service.load("scripts/engine.lua", String.join("\n",
                "return { run = function(e, c)",
                "  e:moveBy(1, 2)",
                "  local w, h = e:width(), e:height()",
                "  e:subscribe('alarm')",
                "  local was = e:unsubscribe('alarm')",
                "  e:attachTo(c, 1)",
                "  e:detach()",
                "  local ok = pcall(function() e:removeForGood() end)",
                "  return w + h, e:name(), e:id() == nil, was and not ok, e:destroy()",
                "end }").getBytes(StandardCharsets.UTF_8));
        IScriptRef crateTable = scripts.table(crate);
        IScriptRef carrierTable = scripts.table(carrier);
        IScriptCall run = engine.function("run").call().arg(crateTable).arg(carrierTable);
        assertTrue(run.invoke(5), errors().toString());
        assertEquals(2, run.number(0));
        assertEquals("crate", run.string(1));
        assertTrue(run.bool(2), "no map id");
        assertTrue(run.bool(3), "unsubscribed; removeForGood refused without map id");
        assertTrue(run.bool(4), "destroyed");
        assertEquals(11, crate.x(), "placed at the carrier and its offset by attachTo");
        assertNull(crate.world());
        crateTable.release();
        carrierTable.release();
        engine.release();
    }

    @Test
    void aFunctionOfAScriptWithTheNameOfAMethodOfAGameIsRefusedAtItsLine() {
        IScriptRef script = load("local Door = {}\n\nfunction Door:pull()\nend\nreturn Door");
        EntityScripts.Type type = scripts.type(script, "scripts/lever.lua");
        assertNull(type.meta);
        assertTrue(type.failure.startsWith("scripts/lever.lua:3: the function 'pull' has the name of a method of "
                + "the entities (self:pull())"), type.failure);
        script.release();
    }

    @Test
    void aCallbackOfTheGameIsInTheMaskAndATypoIsReported() {
        IScriptRef script = load("local Door = {}\nfunction Door:onInteract(who) end\n\nfunction Door:onInterac(who) "
                + "end\nfunction Door:open() end\nreturn Door");
        EntityScripts.Type type = scripts.type(script, "scripts/lever.lua");
        assertNull(type.failure);
        int onInteract = scripts.callbackIndex("onInteract");
        assertEquals(11, onInteract, "after the eleven of the engine");
        assertEquals(1L << onInteract, type.callbacks);
        assertEquals(-1, scripts.callbackIndex("onInterac"));
        assertEquals("scripts/lever.lua:4: the function 'onInterac' is not a declared callback (a typo?): it is "
                + "never called by the engine", type.warnings);

        IScriptRef none = load("local Door = {}\nfunction Door:open() end\nreturn Door");
        EntityScripts.Type bare = scripts.type(none, "scripts/lever.lua");
        assertEquals(0, bare.callbacks);
        assertNull(bare.warnings);
        script.release();
        none.release();
        type.meta.release();
        bare.meta.release();
    }
}
