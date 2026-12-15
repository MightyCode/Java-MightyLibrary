package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.InputAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The compact line of an action in the zone actions of Inputs2D, without GL: held, released, simulated
class Inputs2DTest {
    private static Inputs2D.Followed jump() {
        return new Inputs2D.Followed(InputAction.of("demo:jump"));
    }

    @Test
    void anActionNeverPressedIsUp() {
        Inputs2D.Followed jump = jump();
        jump.tick(1, false, false, false);

        assertEquals("  demo:jump  up  ↓0 ↑0  0.00", jump.line(0f, false));
    }

    @Test
    void anActionHeldCountsItsTicksAndKeepsTheTickOfItsPress() {
        Inputs2D.Followed jump = jump();
        jump.tick(118, true, false, true);
        jump.tick(119, false, false, true);
        jump.tick(120, false, false, true);

        assertEquals("> demo:jump  held 3  ↓1@118 ↑0  1.00", jump.line(1f, false));
    }

    @Test
    void anActionReleasedIsUpAndKeepsTheTickOfItsRelease() {
        Inputs2D.Followed jump = jump();
        jump.tick(10, true, false, true);
        jump.tick(11, false, true, false);
        jump.tick(20, true, false, true);
        jump.tick(21, false, true, false);
        jump.tick(22, false, false, false);

        assertEquals("  demo:jump  up  ↓2@20 ↑2@21  0.00", jump.line(0f, false));
    }

    @Test
    void aSimulatedActionSaysSo() {
        Inputs2D.Followed jump = jump();
        jump.tick(5, true, false, true);

        assertEquals("> demo:jump  held 1  ↓1@5 ↑0  0.50  sim", jump.line(0.5f, true));
    }
}
