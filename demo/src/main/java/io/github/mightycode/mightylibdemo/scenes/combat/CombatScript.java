package io.github.mightycode.mightylibdemo.scenes.combat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The commands of the player of Combat2D by step of the level, replayed at the start of the scene and by the tests:
 * the input of the step n (0 for the first one) is written before it. Read without allocation. Its phases name parts
 * of it, for the screen and the tests.
 */
public final class CombatScript {
    private static final int LEFT = 1, RIGHT = 1 << 1, JUMP = 1 << 2;

    private final int[] held;
    private final int[] pressed;
    private final int[] strikes;
    private final String[] phaseNames;
    private final int[] phaseStarts;

    private CombatScript(int[] held, int[] pressed, int[] strikes, String[] phaseNames, int[] phaseStarts) {
        this.held = held;
        this.pressed = pressed;
        this.strikes = strikes;
        this.phaseNames = phaseNames;
        this.phaseStarts = phaseStarts;
    }

    /**
     * The tour of the scene: the lever struck (the door opens), the enemy struck to the right then from above, its
     * contact taken, the strikes up and left, the dummy behind the door.
     */
    public static CombatScript Tour() {
        return new Builder()
                // The lever at the right of the start
                .phase("lever").hold(RIGHT, 24).strike(CombatInput.RIGHT).idle(20)
                // The enemy comes from the right toward the left end of its patrol
                .phase("enemy").hold(RIGHT, 30).strike(CombatInput.RIGHT).idle(15).strike(CombatInput.RIGHT).idle(15)
                .strike(CombatInput.RIGHT).idle(30)
                // Into the enemy: its contact hurts and knocks back
                .phase("contact").hold(RIGHT, 60).idle(60)
                .phase("above").jump(0).idle(10).strike(CombatInput.DOWN).idle(30).strike(CombatInput.UP).idle(30)
                .phase("left").strike(CombatInput.LEFT).idle(30)
                // Through the door the lever opened, to the dummy
                .phase("dummy").hold(RIGHT, 200).idle(150)
                .build();
    }

    /** Steps of the script. */
    public int length() {
        return held.length;
    }

    /** Writes the input of this step into out; false (out cleared) once the script is over. */
    public boolean write(long step, CombatInput out) {
        out.clear();
        if (step < 0 || step >= held.length)
            return false;
        int index = (int) step;
        out.left = (held[index] & LEFT) != 0;
        out.right = (held[index] & RIGHT) != 0;
        out.jump = (pressed[index] & JUMP) != 0;
        out.strike = strikes[index];
        return true;
    }

    /** The name of the phase of this step (the last one after the end). */
    public String phase(long step) {
        int index = 0;
        while (index + 1 < phaseStarts.length && phaseStarts[index + 1] <= step)
            ++index;
        return phaseNames[index];
    }

    /** The step after the last one of this phase. */
    public int phaseEnd(String name) {
        int index = Arrays.asList(phaseNames).indexOf(name);
        if (index < 0)
            throw new IllegalArgumentException("No phase " + name);
        return index + 1 < phaseStarts.length ? phaseStarts[index + 1] : held.length;
    }

    /** Writes a script step after step. */
    public static final class Builder {
        private final List<Integer> held = new ArrayList<>();
        private final List<Integer> pressed = new ArrayList<>();
        private final List<Integer> strikes = new ArrayList<>();
        private final List<String> phaseNames = new ArrayList<>();
        private final List<Integer> phaseStarts = new ArrayList<>();

        /** A phase starts at the next step. */
        public Builder phase(String name) {
            if (phaseNames.contains(name))
                throw new IllegalArgumentException("Phase " + name + " given twice");
            phaseNames.add(name);
            phaseStarts.add(held.size());
            return this;
        }

        /** Nothing held for these steps. */
        public Builder idle(int steps) {
            return hold(0, steps);
        }

        /** These commands held for these steps. */
        public Builder hold(int commands, int steps) {
            for (int i = 0; i < steps; ++i)
                add(commands, 0, CombatInput.NONE);
            return this;
        }

        /** A jump pressed, these commands held during that step. */
        public Builder jump(int commands) {
            return add(commands, JUMP, CombatInput.NONE);
        }

        /** A strike in this direction for one step. */
        public Builder strike(int direction) {
            return add(0, 0, direction);
        }

        private Builder add(int heldCommands, int pressedCommands, int strike) {
            held.add(heldCommands);
            pressed.add(pressedCommands);
            strikes.add(strike);
            return this;
        }

        public CombatScript build() {
            if (phaseNames.isEmpty() || phaseStarts.get(0) != 0)
                throw new IllegalStateException("A script starts with a phase");
            return new CombatScript(held.stream().mapToInt(Integer::intValue).toArray(),
                    pressed.stream().mapToInt(Integer::intValue).toArray(),
                    strikes.stream().mapToInt(Integer::intValue).toArray(), phaseNames.toArray(new String[0]),
                    phaseStarts.stream().mapToInt(Integer::intValue).toArray());
        }
    }
}
