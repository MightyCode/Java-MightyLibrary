package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

// The screens open over a scene: the one on top reads the inputs of the window, the others and the scene see nothing
class InputLayersTest {
    private static final InputAction JUMP = InputAction.of("test_input_layers:jump");
    private static final InputAction ENGINE = EngineActions.TOGGLE_CONSOLE;
    private static final InputAxis MOVE = InputAxis.of("test_input_layers:move");
    private static final InputRegistry REGISTRY = TestInputs.Registry(JUMP, ENGINE, MOVE);

    private static final float TICK = 0.125f;
    private static final Object SCENE = null;

    private final Object screen = new Object();
    private final AtomicLong now = new AtomicLong();
    private final GameTime time = MainUtilsAccess.time().create(now::get, TICK);
    private FakeMouse mouse;
    private KeyboardManager keyboard;
    private InputManager inputs;

    @BeforeEach
    void setUp() {
        mouse = new FakeMouse();
        keyboard = new KeyboardManager();
        inputs = new InputManager(keyboard, mouse, new InputPlayers(REGISTRY, TestInputs.Gamepads()), REGISTRY);
        inputs.init(new ActionInput[]{
                new ActionInput(JUMP, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(ENGINE, new InputGamepadButton(Gamepad.BUTTON_BACK)),
        }, new AxisInput[]{new AxisInput(MOVE, new AxisGamepad(Gamepad.AXIS_LEFT_X))});
        inputs.setPressClock(time.game(), time);
        tick();
    }

    private void tick() {
        now.addAndGet(Math.round(TICK * 1e9));
        MainUtilsAccess.time().tick(time);
        inputs.updateInputs();
    }

    private void open(Object layer) {
        InputsAccess.layers().setTop(inputs, layer);
    }

    // What the code of a layer reads
    private boolean as(Object layer, BooleanSupplier reading) {
        Object previous = InputsAccess.layers().setReader(inputs, layer);
        try {
            return reading.getAsBoolean();
        } finally {
            InputsAccess.layers().setReader(inputs, previous);
        }
    }

    private float heldBy(Object layer) {
        float[] seconds = new float[1];
        as(layer, () -> {
            seconds[0] = inputs.heldTime(JUMP);
            return true;
        });
        return seconds[0];
    }

    @Test
    void onlyTheScreenOnTopSeesTheActionsAndTheAxes() {
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        inputs.simulateAxis(MOVE, 0.5f, Simulation.UNTIL_RELEASE);
        open(screen);
        tick();

        assertFalse(inputs.getState(JUMP));
        assertFalse(inputs.inputPressed(JUMP));
        assertEquals(0, inputs.getValue(JUMP));
        assertEquals(0, inputs.getAxis(MOVE));
        assertTrue(as(screen, () -> inputs.getState(JUMP) && inputs.inputPressed(JUMP)));
        assertTrue(as(screen, () -> inputs.getAxis(MOVE) == 0.5f));

        // A second screen over it: the first one is covered, whatever is open below
        Object above = new Object();
        open(above);
        tick();
        assertFalse(as(screen, () -> inputs.getState(JUMP)));
        assertTrue(as(above, () -> inputs.getState(JUMP)));
    }

    @Test
    void theKeysAndTheMouseAreHiddenFromTheScene() {
        open(screen);
        keyboard.simulateKey(GLFW_KEY_A, 2);
        keyboard.simulateText("a");
        mouse.left = true;
        mouse.simulateScroll(0, 1);
        tick();

        assertFalse(keyboard.getKeyState(GLFW_KEY_A));
        assertFalse(keyboard.keyPressed(GLFW_KEY_A));
        assertEquals("", keyboard.getTypedText());
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.isInView());
        assertTrue(mouse.posX() < 0);
        assertEquals(0, mouse.getMouseScroll().y);

        assertTrue(as(screen, () -> keyboard.keyPressed(GLFW_KEY_A) && keyboard.getTypedText().equals("a")));
        assertTrue(as(screen, () -> mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT) && mouse.isInView()));
        assertTrue(as(screen, () -> mouse.posX() == 50 && mouse.getMouseScroll().y == 1));
        // The reading of the screen is over
        assertFalse(keyboard.getKeyState(GLFW_KEY_A));
    }

    @Test
    void theEngineActionsAreSeenByAll() {
        inputs.simulatePress(ENGINE, 1);
        open(screen);
        tick();
        assertTrue(inputs.inputPressed(ENGINE));
        assertTrue(as(screen, () -> inputs.inputPressed(ENGINE)));
        // Read for an engine action, the devices are hidden again afterwards
        assertTrue(mouse.isCaptured());
        assertTrue(keyboard.isCaptured());
    }

    @Test
    void theFocusComesBeforeTheScreen() {
        open(screen);
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        tick();
        inputs.focus().request("console");
        assertFalse(as(screen, () -> inputs.getState(JUMP)));
        assertTrue(as(screen, () -> InputsAccess.layers().isReaderOnTop(inputs)));
        assertFalse(InputsAccess.layers().isReaderOnTop(inputs));
        assertFalse(inputs.getState(JUMP));

        inputs.focus().release("console");
        assertTrue(as(screen, () -> inputs.getState(JUMP)));
        assertFalse(inputs.getState(JUMP));
    }

    @Test
    void thePressThatOpensOrClosesIsNotSeenByTheNextOne() {
        inputs.simulatePress(JUMP, 1);
        tick();
        assertTrue(inputs.inputPressed(JUMP));
        open(screen);
        assertFalse(as(screen, () -> inputs.inputPressed(JUMP)));

        tick();
        inputs.simulatePress(JUMP, 2);
        mouse.left = true;
        tick();
        assertTrue(as(screen, () -> inputs.inputPressed(JUMP)));
        open(SCENE);
        assertFalse(inputs.inputPressed(JUMP));
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));

        // Still held: read held, never pressed again
        tick();
        assertTrue(inputs.getState(JUMP));
        assertFalse(inputs.inputPressed(JUMP));
        assertTrue(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
    }

    @Test
    void thePressesAreForgottenBothWays() {
        inputs.simulatePress(JUMP, 1);
        tick();
        tick();
        assertTrue(inputs.pressedWithin(JUMP, 5));
        open(screen);
        assertFalse(as(screen, () -> inputs.pressedWithin(JUMP, 5)));

        inputs.simulatePress(JUMP, 1);
        tick();
        tick();
        assertFalse(inputs.pressedWithin(JUMP, 5), "hidden from the scene");
        assertTrue(as(screen, () -> inputs.pressedWithin(JUMP, 5)), "remembered for the screen");
        open(SCENE);
        assertFalse(inputs.pressedWithin(JUMP, 5), "Space on Resume is not a jump");
        tick();
        assertFalse(inputs.pressedWithin(JUMP, 5));
    }

    @Test
    void theTimesHeldStartAgain() {
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        tick();
        tick();
        tick();
        assertEquals(2 * TICK, inputs.heldTime(JUMP));

        open(screen);
        assertEquals(0, heldBy(screen));
        tick();
        tick();
        assertEquals(0, inputs.heldTime(JUMP));
        assertEquals(TICK, heldBy(screen));

        open(SCENE);
        assertEquals(0, inputs.heldTime(JUMP));
        tick();
        tick();
        assertEquals(TICK, inputs.heldTime(JUMP));
    }

    @Test
    void theInputsOfAPlayerFollowTheSameRule() {
        IPlayerInputs player = inputs.player(1);
        player.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        tick();
        assertTrue(player.pressedWithin(JUMP, 5));

        open(screen);
        assertFalse(player.getState(JUMP));
        assertTrue(as(screen, () -> player.getState(JUMP)));
        assertFalse(as(screen, () -> player.inputPressed(JUMP) || player.pressedWithin(JUMP, 5)));
        open(SCENE);
        assertTrue(player.getState(JUMP));
        assertFalse(player.pressedWithin(JUMP, 5));
    }

    @Test
    void theSameTopChangesNothing() {
        inputs.simulatePress(JUMP, 1);
        open(screen);
        tick();
        open(screen);
        assertTrue(as(screen, () -> inputs.inputPressed(JUMP) && inputs.pressedWithin(JUMP, 0)));
    }

    // Under a window that waits for a modal one, nobody reads
    @Test
    void theBlockingHidesTheInputsFromTheScreenToo() {
        open(screen);
        inputs.simulatePress(JUMP, Simulation.UNTIL_RELEASE);
        inputs.setBlocked(true);
        tick();
        assertFalse(as(screen, () -> inputs.getState(JUMP)));
    }

    // A field typed in, unlike the console
    @Test
    void theFocusOfALayerEndsWithIt() {
        Object field = new Object(), console = new Object();
        inputs.focus().request(field);
        InputsAccess.layers().endFocusWithLayer(inputs, field);
        inputs.focus().request(console);
        open(screen);
        assertFalse(inputs.focus().isRequested(field));
        assertTrue(inputs.focus().isCurrent(console));

        inputs.focus().release(console);
        inputs.focus().request(field);
        InputsAccess.layers().endFocusWithLayer(inputs, field);
        open(SCENE);
        assertFalse(inputs.focus().isHeld());
    }
}
