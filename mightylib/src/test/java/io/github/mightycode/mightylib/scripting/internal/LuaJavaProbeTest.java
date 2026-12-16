package io.github.mightycode.mightylib.scripting.internal;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;
import party.iroiro.luajava.JFunction;
import party.iroiro.luajava.Lua;
import party.iroiro.luajava.LuaException;
import party.iroiro.luajava.LuaNatives;
import party.iroiro.luajava.lua54.Lua54;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Guard of the dependency: the facts about LuaJava and Lua 5.4 the script service is built on. A fact that changes
// with a new version of LuaJava fails here first, with its name, before any test of the service.
class LuaJavaProbeTest {
    private static ByteBuffer direct(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
        buffer.put(bytes).flip();
        return buffer;
    }

    @Test
    void aStateOpensAndCloses() {
        Lua lua = new Lua54();
        lua.run("x = 1 + 1");
        lua.getGlobal("x");
        assertEquals(2, lua.toInteger(-1));
        lua.close();
        // Closing twice is harmless
        lua.close();
    }

    @Test
    void aNewStateHasTheBaseLibraryAndTheJavaModule() {
        try (Lua lua = new Lua54()) {
            lua.getGlobal("java");
            assertTrue(lua.isTable(-1), "java is the door to every Java class: present in a new state");
            lua.pop(1);
            // The base library is there, with what reads files and compiles code: the sandbox of the scripts is a
            // list of what is allowed, never this table of globals
            for (String base : new String[]{"print", "pairs", "pcall", "load", "loadfile", "dofile",
                    "collectgarbage"}) {
                lua.getGlobal(base);
                assertTrue(lua.isFunction(-1), base + " is in a new state");
                lua.pop(1);
            }
            for (String library : new String[]{"string", "table", "math", "io", "os", "debug", "package", "utf8",
                    "coroutine", "require"}) {
                lua.getGlobal(library);
                assertTrue(lua.isNil(-1), library + " is not opened in a new state");
                lua.pop(1);
            }

            lua.pushNil();
            lua.setGlobal("java");
            lua.getGlobal("java");
            assertTrue(lua.isNil(-1));
            lua.pop(1);

            // The libraries open one by one
            lua.openLibrary("math");
            lua.run("r = math.floor(2.5)");
            lua.getGlobal("r");
            assertEquals(2, lua.toInteger(-1));
            lua.getGlobal("io");
            assertTrue(lua.isNil(-1));
        }
    }

    @Test
    void luaCallsJavaAndJavaCallsLua() {
        try (Lua lua = new Lua54()) {
            lua.push((JFunction) state -> {
                state.push(state.toNumber(1) * state.toNumber(2));
                return 1;
            });
            lua.setGlobal("multiply");
            lua.run("function twice(a, b) local r = multiply(a, b) return r, r * 2 end");

            lua.getGlobal("twice");
            lua.push(3L);
            lua.push(4L);
            lua.pCall(2, 2);
            assertEquals(12.0, lua.toNumber(-2));
            assertEquals(24.0, lua.toNumber(-1));
            lua.pop(2);
            assertEquals(0, lua.getTop());
        }
    }

    @Test
    void anErrorCarriesItsFileAndLine() {
        try (Lua lua = new Lua54()) {
            // The '@' makes Lua show the name as a file name, untouched
            lua.load(direct("local a = 1\nlocal b = nil + a\n"), "@scripts/demo/broken.lua");
            LuaException error = assertThrows(LuaException.class, () -> lua.pCall(0, 0));
            assertTrue(error.getMessage().startsWith("scripts/demo/broken.lua:2:"), error.getMessage());

            LuaException syntax = assertThrows(LuaException.class,
                    () -> lua.load(direct("local a = \nend\n"), "@scripts/demo/syntax.lua"));
            assertTrue(syntax.getMessage().startsWith("scripts/demo/syntax.lua:2:"), syntax.getMessage());
            assertEquals(LuaException.LuaError.SYNTAX, syntax.type);
        }
    }

    @Test
    void theTracebackComesFromTheDebugLibrary() {
        try (Lua lua = new Lua54()) {
            lua.openLibrary("debug");
            // The message handler of a raw pcall: the stack is still the one of the error
            LuaNatives natives = lua.getLuaNatives();
            long state = lua.getPointer();
            lua.run("traceback = debug.traceback");
            lua.getGlobal("traceback");
            lua.load(direct("local function inner() error('boom') end\nlocal function outer() inner() end\nouter()\n"),
                    "@scripts/trace.lua");
            int code = natives.lua_pcall(state, 0, 0, 1);
            assertTrue(code != 0);
            String message = lua.toString(-1);
            assertNotNull(message);
            assertTrue(message.startsWith("scripts/trace.lua:1: boom"), message);
            assertTrue(message.contains("stack traceback:"), message);
            assertTrue(message.contains("scripts/trace.lua:2:"), message);
            assertTrue(message.contains("scripts/trace.lua:3:"), message);
        }
    }

    @Test
    void theCountHookStopsAnEndlessLoop() {
        try (Lua lua = new Lua54()) {
            lua.openLibrary("debug");
            lua.run("debug.sethook(function() error('too long', 2) end, '', 1000)");
            lua.load(direct("local n = 0\nwhile true do\n  n = n + 1\nend\n"), "@scripts/loop.lua");
            LuaException error = assertThrows(LuaException.class, () -> lua.pCall(0, 0));
            assertTrue(error.getMessage().contains("too long"), error.getMessage());
            assertTrue(error.getMessage().startsWith("scripts/loop.lua:"), error.getMessage());
        }
    }

