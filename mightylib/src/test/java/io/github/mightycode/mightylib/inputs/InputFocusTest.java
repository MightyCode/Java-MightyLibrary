package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// While an owner holds the focus, the game sees no action but those of the engine (no keyboard nor mouse here)
class InputFocusTest {
    private static final InputAction GAME = InputAction.of("test_input_focus:game_action");
    private static final InputAction ENGINE = EngineActions.TOGGLE_CONSOLE;
    private static final InputRegistry REGISTRY = TestInputs.Registry(GAME, ENGINE, MenuActions.UP);

    private FakeGamepadSource source;
    private GamepadManager gamepads;
    private InputManager inputManager;
    private InputFocus focus;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        gamepads = new GamepadManager(source);
        gamepads.init();
        source.plug(0, true);
        gamepads.updateInputs();

        inputManager = TestInputs.Manager(null, gamepads, REGISTRY);
        inputManager.init(new ActionInput[]{
                new ActionInput(GAME, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(ENGINE, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(MenuActions.UP, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
        });
        focus = inputManager.focus();

        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        gamepads.updateInputs();
    }

    // The tick after: the button is held, nothing is pressed anymore
    private void nextTick() {
        gamepads.updateInputs();
        inputManager.updateActionSimulation();
        inputManager.resetDroppedEdges();
    }

    @Test
    void sceneHoldsTheFocusByDefault() {
        assertNull(focus.current());
        assertFalse(focus.isHeld());
        assertTrue(inputManager.getState(GAME));
    }

    @Test
    void holdingTheFocusHidesGameActionsButNotEngineOnes() {
        focus.request("owner");
        assertTrue(focus.isHeld());
        assertFalse(inputManager.getState(GAME));
        assertEquals(0, inputManager.getValue(GAME));
        assertFalse(inputManager.inputPressed(GAME));
        assertTrue(inputManager.getState(ENGINE));
        assertEquals(1, inputManager.getValue(ENGINE));

        focus.release("owner");
        assertTrue(inputManager.getState(GAME));
    }

    // They are of the namespace of the engine, but for the menus of the game
    @Test
    void theActionsOfTheMenusAreHiddenAsThoseOfTheGame() {
        assertTrue(inputManager.getState(MenuActions.UP));
        focus.request("owner");
        assertFalse(inputManager.getState(MenuActions.UP));
        assertFalse(inputManager.inputPressed(MenuActions.UP));

        focus.release("owner");
        assertTrue(inputManager.getState(MenuActions.UP));
        inputManager.setBlocked(true);
        assertFalse(inputManager.getState(MenuActions.UP));
    }

    @Test
    void stackKeepsTheOrder() {
        Object a = new Object();
        Object b = new Object();
        focus.request(a);
        focus.request(b);
        assertTrue(focus.isCurrent(b));
        assertFalse(focus.isCurrent(a));
        assertTrue(focus.isRequested(a));

        // The top gives the focus back to the one below
        focus.release(b);
        assertTrue(focus.isCurrent(a));
        assertTrue(focus.isHeld());

        focus.release(a);
        assertNull(focus.current());
        assertFalse(focus.isHeld());
    }

    @Test
    void requestingAgainMovesTheOwnerUp() {
        Object a = new Object();
        Object b = new Object();
        focus.request(a);
        focus.request(b);
        focus.request(a);
        assertTrue(focus.isCurrent(a));

        focus.release(a);
        assertTrue(focus.isCurrent(b));
    }

    @Test
    void releasingInTheMiddleKeepsTheTop() {
        Object a = new Object();
        Object b = new Object();
        focus.request(a);
        focus.request(b);

        focus.release(a);
        assertTrue(focus.isCurrent(b));
        assertFalse(focus.isRequested(a));

        // Releasing an owner that is not there changes nothing
        focus.release(a);
        assertTrue(focus.isCurrent(b));
    }

    @Test
    void ownerCanNotBeNull() {
        assertThrows(IllegalArgumentException.class, () -> focus.request(null));
        assertFalse(focus.isCurrent(null));
    }

    @Test
    void releasedFocusIsBackToTheSceneEvenIfItWasRequestedTwice() {
        focus.request("owner");
        focus.request("owner");
        focus.release("owner");
        assertFalse(focus.isHeld());
    }

    @Test
    void pressOfTheTickIsNotPassedToTheNextHolder() {
        // The button was just pressed: the owner that gives the focus back in this tick is the one who saw it
        assertTrue(inputManager.inputPressed(GAME));
        focus.request("owner");
        focus.release("owner");
        assertFalse(inputManager.inputPressed(GAME));
        assertTrue(inputManager.getState(GAME));

        nextTick();
        assertFalse(inputManager.inputPressed(GAME));
        assertTrue(inputManager.getState(GAME));
    }

    @Test
    void engineActionsLoseTheirPressOfTheTickToo() {
        focus.request("owner");
        assertFalse(inputManager.inputPressed(ENGINE));
    }

    @Test
    void newPressAfterTheChangeIsSeen() {
        focus.request("owner");
        focus.release("owner");
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        nextTick();
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = true;
        nextTick();

        assertTrue(inputManager.inputPressed(GAME));
    }

    @Test
    void releaseOfTheTickIsDroppedToo() {
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        nextTick();
        assertTrue(inputManager.inputReleased(GAME));

        focus.request("owner");
        focus.release("owner");
        assertFalse(inputManager.inputReleased(GAME));
    }

    @Test
    void simulatedGameActionsAreHiddenWhileTheFocusIsHeld() {
        source.buttons.get(0)[Gamepad.BUTTON_SOUTH] = false;
        gamepads.updateInputs();
        inputManager.simulatePress(GAME, 2);
        inputManager.updateActionSimulation();

        focus.request("owner");
        assertFalse(inputManager.getState(GAME));
        focus.release("owner");
        assertTrue(inputManager.getState(GAME));
    }

    // A tick in which the button of the mouse goes down, the focus being held since the tick before
    private void mouseWithFocusHeld(InputManager manager) {
        FakeMouse mouse = (FakeMouse) manager.getMouseManager();
        mouse.updateInputs();
        manager.focus().request("owner");
        mouse.updateInputs();
        manager.resetDroppedEdges();
        mouse.left = true;
        mouse.updateInputs();
    }

    @Test
    void clickElsewhereGivesTheFocusBackWithoutLosingThePress() {
        FakeMouse mouse = new FakeMouse();
        InputManager manager = TestInputs.Manager(mouse, gamepads, REGISTRY);
        mouseWithFocusHeld(manager);
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT));

        manager.focus().releaseForClick("owner");
        assertFalse(manager.focus().isHeld());
        assertTrue(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
    }

    @Test
    void otherReleasesLoseThePress() {
        FakeMouse mouse = new FakeMouse();
        InputManager manager = TestInputs.Manager(mouse, gamepads, REGISTRY);
        mouseWithFocusHeld(manager);

        manager.focus().release("owner");
        assertFalse(mouse.buttonPressed(GLFW_MOUSE_BUTTON_LEFT));
        assertTrue(mouse.getButton(GLFW_MOUSE_BUTTON_LEFT));
    }

    @Test
    void blockingHidesEngineActionsToo() {
        inputManager.setBlocked(true);
        assertFalse(inputManager.getState(ENGINE));
        assertFalse(inputManager.getState(GAME));
    }
}
