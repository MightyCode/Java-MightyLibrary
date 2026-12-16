package io.github.mightycode.mightylib.inputs;

/**
 * Durations of the simulated inputs (simulateButton, simulateKey, simulatePress, simulateAxis of the input managers),
 * given in ticks from the next one.
 */
public final class Simulation {
    /** Held until its release is simulated (simulateButtonRelease, simulateKeyRelease, simulateRelease...). */
    public static final int UNTIL_RELEASE = -1;

    private Simulation() {
    }
}
