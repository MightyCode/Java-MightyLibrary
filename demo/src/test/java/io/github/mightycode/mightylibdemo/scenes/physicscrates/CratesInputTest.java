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

    // Pressed at a tick of a slow motion without step: kept for the step of a later one, unlike a held key
    @Test
    void aPressWaitsForTheNextStep() {
        CratesInput input = new CratesInput().setLeft(true).setJump(true);

        input.setLeft(false).setJump(false);

        assertFalse(input.left);
        assertTrue(input.jump);
        assertFalse(input.releasePresses().any());
    }

    @Test
    void onlyPressesLeaveNothing() {
        CratesInput input = new CratesInput().setGrab(true).setJump(true);

        assertFalse(input.releasePresses().any());
    }
}
