package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A list of commands of the player by step of the world: the input of the step n (0 for the first step) is written
 * before it. Read at each tick without allocation. Its phases name parts of it, for the screen and the tests.
 */
public final class CratesScript {
    public static final int LEFT = 1, RIGHT = 1 << 1, UP = 1 << 2, DOWN = 1 << 3;
    public static final int JUMP = 1 << 4, DROP_THROUGH = 1 << 5, CARRY = 1 << 6, KNOCKBACK = 1 << 7, GRAB = 1 << 8;

    private final int[] held;
    private final int[] pressed;
    private final String[] phaseNames;
    private final int[] phaseStarts;

    private CratesScript(int[] held, int[] pressed, String[] phaseNames, int[] phaseStarts) {
        this.held = held;
        this.pressed = pressed;
        this.phaseNames = phaseNames;
        this.phaseStarts = phaseStarts;
    }

    /** Steps of the script. */
    public int length() {
        return held.length;
    }

    /** Writes the input of this step into out; false (out cleared) once the script is over. */
    public boolean write(long step, CratesInput out) {
        out.clear();
        if (step < 0 || step >= held.length)
            return false;

        int h = held[(int) step];
        int p = pressed[(int) step];
        out.left = (h & LEFT) != 0;
        out.right = (h & RIGHT) != 0;
        out.up = (h & UP) != 0;
        out.down = (h & DOWN) != 0;
        out.jump = (p & JUMP) != 0;
        out.dropThrough = (p & DROP_THROUGH) != 0;
        out.carry = (p & CARRY) != 0;
        out.knockback = (p & KNOCKBACK) != 0;
        out.grab = (p & GRAB) != 0;
        return true;
    }

    /** The number of the phase of this step (0 for the first one, the last one after the end). */
    public int phaseIndex(long step) {
        int index = 0;
        while (index + 1 < phaseStarts.length && phaseStarts[index + 1] <= step)
            ++index;
        return index;
    }

    public int phaseCount() {
        return phaseNames.length;
    }

    public String phaseName(int index) {
        return phaseNames[index];
    }

    /** The first step of this phase; its end is the start of the next one, or the length. */
    public int phaseStart(String name) {
        int index = Arrays.asList(phaseNames).indexOf(name);
        if (index < 0)
            throw new IllegalArgumentException("No phase " + name);
        return phaseStarts[index];
    }

    public int phaseEnd(String name) {
        int index = Arrays.asList(phaseNames).indexOf(name);
        if (index < 0)
            throw new IllegalArgumentException("No phase " + name);
        return index + 1 < phaseStarts.length ? phaseStarts[index + 1] : held.length;
    }

    /** Writes a script tick after tick. */
    public static final class Builder {
        private final List<Integer> held = new ArrayList<>();
        private final List<Integer> pressed = new ArrayList<>();
        private final List<String> phaseNames = new ArrayList<>();
        private final List<Integer> phaseStarts = new ArrayList<>();

        /** A phase starts at the next tick. */
        public Builder phase(String name) {
            if (phaseNames.contains(name))
                throw new IllegalArgumentException("Phase " + name + " given twice");
            phaseNames.add(name);
            phaseStarts.add(held.size());
            return this;
        }

        /** Nothing held for these ticks. */
        public Builder idle(int ticks) {
            return hold(0, ticks);
        }

        /** These commands held for these ticks. */
        public Builder hold(int heldCommands, int ticks) {
            return press(0, heldCommands, ticks);
        }

        /** These commands pressed at the first tick, those held for these ticks (at least 1). */
        public Builder press(int pressedCommands, int heldCommands, int ticks) {
            if (ticks < 1)
                throw new IllegalArgumentException("At least one tick, got " + ticks);
            for (int i = 0; i < ticks; ++i) {
                held.add(heldCommands);
                pressed.add(i == 0 ? pressedCommands : 0);
            }
            return this;
        }

        public CratesScript build() {
            if (phaseNames.isEmpty() || phaseStarts.get(0) != 0)
                throw new IllegalStateException("A script starts with a phase");
            return new CratesScript(held.stream().mapToInt(Integer::intValue).toArray(),
                    pressed.stream().mapToInt(Integer::intValue).toArray(),
                    phaseNames.toArray(new String[0]), phaseStarts.stream().mapToInt(Integer::intValue).toArray());
        }
    }
}
