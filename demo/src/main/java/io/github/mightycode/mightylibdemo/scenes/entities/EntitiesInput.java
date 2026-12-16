package io.github.mightycode.mightylibdemo.scenes.entities;

/** The commands of the player for one tick of the level of the entities. */
public final class EntitiesInput {
    private boolean left, right, jump, interact;

    public EntitiesInput clear() {
        left = right = jump = interact = false;
        return this;
    }

    public EntitiesInput setLeft(boolean left) {
        this.left = left;
        return this;
    }

    public EntitiesInput setRight(boolean right) {
        this.right = right;
        return this;
    }

    public EntitiesInput setJump(boolean jump) {
        this.jump = jump;
        return this;
    }

    /** Held: the level reacts to the start of the press. */
    public EntitiesInput setInteract(boolean interact) {
        this.interact = interact;
        return this;
    }

    boolean left() {
        return left;
    }

    boolean right() {
        return right;
    }

    boolean jump() {
        return jump;
    }

    boolean interact() {
        return interact;
    }

    /** Copies another input. */
    public EntitiesInput set(EntitiesInput other) {
        left = other.left;
        right = other.right;
        jump = other.jump;
        interact = other.interact;
        return this;
    }

    /** True when any command is held. */
    public boolean any() {
        return left || right || jump || interact;
    }
}
