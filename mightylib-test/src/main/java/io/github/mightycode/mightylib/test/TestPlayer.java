package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.IPlayerInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.Simulation;

/**
 * The simulated inputs of one player of the game under test ({@link TestEngine#player}), with or without window and
 * whether the player has a device or not: {@code engine.player(1).hold("fire")}, then {@code engine.step()}.
 */
public final class TestPlayer {
    private final TestEngine engine;
    private final int player;

    TestPlayer(TestEngine engine, int player) {
        this.engine = engine;
        this.player = player;
    }

    /** What the game reads for this player: IInputManager.player. */
    public IPlayerInputs inputs() {
        return engine.inputs().player(player);
    }

    /** Presses the action during ticks, from the next tick: inputPressed at its first tick, held until the last one. */
    public TestPlayer press(InputAction action, int ticks) {
        engine.enter();
        try {
            inputs().simulatePress(action, ticks);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** By its identifier or unique path, as the input command. */
    public TestPlayer press(String action, int ticks) {
        return press(engine.action(action), ticks);
    }

    /** Holds the action from the next tick until {@link #release(InputAction)} or {@link TestEngine#releaseInputs}. */
    public TestPlayer hold(InputAction action) {
        return press(action, Simulation.UNTIL_RELEASE);
    }

    public TestPlayer hold(String action) {
        return hold(engine.action(action));
    }

    /** Releases the simulated action from the next tick (inputReleased then). */
    public TestPlayer release(InputAction action) {
        engine.enter();
        try {
            inputs().simulateRelease(action);
            return this;
        } finally {
            engine.exit();
        }
    }

    public TestPlayer release(String action) {
        return release(engine.action(action));
    }
}
