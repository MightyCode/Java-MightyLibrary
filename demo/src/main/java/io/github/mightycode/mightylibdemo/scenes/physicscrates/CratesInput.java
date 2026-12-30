package io.github.mightycode.mightylibdemo.scenes.physicscrates;

/**
 * The commands of the player for one tick of a {@link CratesLevel}, without any key: the scene writes them from the
 * keyboard, the {@link CratesScript} from its list. Held commands are true while held, the others only at the tick they
 * are pressed.
 */
public final class CratesInput {
    // Held
    boolean left;
    boolean right;
    boolean up;
    boolean down;
    // Pressed since the last step
    boolean jump;
    boolean dropThrough;
    boolean carry;
    boolean knockback;
    boolean grab;

    /** Nothing held nor pressed. */
    public CratesInput clear() {
        left = right = up = down = false;
        jump = dropThrough = carry = knockback = grab = false;
        return this;
    }

    /** The presses are spent (a step played them), the held keys stay: the next step holds only. */
    public CratesInput releasePresses() {
        jump = dropThrough = carry = knockback = grab = false;
        return this;
    }

    public CratesInput setLeft(boolean held) { left = held; return this; }
    public CratesInput setRight(boolean held) { right = held; return this; }
    public CratesInput setUp(boolean held) { up = held; return this; }
    public CratesInput setDown(boolean held) { down = held; return this; }
    // A press stays until a step plays it: a slow motion has ticks without step
    public CratesInput setJump(boolean pressed) { jump |= pressed; return this; }
    public CratesInput setDropThrough(boolean pressed) { dropThrough |= pressed; return this; }
    public CratesInput setCarry(boolean pressed) { carry |= pressed; return this; }
    public CratesInput setKnockback(boolean pressed) { knockback |= pressed; return this; }
    public CratesInput setGrab(boolean pressed) { grab |= pressed; return this; }

    /** Something held or pressed: a key of the player takes the hand back from the script. */
    public boolean any() {
        return left || right || up || down || jump || dropThrough || carry || knockback || grab;
    }
}
