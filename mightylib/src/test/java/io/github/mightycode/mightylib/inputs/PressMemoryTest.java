package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.main.utils.IClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The presses remembered for a few ticks (IInputManager.pressedWithin, consumePressed), from simulated presses;
// the ticks of the game of its clock (pause, freeze, slow motion)
class PressMemoryTest {
    // The registry is shared by the whole JVM : identifiers unique to this class
    private static final InputAction JUMP = InputAction.of("test_press_memory:jump");
    private static final InputAction ATTACK = InputAction.of("test_press_memory:attack");
    private static final InputAction NOT_BOUND = InputAction.of("test_press_memory:not_bound");
    private static final InputRegistry REGISTRY = TestInputs.Registry(JUMP, ATTACK, NOT_BOUND);

    private InputManager inputs;

    @BeforeEach
    void setUp() {
        inputs = new InputManager(null, null, null, REGISTRY);
        inputs.init(new ActionInput[]{
                new ActionInput(JUMP, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(ATTACK, new InputGamepadButton(Gamepad.BUTTON_WEST)),
        });
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            inputs.updateInputs();
    }

    // A press of one tick, at the tick that starts
    private void press(InputAction action) {
        inputs.simulatePress(action, 1);
        inputs.updateInputs();
    }

    @Test
    void rememberedDuringTheGivenTicks() {
        assertFalse(inputs.pressedWithin(JUMP, 10), "never pressed");
        press(JUMP);
        assertTrue(inputs.inputPressed(JUMP));
        assertTrue(inputs.pressedWithin(JUMP, 0), "0: this tick only");

        ticks(1);
        assertFalse(inputs.inputPressed(JUMP));
        assertFalse(inputs.pressedWithin(JUMP, 0));
        assertTrue(inputs.pressedWithin(JUMP, 1), "the tick before");
        ticks(4);
        assertTrue(inputs.pressedWithin(JUMP, 5));
        assertFalse(inputs.pressedWithin(JUMP, 4), "5 ticks ago");
        assertFalse(inputs.pressedWithin(ATTACK, 5), "each action its own presses");
    }

    @Test
    void aHeldActionIsRememberedFromItsPress() {
        inputs.simulatePress(JUMP, 10);
        ticks(4);
        assertTrue(inputs.getState(JUMP));
        assertFalse(inputs.pressedWithin(JUMP, 2), "pressed 3 ticks ago, held since");
        assertTrue(inputs.pressedWithin(JUMP, 3));
    }

    @Test
    void consumedOnce() {
        press(JUMP);
        ticks(2);
        assertFalse(inputs.consumePressed(JUMP, 1), "too old for this memory: kept");
        assertTrue(inputs.consumePressed(JUMP, 6));
        assertFalse(inputs.pressedWithin(JUMP, 6), "used");
        assertFalse(inputs.consumePressed(JUMP, 6));

        press(JUMP);
        assertTrue(inputs.consumePressed(JUMP, 0), "a new press");
        assertTrue(inputs.inputPressed(JUMP), "the press of this tick stays");
    }

    @Test
    void notRememberedWhileHidden() {
        inputs.setBlocked(true);
        press(JUMP);
        assertFalse(inputs.pressedWithin(JUMP, 3));
        inputs.setBlocked(false);
        assertFalse(inputs.pressedWithin(JUMP, 3), "pressed while blocked: not seen");

        // Released for a tick, pressed again
        ticks(1);
        press(JUMP);
        inputs.setBlocked(true);
        assertFalse(inputs.pressedWithin(JUMP, 3), "a blocked manager answers nothing");
        inputs.setBlocked(false);
        assertTrue(inputs.pressedWithin(JUMP, 3));
    }

    @Test
    void notRememberedWhenAFocusChangeHidesIt() {
        Object console = new Object();
        press(JUMP);
        inputs.focus().request(console);
        ticks(1);
        inputs.focus().release(console);
        assertFalse(inputs.inputPressed(JUMP), "the edges of the tick of a focus change are dropped");
        assertFalse(inputs.pressedWithin(JUMP, 3), "a press the focus change hid does not act once it is back");

        // A press of a tick before the change stays
        press(JUMP);
        ticks(1);
        inputs.focus().request(console);
        inputs.focus().release(console);
        assertTrue(inputs.pressedWithin(JUMP, 3));
    }

    @Test
    void forgottenWithTheSimulatedInputs() {
        press(JUMP);
        inputs.simulateReleaseAll();
        assertFalse(inputs.pressedWithin(JUMP, 3));
    }

    @Test
    void unboundActionAndNegativeTicks() {
        inputs.simulatePress(NOT_BOUND, 1);
        ticks(1);
        assertFalse(inputs.pressedWithin(NOT_BOUND, 3), "only the bound actions are remembered");
        assertThrows(IllegalArgumentException.class, () -> inputs.pressedWithin(JUMP, -1));
        assertThrows(IllegalArgumentException.class, () -> inputs.consumePressed(JUMP, -1));
    }

    // A clock set by the test: the delta of its last tick, paused or frozen
    private static final class TestClock implements IClock {
        float delta = 1 / 60f;
        boolean paused;
        boolean frozen;

        @Override public float delta() { return paused || frozen ? 0f : delta; }
        @Override public double now() { return 0; }
        @Override public float scale() { return 1f; }
        @Override public boolean isPaused() { return paused; }
        @Override public boolean isFrozen() { return frozen; }
    }

    @Test
    void aPauseOrAFreezeKeepsThePressAndAPressInAPauseIsNotKept() {
        TestClock game = new TestClock();
        TestClock real = new TestClock();
        inputs.setPressClock(game, real);
        press(JUMP);
        ticks(1);
        game.paused = true;
        ticks(30);
        game.paused = false;
        ticks(1);
        assertTrue(inputs.pressedWithin(JUMP, 2), "two ticks of the game since the press, the pause apart");
        assertFalse(inputs.pressedWithin(JUMP, 1));

        game.frozen = true;
        press(ATTACK);
        ticks(10);
        game.frozen = false;
        assertTrue(inputs.pressedWithin(ATTACK, 1), "pressed in a freeze (a hit): kept for its end");

        game.paused = true;
        press(JUMP);
        game.paused = false;
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 1), "the key of the pause menu: not kept for the return");
    }

    @Test
    void aSlowMotionMakesATickOfTheGameLastLonger() {
        TestClock game = new TestClock();
        TestClock real = new TestClock();
        game.delta = real.delta * 0.25f;
        inputs.setPressClock(game, real);
        press(JUMP);
        assertTrue(inputs.pressedWithin(JUMP, 0));
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 0), "0: the tick of the press only");
        ticks(3);
        assertTrue(inputs.pressedWithin(JUMP, 1), "four ticks at a quarter of the speed: one tick of the game");
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 1));

        game.delta = real.delta * 0.8f;
        press(ATTACK);
        ticks(5);
        assertTrue(inputs.pressedWithin(ATTACK, 4), "five ticks at 0.8: four of the game, the rounding apart");
        ticks(1);
        assertFalse(inputs.pressedWithin(ATTACK, 4));
    }
}
