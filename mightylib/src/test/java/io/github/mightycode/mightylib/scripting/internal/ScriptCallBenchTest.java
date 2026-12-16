package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import party.iroiro.luajava.JFunction;
import party.iroiro.luajava.Lua;
import party.iroiro.luajava.LuaNatives;
import party.iroiro.luajava.lua54.Lua54;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Function;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;

/*
 * Bench of the cost of a call between Java and a script, in each direction. A function of Java called by a script
 * is measured through the service (arguments checked against the signature, a name replaced by its integer in Lua,
 * results kept then pushed) and on a bare LuaJava state, the floor of what the library allows (types checked with
 * one JNI call per argument, a name read as a String and looked up in a map).
 * Only with -Dmightylib.bench=true: it measures, it checks nothing. One JSON line per case: ns per call (median of
 * the passes after a warm-up).
 *
 * Read on 2026-12-13 (development machine, JDK 21), the budget counted as in a game: Java to Lua 34 ns without
 * argument, 74 ns with 3 arguments and 2 results; Lua to Java 137 ns for the bare call of LuaJava (not counted),
 * 147 ns through the service without argument, 196 ns with 2 numbers and a result, 254 ns with a number, an integer,
 * a name and a result (269 ns bare, with a String allocated). The same checks written in Lua (math.type, type per
 * argument) cost 45 ns more for the 2 numbers: a call of a C function from Lua is dearer than a JNI call (about
 * 6 ns), so only the names are handled in Lua. A function read from its module at each call (test.add) costs 20 ns
 * more than one kept in a local.
 * The count of the instructions (the budget) doubles the cost of the code of a script that calls nothing: 10.8 ns
 * per turn of a small loop against 5.4 ns with the budget at 0; it adds 5 to 15 % to a call.
 * In an engine, a call of a script that starts outside of any script is timed for the counters of the engine
 * (EngineStats, two readings of the clock): 83 ns against 33 ns for the call without argument.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
@ExtendWith(BareEngineExtension.class)
class ScriptCallBenchTest {
    private static final int PASSES = 31;
    private static final int CALLS = 20_000;
    private static final int LUA_TNUMBER = 3;
    private static final int LUA_TSTRING = 4;

    // `run` makes that number of calls
    private static void bench(String name, IntConsumer run) {
        for (int pass = 0; pass < 20; ++pass)
            run.accept(CALLS);
        double[] nanos = new double[PASSES];
        for (int pass = 0; pass < PASSES; ++pass) {
            long start = System.nanoTime();
            run.accept(CALLS);
            nanos[pass] = (System.nanoTime() - start) / (double) CALLS;
        }
        Arrays.sort(nanos);
        System.out.printf(Locale.ROOT, "{\"bench\":\"scripts\",\"case\":\"%s\",\"nsPerCall\":%.1f}%n", name,
                nanos[PASSES / 2]);
    }

    private static void loop(IScriptFunction function, int count) {
        if (!function.call().arg((long) count).invoke())
            throw new IllegalStateException("the loop failed");
    }

    @Test
    void javaCallsAScript() {
        LuaScriptService service = ScriptTesting.Open();
        try {
            IScriptRef script = Load(service, "return { nothing = function() end,\n"
                    + "  update = function(dt, tick, grounded) return dt * 2, tick end }");
            IScriptFunction nothing = script.function("nothing");
            IScriptFunction update = script.function("update");
            double[] sum = new double[1];

            bench("java to lua: no argument, no result", count -> {
                for (int index = 0; index < count; ++index)
                    nothing.invoke();
            });
            bench("java to lua: 3 arguments, 2 results", count -> {
                for (int index = 0; index < count; ++index) {
                    IScriptCall call = update.call().arg(0.016).arg((long) index).arg(true);
                    if (call.invoke(2))
                        sum[0] += call.number(0) + call.integer(1);
                }
            });

            // As in an engine: each call counted, and timed when it starts outside of any script
            service.setStats(MainUtilsAccess.stats().create());
            bench("java to lua: no argument, no result, counted and timed", count -> {
                for (int index = 0; index < count; ++index)
                    nothing.invoke();
            });
        } finally {
            service.terminate();
        }
    }

    // What the count of the instructions costs to a script that calls nothing: one "call" is one turn of a loop
    @Test
    void aLoopOfAScriptWithAndWithoutItsBudget() {
        LuaScriptService service = ScriptTesting.Open();
        try {
            IScriptFunction turns = Load(service, "return { run = function(count)\n"
                    + "  local sum = 0\n  for index = 1, count do sum = sum + index % 7 end\n  return sum\nend }")
                    .function("run");
            bench("lua loop turn, budget counted", count -> loop(turns, count * 50));
            service.budgetTweak().set(0);
            bench("lua loop turn, no budget", count -> loop(turns, count * 50));
        } finally {
            service.terminate();
        }
    }

    @Test
    void aScriptCallsJavaThroughTheService() {
        LuaScriptService service = ScriptTesting.OpenWith(
                Function("nothing", ScriptSignature.of("Nothing"), call -> {}),
                Function("add", ScriptSignature.of("Adds").argument("a", EScriptType.NUMBER)
                                .argument("b", EScriptType.NUMBER).returns("sum", EScriptType.NUMBER),
                        call -> call.result(call.number(0) + call.number(1))),
                Function("play", ScriptSignature.of("Plays").argument("x", EScriptType.NUMBER)
                                .argument("steps", EScriptType.INTEGER).argument("clip", EScriptType.SYMBOL)
                                .returns("x", EScriptType.NUMBER),
                        call -> call.result(call.number(0) + call.integer(1) + call.symbol(2))));
        try {
            IScriptRef script = Load(service, "local nothing, add, play = test.nothing, test.add, test.play\n"
                    + "return {\n"
                    + "  nothing = function(count) for _ = 1, count do nothing() end end,\n"
                    + "  add = function(count) local x = 0.5 for _ = 1, count do x = add(x, 1.5) end end,\n"
                    + "  play = function(count) local x = 0.5 for _ = 1, count do x = play(x, 2, 'walk') end end,\n"
                    + "  global = function(count) local x = 0.5 for _ = 1, count do x = test.add(x, 1.5) end end,\n"
                    + "}");
            for (String name : new String[]{"nothing", "add", "play", "global"}) {
                IScriptFunction function = script.function(name);
                bench("lua to java, service: " + name, count -> loop(function, count));
            }
        } finally {
            service.terminate();
        }
    }

    @Test
    void aScriptCallsJavaOnABareState() {
        try (Lua lua = new Lua54()) {
            LuaNatives natives = lua.getLuaNatives();
            long state = lua.getPointer();
            Map<String, Integer> symbols = new HashMap<>();
            symbols.put("walk", 1);

            lua.push((JFunction) caller -> 0);
            lua.setGlobal("nothing");
            lua.push((JFunction) caller -> {
                if (natives.lua_type(state, 1) != LUA_TNUMBER || natives.lua_type(state, 2) != LUA_TNUMBER)
                    throw new IllegalArgumentException("number expected");
                double sum = natives.lua_tonumber(state, 1) + natives.lua_tonumber(state, 2);
                natives.lua_pushnumber(state, sum);
                return 1;
            });
            lua.setGlobal("add");
            lua.push((JFunction) caller -> {
                if (natives.lua_type(state, 1) != LUA_TNUMBER || natives.luaJ_isinteger(state, 2) == 0
                        || natives.lua_type(state, 3) != LUA_TSTRING)
                    throw new IllegalArgumentException("wrong type");
                Integer symbol = symbols.get(caller.toString(3));
                double sum = natives.lua_tonumber(state, 1) + natives.lua_tointeger(state, 2) + symbol;
                natives.lua_pushnumber(state, sum);
                return 1;
            });
            lua.setGlobal("play");
            lua.run("local nothing, add, play = nothing, add, play\n"
                    + "loops = {\n"
                    + "  nothing = function(count) for _ = 1, count do nothing() end end,\n"
                    + "  add = function(count) local x = 0.5 for _ = 1, count do x = add(x, 1.5) end end,\n"
                    + "  play = function(count) local x = 0.5 for _ = 1, count do x = play(x, 2, 'walk') end end,\n"
                    + "}");

            for (String name : new String[]{"nothing", "add", "play"}) {
                bench("lua to java, bare: " + name, count -> {
                    lua.getGlobal("loops");
                    lua.getField(-1, name);
                    lua.push((long) count);
                    lua.pCall(1, 0);
                    lua.setTop(0);
                });
            }
        }
    }
}
