package io.github.mightycode.mightylib.random.internal;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The module random of the scripts: draws of the other streams, that leave the one of the game as it was
class ScriptRandomModuleTest {
    private static final Identifier LOOT = Identifier.of("mygame", "loot");

    private final RandomStreams random = new RandomStreams(7);
    private LuaScriptService service;

    @BeforeEach
    void setUp() {
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                ScriptRandom.Register(registry.scripting(), () -> random);
            }
        };
        service = ScriptTestAccess.open(random.game(), EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
    }

    private String refusal(String source) {
        return assertThrows(ScriptException.class, () -> service.load("scripts/test.lua",
                source.getBytes(StandardCharsets.UTF_8))).getMessage();
    }

    @Test
    void theEffectsLeaveTheGameAsItWas() {
        SeededRandom expected = new RandomStreams(7).effects();
        assertEquals(Long.toString(expected.range(1, 6)), service.eval("random.effects(6)"));
        assertEquals(Long.toString(expected.range(-3, 3)), service.eval("random.effects(-3, 3)"));
        assertEquals("true", service.eval("math.type(random.effects()) == 'float'"));
        assertEquals("true", service.eval("math.type(random.effects(2)) == 'integer'"));
        assertEquals(random.game().seed(), random.game().state());

        assertEquals(Long.toString(new RandomStreams(7).game().range(1, 100)), service.eval("math.random(100)"));
    }

    @Test
    void aNamedStreamIsTheOneOfJava() {
        SeededRandom expected = new RandomStreams(7).stream(LOOT);
        assertEquals(Long.toString(expected.range(1, 1000)), service.eval("random.stream('mygame:loot', 1000)"));
        assertEquals(Long.toString(expected.range(5, 9)), service.eval("random.stream('mygame:loot', 5, 9)"));
        assertEquals(Long.toString(expected.range(Long.MIN_VALUE, Long.MAX_VALUE)),
                service.eval("random.stream('mygame:loot', 0)"));
        assertEquals(expected.state(), random.stream(LOOT).state());
        assertEquals("true", service.eval("math.type(random.stream('mygame:loot')) == 'float'"));

        // The same object after a new seed: what the glue keeps stays right
        random.setSeed(8);
        assertEquals(Long.toString(new RandomStreams(8).stream(LOOT).range(1, 1000)),
                service.eval("random.stream('mygame:loot', 1000)"));
    }

    @Test
    void aWrongCallIsRefusedAtItsLine() {
        String empty = refusal("\nlocal value = random.effects(3, 1)\nreturn value");
        assertTrue(empty.startsWith("scripts/test.lua:2: bad argument #2 to 'random.effects' (interval is empty)"),
                empty);
        String shifted = refusal("local value = random.stream('mygame:loot', 3, 1)\nreturn value");
        assertTrue(shifted.startsWith("scripts/test.lua:1: bad argument #3 to 'random.stream' (interval is empty)"),
                shifted);
        String unnamed = refusal("local value = random.stream()\nreturn value");
        assertTrue(unnamed.startsWith("scripts/test.lua:1: random.stream: argument 1 (name): string expected, got nil"),
                unnamed);
        String invalid = refusal("local value = random.stream('loot')\nreturn value");
        assertTrue(invalid.startsWith("scripts/test.lua:1: random.stream: the stream ->loot<- is not an identifier"),
                invalid);
    }

    @Test
    void aDrawAllocatesNothing() {
        IScriptFunction loop = service.load("scripts/test.lua", ("return { loop = function(count)\n"
                + "  local sum = 0\n"
                + "  for _ = 1, count do\n"
                + "    sum = sum + random.effects() + random.effects(6) + random.stream('mygame:loot', 1, 6)\n"
                + "      + math.random() + math.random(6)\n"
                + "  end\n"
                + "  return sum\n"
                + "end }").getBytes(StandardCharsets.UTF_8)).function("loop");
        Allocations.assertNoAllocationPerOperation(count -> {
            IScriptCall call = loop.call().arg((long) count);
            if (!call.invoke(1))
                throw new IllegalStateException("the call failed");
        }, 2000);
    }
}
