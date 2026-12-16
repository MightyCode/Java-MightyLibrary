package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Function;
import static io.github.mightycode.mightylib.scripting.internal.ScriptTesting.Load;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A call between Java and a script allocates nothing in Java with numbers, booleans and names: what a script of an
// entity does at each tick
class ScriptAllocationsTest {
    private static final int CALLS = 4000;

    private LuaScriptService service;

    @AfterEach
    void close() {
        if (service != null)
            service.terminate();
    }

    @Test
    void aCallOfAScriptWithNumbersBooleansAndNames() {
        service = ScriptTesting.Open();
        IScriptRef script = Load(service, "local M = {}\n"
                + "function M.update(dt, tick, grounded, state, self)\n"
                + "  if grounded and state == 'walk' then return dt * 2, tick + 1, false, 'idle' end\n"
                + "  return 0, 0, true, 'walk'\n"
                + "end\nreturn M");
        IScriptFunction update = script.function("update");
        int walk = service.symbol("walk");
        double[] sum = new double[1];

        Allocations.assertNoAllocationPerOperation(count -> {
            for (int index = 0; index < count; ++index) {
                IScriptCall call = update.call().arg(0.016).arg((long) index).arg(true).argSymbol(walk).arg(script);
                if (!call.invoke(4))
                    throw new IllegalStateException("the call failed");
                sum[0] += call.number(0) + call.integer(1) + (call.bool(2) ? 1 : 0) + (call.isNone(3) ? 1 : 0);
            }
        }, CALLS);
        assertTrue(sum[0] > 0);

        // Without argument nor result
        IScriptFunction nothing = Load(service, "return { run = function() end }").function("run");
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int index = 0; index < count; ++index) {
                nothing.invoke();
                nothing.call().invoke();
            }
        }, CALLS);
    }

    @Test
    void aCallOfAFunctionOfJavaWithNumbersBooleansAndNames() {
        double[] sum = new double[1];
        int[] last = new int[1];
        service = ScriptTesting.OpenWith(Function("move", ScriptSignature.of("Moves")
                        .argument("x", EScriptType.NUMBER).argument("steps", EScriptType.INTEGER)
                        .argument("grounded", EScriptType.BOOLEAN).argument("clip", EScriptType.SYMBOL)
                        .optional("speed", EScriptType.NUMBER)
                        .returns("x", EScriptType.NUMBER).returns("steps", EScriptType.INTEGER)
                        .returns("grounded", EScriptType.BOOLEAN).returns("clip", EScriptType.SYMBOL),
                call -> {
                    sum[0] += call.number(0) + call.intValue(1) + call.number(4, 1.0);
                    last[0] = call.symbol(3);
                    call.result(call.number(0) + 1);
                    call.result(call.integer(1) + 1);
                    call.result(!call.bool(2));
                    call.resultSymbol(call.symbol(3));
                }));
        // The loop is in the script: one call from Java, `count` calls of the function of Java
        IScriptFunction loop = Load(service, "return { loop = function(count)\n"
                + "  local x, steps, grounded, clip = 0.5, 0, true, 'walk'\n"
                + "  for _ = 1, count do\n"
                + "    x, steps, grounded, clip = test.move(x, steps, grounded, clip)\n"
                + "    x = test.move(x, 2.0, grounded, 'jump', 3)\n"
                + "  end\n"
                + "  return steps\n"
                + "end }").function("loop");
        long[] steps = new long[1];

        Allocations.assertNoAllocationPerOperation(count -> {
            IScriptCall call = loop.call().arg((long) count);
            if (!call.invoke(1))
                throw new IllegalStateException("the call failed");
            steps[0] = call.integer(0);
        }, CALLS);
        assertEquals(4L * CALLS, steps[0]);
        assertEquals(service.symbol("jump"), last[0]);
        assertTrue(sum[0] > 0);
    }

    @Test
    void aCallNestedInAFunctionOfJava() {
        IScriptFunction[] inner = new IScriptFunction[1];
        service = ScriptTesting.OpenWith(Function("ask", ScriptSignature.of("Asks the script")
                .argument("value", EScriptType.NUMBER).returns("answer", EScriptType.NUMBER), call -> {
            IScriptCall nested = inner[0].call().arg(call.number(0));
            call.result(nested.invoke(1) ? nested.number(0) : -1);
        }));
        IScriptRef script = Load(service, "local M = {}\nfunction M.inner(value) return value + 1 end\n"
                + "function M.outer(value) return test.ask(value) end\nreturn M");
        inner[0] = script.function("inner");
        IScriptFunction outer = script.function("outer");
        double[] sum = new double[1];

        Allocations.assertNoAllocationPerOperation(count -> {
            for (int index = 0; index < count; ++index) {
                IScriptCall call = outer.call().arg((double) index);
                if (!call.invoke(1))
                    throw new IllegalStateException("the call failed");
                sum[0] += call.number(0);
            }
        }, CALLS);
        assertTrue(sum[0] > 0);
    }
}
