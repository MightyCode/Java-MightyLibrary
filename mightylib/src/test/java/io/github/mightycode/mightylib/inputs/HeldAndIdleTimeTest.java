package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;

// How long an action is held (IInputs.heldTime) and since when no device acts (IInputManager.idleTime), in real seconds
class HeldAndIdleTimeTest {
    private static final InputAction START = InputAction.of("test_held_time:start");
    private static final InputAction FIRE = InputAction.of("test_held_time:fire");
    private static final InputAction NOT_BOUND = InputAction.of("test_held_time:not_bound");
    private static final InputAxis MOVE = InputAxis.of("test_held_time:move");
    private static final InputRegistry REGISTRY = TestInputs.Registry(START, FIRE, NOT_BOUND, MOVE);

    private static final float TICK = 0.125f;

    private final AtomicLong now = new AtomicLong();
    private final GameTime time = MainUtilsAccess.time().create(now::get, TICK);
    private GamepadManager gamepads;
    private FakeMouse mouse;
    private KeyboardManager keyboard;
    private InputManager inputs;

    @BeforeEach
    void setUp() {
        gamepads = new GamepadManager(new FakeGamepadSource());
        gamepads.init();
        mouse = new FakeMouse();
        keyboard = new KeyboardManager();
        inputs = new InputManager(keyboard, mouse, new InputPlayers(REGISTRY, gamepads), REGISTRY);
        bind();
        inputs.setPressClock(time.game(), time);
        // The first position of the cursor is not a movement
        ticks(1);
        inputs.resetIdleTime();
    }

    private void bind() {
        inputs.init(new ActionInput[]{
                new ActionInput(START, new InputGamepadButton(Gamepad.BUTTON_START)),
                new ActionInput(FIRE, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
        }, new AxisInput[]{new AxisInput(MOVE, new AxisGamepad(Gamepad.AXIS_LEFT_X))});
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            tick(TICK);
    }

    // As the engine: the time, the gamepads, then the inputs of the window
    private void tick(float realSeconds) {
        now.addAndGet(Math.round(realSeconds * 1e9));
        MainUtilsAccess.time().tick(time);
        gamepads.updateInputs(realSeconds, true);
        inputs.updateInputs();
    }

    private Gamepad gamepad() {
        Gamepad gamepad = gamepads.connectVirtual();
        ticks(1);
        return gamepad;
    }

    @Test
    void anActionCountsFromTheTickOfItsPress() {
        assertEquals(0, inputs.heldTime(START), "never held");
        inputs.simulatePress(START, 4);
        ticks(1);
        assertTrue(inputs.inputPressed(START));
        assertEquals(0, inputs.heldTime(START));
        ticks(3);
        assertEquals(3 * TICK, inputs.heldTime(START));
        assertEquals(0, inputs.heldTime(FIRE), "each action its own time");
        ticks(1);
        assertTrue(inputs.inputReleased(START));
        assertEquals(0, inputs.heldTime(START));

        inputs.simulatePress(START, 2);
        ticks(2);
        assertEquals(TICK, inputs.heldTime(START), "from 0 again");
    }

    @Test
    void theHeldTimeIsRealWhateverTheGame() {
        inputs.simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(1);
        time.game().pause();
        ticks(2);
        assertEquals(2 * TICK, inputs.heldTime(START), "in a pause");
        time.game().resume();
        time.game().setScale(0.25f);
        ticks(2);
        assertEquals(4 * TICK, inputs.heldTime(START), "in a slow motion");
        // Longer than the game moves in one tick
        tick(2);
        assertEquals(4 * TICK + 2, inputs.heldTime(START), "a long tick is not capped");
    }

    @Test
    void anActionPressedInAPauseIsCounted() {
        time.game().pause();
        inputs.simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(3);
        assertFalse(inputs.pressedWithin(START, 10), "the press itself is not kept");
        assertEquals(2 * TICK, inputs.heldTime(START));
    }

    @Test
    void aHiddenActionStartsAgainFromZero() {
        inputs.simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(3);
        Object console = new Object();
        inputs.focus().request(console);
        assertEquals(0, inputs.heldTime(START), "at once");
        ticks(2);
        inputs.focus().release(console);
        ticks(1);
        assertEquals(0, inputs.heldTime(START));
        ticks(1);
        assertEquals(TICK, inputs.heldTime(START));

        inputs.setBlocked(true);
        assertEquals(0, inputs.heldTime(START));
        ticks(1);
        inputs.setBlocked(false);
        ticks(2);
        assertEquals(TICK, inputs.heldTime(START));
    }

    @Test
    void newBindingsForgetTheTimeOfTheFormerOnes() {
        inputs.simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(3);
        bind();
        assertEquals(0, inputs.heldTime(START));
        ticks(2);
        assertEquals(TICK, inputs.heldTime(START));
    }

    @Test
    void anActionNotBoundIsNotHeldAndNotDeclaredIsRefused() {
        inputs.simulatePress(NOT_BOUND, Simulation.UNTIL_RELEASE);
        ticks(3);
        assertEquals(0, inputs.heldTime(NOT_BOUND));
        InputAction unknown = InputAction.of("test_held_time:unknown");
        assertThrows(IllegalStateException.class, () -> inputs.heldTime(unknown));
    }

    @Test
    void eachPlayerHasTheirOwnTime() {
        inputs.player(0);
        inputs.player(1).simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(2);
        inputs.player(0).simulatePress(START, Simulation.UNTIL_RELEASE);
        ticks(2);
        assertEquals(TICK, inputs.player(0).heldTime(START));
        assertEquals(3 * TICK, inputs.player(1).heldTime(START));
        inputs.player(1).simulateRelease(START);
        ticks(1);
        assertEquals(0, inputs.player(1).heldTime(START));
        assertEquals(4 * TICK, inputs.heldTime(START), "without player: held since the first one");
    }

    @Test
    void theIdleTimeRunsUntilAnInputInAPauseToo() {
        assertEquals(0, inputs.idleTime());
        ticks(2);
        time.game().pause();
        ticks(2);
        assertEquals(4 * TICK, inputs.idleTime());
        inputs.resetIdleTime();
        assertEquals(0, inputs.idleTime());
        ticks(1);
        assertEquals(TICK, inputs.idleTime());
    }

    // The input is there at the next tick, then nothing more
    private void assertInput(String name, Runnable input) {
        ticks(2);
        assertNotEquals(0, inputs.idleTime(), "before: " + name);
        input.run();
        ticks(1);
        assertEquals(0, inputs.idleTime(), name);
        ticks(2);
        assertEquals(2 * TICK, inputs.idleTime(), "after: " + name);
    }

    @Test
    void everyDeviceIsAnInput() {
        assertInput("key", () -> keyboard.simulateKey(GLFW_KEY_A, 1));
        assertInput("text", () -> keyboard.simulateText("a"));
        assertInput("cursor", () -> mouse.x += 1);
        assertInput("simulated cursor", () -> mouse.simulateMove(5, 5));
        assertInput("simulated mouse button", () -> mouse.simulateButton(1, 1));
        assertInput("wheel", () -> mouse.addRealScroll(0, -1));

        Gamepad gamepad = gamepad();
        assertInput("gamepad button", () -> gamepad.simulateButton(Gamepad.BUTTON_NORTH, 1));
        assertInput("stick", () -> gamepad.simulateAxis(Gamepad.AXIS_RIGHT_Y, -0.5f, 1));
        assertInput("trigger", () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_TRIGGER, 0.5f, 1));
        assertInput("touchpad", () -> gamepad.simulateTouch(0, 1, 0.5f, 0.5f, 1));

        assertInput("action", () -> inputs.simulatePress(FIRE, 1));
        assertInput("action of a player", () -> inputs.player(3).simulatePress(FIRE, 1));
        assertInput("axis", () -> inputs.simulateAxis(MOVE, 0.1f, 1));
    }

