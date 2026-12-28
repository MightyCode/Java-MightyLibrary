package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The module input of the engine: an action of the project by its full identifier, held after a simulated press,
// an unknown action refused at the line of the script, nothing allocated by a read, the held and idle times
class ScriptInputModuleTest {
    private static final InputAction JUMP = InputAction.of("game:jump");

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private final AtomicLong now = new AtomicLong();
    private final GameTime time = MainUtilsAccess.time().create(now::get, 1 / 60f);
    private InputManager manager;
    private LuaScriptService service;
    private IScriptRef helpers;

    @BeforeEach
    void setUp() {
        Logger.AddListener(listener);
        manager = TestInputs.Manager(TestInputs.Registry(JUMP));
        manager.init(new ActionInput[]{new ActionInput(JUMP, new IAction() {
            @Override
            public boolean getState(IInputSource inputs) {
                return false;
            }

            @Override
            public boolean actionPressed(IInputSource inputs) {
                return false;
            }

            @Override
            public boolean actionReleased(IInputSource inputs) {
                return false;
            }
        })});
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineScriptModules.Register(registry.scripting(), () -> manager, null, () -> null);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
        // The symbol of the action above 127: an Integer boxed by a read would not come from its cache
        for (int index = 0; index < 200; ++index)
            service.symbol("filler" + index);
        helpers = service.load("scripts/input.lua", String.join("\n",
                "return {",
                "  held = function() return input.held('game:jump') end,",
                "  pressed = function() return input.pressed('game:jump') end,",
                "  unknown = function() local held = input.held('game:fly') return held end,",
                "  second = function() return input.held('game:jump', 1) end,",
                "  secondPressed = function() return input.pressed('game:jump', 1) end,",
                "  secondReleased = function() return input.released('game:jump', 1) end,",
                "  noPlayer = function() return input.held('game:jump', nil) end,",
                "  bad = function() local held = input.held('jump') return held end,",
                "  loop = function(count) local held = 0 for _ = 1, count do if input.held('game:jump') then "
                        + "held = held + 1 end end return held end,",
                "  loopSecond = function(count) local held = 0 for _ = 1, count do if input.held('game:jump', 1) then "
                        + "held = held + 1 end end return held end,",
                "  negative = function() local held = input.held('game:jump', -1) return held end,",
                "  times = function() return input.heldTime('game:jump'), input.heldTime('game:jump', 1), "
                        + "input.idleTime() end,",
                "  texts = function() return input.text('game:jump'), input.text('game:jump', 1) end,",
                "  versions = function() return input.textsVersion(), input.textsVersion(1) end,",
                "  negativeVersion = function() local version = input.textsVersion(-1) return version end,",
                "  resetIdle = function() input.resetIdleTime() return true end,",
                "}").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        Logger.RemoveListener(listener);
    }

    private boolean bool(String helper) {
        IScriptCall call = helpers.function(helper).call();
        assertTrue(call.invoke(1), logs.toString());
        return call.bool(0);
    }

    private String failure(String helper) {
        logs.clear();
        IScriptFunction function = helpers.function(helper);
        assertFalse(function.invoke());
        List<String> errors = logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR)
                .map(LogEntry::message).collect(Collectors.toList());
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0);
    }

    @Test
    void anActionIsReadByItsFullIdentifier() {
        assertFalse(bool("held"));
        manager.simulatePress(JUMP, 2);
        manager.updateActionSimulation();
        assertTrue(bool("held"));
    }

    @Test
    void anUnknownActionIsRefusedAtTheLineOfTheScript() {
        String unknown = failure("unknown");
        assertTrue(unknown.contains("scripts/input.lua:4: input: unknown action game:fly"), unknown);
        String bad = failure("bad");
        assertTrue(bad.contains("scripts/input.lua:9: input:"), bad);
    }

    @Test
    void anActionIsReadForAPlayer() {
        manager.player(1).simulatePress(JUMP, 1);
        manager.updateActionSimulation();
        assertTrue(bool("second"));
        assertTrue(bool("secondPressed"));
        assertTrue(bool("noPlayer"), "nil: any device");
        manager.updateActionSimulation();
        assertFalse(bool("second"));
        assertTrue(bool("secondReleased"));

        manager.player(0).simulatePress(JUMP, 1);
        manager.updateActionSimulation();
        assertTrue(bool("held"));
        assertFalse(bool("second"));
    }

    // A tick of the time of the test, then of the inputs
    private void assertTimes(double held, double heldByPlayer1, double idle) {
        now.addAndGet(500_000_000);
        MainUtilsAccess.time().tick(time);
        manager.updateInputs();
        IScriptCall call = helpers.function("times").call();
        assertTrue(call.invoke(3), logs.toString());
        assertEquals(held, call.number(0));
        assertEquals(heldByPlayer1, call.number(1));
        assertEquals(idle, call.number(2));
    }

    @Test
    void theHeldAndIdleTimesAreRead() {
        manager.setPressClock(time.game(), time);
        assertTimes(0, 0, 0.5);
        manager.player(1).simulatePress(JUMP, 3);
        assertTimes(0, 0, 0);
        manager.player(0).simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        assertTimes(0.5, 0.5, 0);
        assertTimes(1, 1, 0);
        assertTimes(1.5, 0, 0);
        manager.player(0).simulateRelease(JUMP);
        assertTimes(0, 0, 0.5);
        assertTrue(bool("resetIdle"));
        assertTimes(0, 0, 0.5);
    }

    @Test
    void aNegativePlayerIsRefusedAtTheLineOfTheScript() {
        String negative = failure("negative");
        assertTrue(negative.contains("scripts/input.lua:12: input: a player is numbered from 0, not -1"), negative);
    }

    private long[] versions() {
        IScriptCall call = helpers.function("versions").call();
        assertTrue(call.invoke(2), logs.toString());
        return new long[]{call.integer(0), call.integer(1)};
    }

    // The keyboard is of player 0: the other one has no device, so no key to be told
    @Test
    void theTextOfAnActionIsRead() {
        long[] before = versions();
        manager.init(new ActionInput[]{new ActionInput(JUMP, Bindings.key(GLFW.GLFW_KEY_SPACE))});
        IScriptCall call = helpers.function("texts").call();
        assertTrue(call.invoke(2), logs.toString());
        assertEquals("Space", call.string(0));
        assertEquals("", call.string(1));

        long[] after = versions();
        assertNotEquals(before[0], after[0]);
        assertNotEquals(before[1], after[1]);
        assertArrayEquals(after, versions());
        String negative = failure("negativeVersion");
        assertTrue(negative.contains("a player is numbered from 0, not -1"), negative);
    }

    @Test
    void aReadOfAnActionAllocatesNothing() {
        manager.simulatePress(JUMP, 2);
        manager.player(1).simulatePress(JUMP, 2);
        manager.updateActionSimulation();
        assertTrue(service.symbol("game:jump") > 127);
        assertReadsAllocateNothing("loop");
        assertReadsAllocateNothing("loopSecond");
    }

    private void assertReadsAllocateNothing(String helper) {
        IScriptFunction loop = helpers.function(helper);
        long[] held = new long[2];
        Allocations.assertNoAllocationPerOperation(count -> {
            IScriptCall call = loop.call().arg(count);
            if (!call.invoke(1))
                throw new IllegalStateException("the call failed: " + logs);
            held[0] = call.integer(0);
            held[1] = count;
        }, 4000);
        assertEquals(held[1], held[0], "every read held");
    }
}