    @Test
    void anErrorOfAJavaFunctionIsALuaError() {
        try (Lua lua = new Lua54()) {
            lua.push((JFunction) state -> {
                throw new IllegalStateException("thrown");
            });
            lua.setGlobal("throws");
            lua.push((JFunction) state -> {
                state.push("returned");
                return -1;
            });
            lua.setGlobal("returns");
            lua.run("ok1, message1 = pcall(throws)\nok2, message2 = pcall(returns)\nafter = 1");
            lua.getGlobal("ok1");
            assertFalse(lua.toBoolean(-1));
            lua.getGlobal("message1");
            assertEquals("java.lang.IllegalStateException: thrown", lua.toString(-1));
            lua.getGlobal("ok2");
            assertFalse(lua.toBoolean(-1));
            lua.getGlobal("message2");
            assertEquals("returned", lua.toString(-1));
            // The script went on after both errors
            lua.getGlobal("after");
            assertEquals(1, lua.toInteger(-1));
            lua.setTop(0);

            // Not caught by the script: the exception of the Java function is the cause of the one of LuaJava
            lua.getGlobal("throws");
            LuaException error = assertThrows(LuaException.class, () -> lua.pCall(0, 0));
            assertTrue(error.getCause() instanceof IllegalStateException, String.valueOf(error.getCause()));
            // The exception is kept in a global until it is read: cleared by the read
            assertNull(lua.getJavaError());
        }
    }

    @Test
    void aReturnedErrorHasNoPosition() {
        try (Lua lua = new Lua54()) {
            lua.push((JFunction) state -> {
                state.push("refused");
                return -1;
            });
            lua.setGlobal("refuses");
            lua.load(direct("local a = 1\nrefuses()\n"), "@scripts/caller.lua");
            LuaException error = assertThrows(LuaException.class, () -> lua.pCall(0, 0));
            // The message is raised as is: the position of the caller is added by the Lua side of the service
            assertEquals("refused", error.getMessage());
        }
    }

    @Test
    void twoStatesRunOnTwoThreadsAtOnce() throws InterruptedException {
        int threads = 2;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger correct = new AtomicInteger();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread[] workers = new Thread[threads];
        for (int index = 0; index < threads; ++index) {
            int seed = index + 1;
            workers[index] = new Thread(() -> {
                try (Lua lua = new Lua54()) {
                    lua.run("function sum(seed) local s = 0 for i = 1, 200000 do s = s + i * seed end return s end");
                    ready.countDown();
                    if (!go.await(10, TimeUnit.SECONDS))
                        throw new IllegalStateException("never started");
                    for (int round = 0; round < 20; ++round) {
                        lua.getGlobal("sum");
                        lua.push((long) seed);
                        lua.pCall(1, 1);
                        if (lua.toInteger(-1) == 20000100000L * seed)
                            correct.incrementAndGet();
                        lua.pop(1);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Throwable e) {
                    failure.set(e);
                }
            }, "lua-probe-" + index);
            workers[index].start();
        }
        assertTrue(ready.await(10, TimeUnit.SECONDS));
        go.countDown();
        for (Thread worker : workers)
            worker.join(20_000);
        assertNull(failure.get());
        assertEquals(threads * 20, correct.get());
    }

    @Test
    void compiledCodeIsAcceptedByLuaJava() {
        try (Lua lua = new Lua54()) {
            lua.load(direct("return 42"), "@scripts/source.lua");
            ByteBuffer compiled = lua.dump();
            lua.pop(1);
            assertNotNull(compiled);
            // The signature of compiled Lua code: ESC then "Lua". The loader of the scripts refuses such a file
            // itself, since nothing here refuses it
            assertEquals(0x1B, compiled.get(compiled.position()));

            lua.load(compiled, "@scripts/compiled.lua");
            lua.pCall(0, 1);
            assertEquals(42, lua.toInteger(-1));
        }
    }

    @Test
    void aRoundTripOfNumbersAllocatesNothing() {
        try (Lua lua = new Lua54()) {
            LuaNatives natives = lua.getLuaNatives();
            long state = lua.getPointer();
            int registry = natives.getRegistryIndex();
            double[] sum = new double[1];
            lua.push((JFunction) called -> {
                // The state given is the wrapper of the main state: no coroutine here
                long pointer = called.getPointer();
                double value = natives.lua_tonumber(pointer, 1) + natives.lua_tointeger(pointer, 2);
                sum[0] += value;
                natives.lua_pushnumber(pointer, value);
                natives.lua_pushboolean(pointer, 1);
                return 2;
            });
            lua.setGlobal("add");
            lua.run("local add = add\nfunction round(a, b) local r, ok = add(a, b) return r * 2, ok end");
            lua.getGlobal("round");
            int reference = natives.luaL_ref(state, registry);

            Allocations.assertNoAllocationPerOperation(count -> {
                for (int index = 0; index < count; ++index) {
                    natives.luaJ_rawgeti(state, registry, reference);
                    natives.lua_pushnumber(state, 1.5);
                    natives.lua_pushinteger(state, index);
                    if (natives.lua_pcall(state, 2, 2, 0) != 0)
                        throw new IllegalStateException(lua.toString(-1));
                    sum[0] += natives.lua_tonumber(state, -2) + natives.lua_toboolean(state, -1);
                    natives.lua_settop(state, 0);
                }
            }, 5000);
            assertTrue(sum[0] > 0);
        }
    }
}
