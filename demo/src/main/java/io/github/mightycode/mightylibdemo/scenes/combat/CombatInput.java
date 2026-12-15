package io.github.mightycode.mightylibdemo.scenes.combat;

/** The commands of the player of Combat2D for one step: held (run) and pressed at this step (jump, strike). */
public final class CombatInput {
    /** No strike, or the direction of the strike. */
    public static final int NONE = 0, UP = 1, LEFT = 2, DOWN = 3, RIGHT = 4;

    public boolean left;
    public boolean right;
    public boolean jump;
    public int strike;

    public void clear() {
        left = false;
        right = false;
        jump = false;
        strike = NONE;
    }

    public void copy(CombatInput other) {
        left = other.left;
        right = other.right;
        jump = other.jump;
        strike = other.strike;
    }

    /** True when nothing is held nor pressed. */
    public boolean isEmpty() {
        return !left && !right && !jump && strike == NONE;
    }
}