    @Test
    void aHeldButtonIsAnInputAtEachTick() {
        mouse.left = true;
        ticks(5);
        assertEquals(0, inputs.idleTime());
        mouse.left = false;
        ticks(1);
        assertEquals(TICK, inputs.idleTime());
    }

    @Test
    void whatNobodyDoesIsNotAnInput() {
        Gamepad gamepad = gamepad();
        inputs.resetIdleTime();
        gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, 0.15f, Simulation.UNTIL_RELEASE);
        gamepad.setSensorsEnabled(true);
        gamepad.simulateGyro(1, 1, 1, 3);
        inputs.simulateAxis(MOVE, 0, Simulation.UNTIL_RELEASE);
        ticks(3);
        assertEquals(3 * TICK, inputs.idleTime(), "a stick in its dead zone, a pad that moves, an axis at 0");
    }

    @Test
    void theFocusCountsAndABlockedManagerKeepsItsTime() {
        ticks(2);
        inputs.focus().request(new Object());
        keyboard.simulateText("hello");
        ticks(1);
        assertEquals(0, inputs.idleTime(), "typed in the console");
        ticks(2);
        inputs.setBlocked(true);
        ticks(3);
        assertEquals(2 * TICK, inputs.idleTime());
        inputs.setBlocked(false);
        // The cursor, nowhere while blocked, did not move
        ticks(1);
        assertEquals(3 * TICK, inputs.idleTime());
    }

    @Test
    void releasingEverythingResetsTheIdleTime() {
        ticks(3);
        inputs.simulateReleaseAll();
        assertEquals(0, inputs.idleTime());
    }

    @Test
    void withoutDeviceTheSimulationIsTheOnlyInput() {
        InputManager headless = TestInputs.Manager(REGISTRY);
        headless.setPressClock(time.game(), time);
        headless.updateInputs();
        headless.updateInputs();
        assertEquals(2 * time.realDeltaTime(), headless.idleTime());
        headless.simulatePress(FIRE, 1);
        headless.updateInputs();
        assertEquals(0, headless.idleTime());
    }
}
