package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Several steps in one tick (a high scale of the time of the game) play a press once: the scene spends the presses
// after each step, the held keys stay
class CratesInputTest {
    @Test
    void aStepSpendsThePressesAndKeepsTheHeldKeys() {
        CratesInput input = new CratesInput().setLeft(true).setDown(true)
                .setJump(true).setDropThrough(true).setCarry(true).setKnockback(true).setGrab(true);

        input.releasePresses();

        assertTrue(input.left);
        assertTrue(input.down);
        assertFalse(input.jump);
        assertFalse(input.dropThrough);
        assertFalse(input.carry);
        assertFalse(input.knockback);
        assertFalse(input.grab);
    }

    @Test
    void onlyPressesLeaveNothing() {
        CratesInput input = new CratesInput().setGrab(true).setJump(true);

        assertFalse(input.releasePresses().any());
    }
}
