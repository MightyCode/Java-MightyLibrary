package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// The presses remembered for a few ticks (IInputManager.pressedWithin, consumePressed), from simulated presses;
// the ticks of the game of its clock (pause, freeze, slow motion, long tick capped)
class PressMemoryTest {
    // The registry is shared by the whole JVM : identifiers unique to this class
    private static final InputAction JUMP = InputAction.of("test_press_memory:jump");
    private static final InputAction ATTACK = InputAction.of("test_press_memory:attack");
    private static final InputAction NOT_BOUND = InputAction.of("test_press_memory:not_bound");
    private static final InputRegistry REGISTRY = TestInputs.Registry(JUMP, ATTACK, NOT_BOUND);

    private static final float TICK = 1 / 60f;

    private InputManager inputs;
    // A time of the engine moved by the test, one tick at each updateInputs (read once given to setPressClock)
    private final AtomicLong now = new AtomicLong();
    private final GameTime time = MainUtilsAccess.time().create(now::get, TICK);

    @BeforeEach
    void setUp() {
        inputs = TestInputs.Manager(REGISTRY);
        inputs.init(new ActionInput[]{
                new ActionInput(JUMP, new InputGamepadButton(Gamepad.BUTTON_SOUTH)),
                new ActionInput(ATTACK, new InputGamepadButton(Gamepad.BUTTON_WEST)),
        });
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            tick(TICK);
    }

    // A tick of the time, then of the inputs
    private void tick(float realSeconds) {
        now.addAndGet(Math.round(realSeconds * 1e9));
        MainUtilsAccess.time().tick(time);
        inputs.updateInputs();
    }

    // A press of one tick, at the tick that starts
    private void press(InputAction action) {
        inputs.simulatePress(action, 1);
        tick(TICK);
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

    @Test
    void aPauseOrAFreezeKeepsThePressAndAPressInAPauseIsNotKept() {
        Clock game = time.game();
        inputs.setPressClock(game, time);
        press(JUMP);
        ticks(1);
        game.pause();
        ticks(30);
        game.resume();
        ticks(1);
        assertTrue(inputs.pressedWithin(JUMP, 2), "two ticks of the game since the press, the pause apart");
        assertFalse(inputs.pressedWithin(JUMP, 1));

        game.freeze(1f);
        press(ATTACK);
        ticks(10);
        game.unfreeze();
        assertTrue(inputs.pressedWithin(ATTACK, 1), "pressed in a freeze (a hit): kept for its end");

        game.pause();
        press(JUMP);
        game.resume();
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 1), "the key of the pause menu: not kept for the return");
    }

    // A tick a step of the pause moves is seen by the game: its press is kept, the others of the pause are not
    @Test
    void aPressAtAStepOfThePauseIsKept() {
        Clock game = time.game();
        inputs.setPressClock(game, time);
        game.pause();
        ticks(1);
        game.step(1);
        press(JUMP);
        assertTrue(game.isPaused(), "the clock stays paused during its steps");
        assertTrue(inputs.pressedWithin(JUMP, 0), "pressed at the tick of the step");
        assertTrue(inputs.consumePressed(JUMP, 0));

        press(ATTACK);
        assertFalse(inputs.pressedWithin(ATTACK, 1), "pressed between two steps: not kept");
        game.step(2);
        ticks(1);
        press(JUMP);
        ticks(5);
        game.resume();
        ticks(1);
        assertTrue(inputs.pressedWithin(JUMP, 1), "the ticks of the pause after the step do not age the press");
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 1));
    }

    @Test
    void aSlowMotionMakesATickOfTheGameLastLonger() {
        Clock game = time.game();
        game.setScale(0.25f);
        inputs.setPressClock(game, time);
        press(JUMP);
        assertTrue(inputs.pressedWithin(JUMP, 0));
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 0), "0: the tick of the press only");
        ticks(3);
        assertTrue(inputs.pressedWithin(JUMP, 1), "four ticks at a quarter of the speed: one tick of the game");
        ticks(1);
        assertFalse(inputs.pressedWithin(JUMP, 1));

        game.setScale(0.8f);
        press(ATTACK);
        ticks(5);
        assertTrue(inputs.pressedWithin(ATTACK, 4), "five ticks at 0.8: four of the game, the rounding apart");
        ticks(1);
        assertFalse(inputs.pressedWithin(ATTACK, 4));
    }

    @Test
    void aLongTickCappedCountsOneTickOfTheGame() {
        inputs.setPressClock(time.game(), time);
        press(JUMP);
        for (int i = 0; i < 5; ++i)
            tick(2f);
        assertTrue(inputs.pressedWithin(JUMP, 5), "five hiccups of 2 s, the game capped: five ticks of the game");
        tick(2f);
        assertFalse(inputs.pressedWithin(JUMP, 5));
    }

    // Each player and the readings without player remember apart: a press consumed by one serves the others
    @Test
    void aPlayerConsumesItsPressOnly() {
        IPlayerInputs first = inputs.player(0);
        IPlayerInputs second = inputs.player(1);
        first.simulatePress(JUMP, 1);
        second.simulatePress(JUMP, 1);
        ticks(3);

        assertTrue(first.consumePressed(JUMP, 5));
        assertFalse(first.pressedWithin(JUMP, 5));
        assertTrue(second.pressedWithin(JUMP, 5));
        assertTrue(inputs.pressedWithin(JUMP, 5));

        assertTrue(inputs.consumePressed(JUMP, 5));
        assertTrue(second.consumePressed(JUMP, 5));
        assertFalse(second.consumePressed(JUMP, 5));
        assertThrows(IllegalArgumentException.class, () -> second.pressedWithin(JUMP, -1));
    }

    @Test
    void aPlayerIsRememberedFromItsFirstCall() {
        press(JUMP);
        assertTrue(inputs.pressedWithin(JUMP, 5));
        // Player 0 is asked by the simulation above, player 2 now
        assertTrue(inputs.player(0).pressedWithin(JUMP, 5));
        IPlayerInputs third = inputs.player(2);
        third.simulatePress(ATTACK, 1);
        ticks(1);
        assertFalse(third.pressedWithin(JUMP, 5));
        assertTrue(third.pressedWithin(ATTACK, 5));
    }

    // The clock of the presses is that of every player: a pause and a slow motion weigh the same
    @Test
    void thePlayersFollowTheClockOfThePresses() {
        Clock game = time.game();
        inputs.setPressClock(game, time);
        IPlayerInputs second = inputs.player(1);
        second.simulatePress(JUMP, 1);
        ticks(1);
        game.pause();
        ticks(20);
        second.simulatePress(ATTACK, 1);
        ticks(1);
        assertTrue(second.inputPressed(ATTACK));
        game.resume();
        ticks(1);
        assertTrue(second.pressedWithin(JUMP, 1), "the pause does not count");
        assertFalse(second.pressedWithin(ATTACK, 5), "pressed in the pause: not kept");

        game.setScale(0.25f);
        ticks(4);
        assertTrue(second.pressedWithin(JUMP, 2), "four ticks at a quarter of the speed: one tick of the game");
        ticks(1);
        assertFalse(second.pressedWithin(JUMP, 2));
    }
}
