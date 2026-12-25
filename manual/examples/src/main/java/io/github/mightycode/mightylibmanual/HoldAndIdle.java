package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;

/**
 * The example of the guide "Hold a button, nobody playing": a room where a player holds START to be ready, and that
 * goes back to the title when nobody touches anything. Nothing is drawn.
 */
public final class HoldAndIdle {
    private HoldAndIdle() {}

    static final InputAction START = InputAction.of("arcade:start");

    static final class Controls implements IPlugin {
        @Override
        public String namespace() {
            return "arcade";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs().action(START, any(key(GLFW_KEY_ENTER), button(Gamepad.BUTTON_START)));
        }
    }

    static EngineConfig config() {
        return new EngineConfig().addPlugin(new Controls());
    }

    // @start region=hold
    static final class ReadyButton {
        private static final float HOLD_SECONDS = 0.5f;

        private final IInputs inputs;
        private boolean ready;

        ReadyButton(IInputs inputs) {
            this.inputs = inputs;
        }

        void update() {
            ready |= inputs.heldTime(START) >= HOLD_SECONDS;
        }

        /** The gauge to draw, from 0 to 1. */
        float progress() {
            return ready ? 1 : inputs.heldTime(START) / HOLD_SECONDS;
        }

        boolean isReady() {
            return ready;
        }
    }
    // @end

    // @start region=idle
    static final class WaitingRoom {
        private static final float IDLE_SECONDS = 30;

        private final IInputManager inputs;
        private final Runnable toTitle;

        WaitingRoom(IInputManager inputs, Runnable toTitle) {
            this.inputs = inputs;
            this.toTitle = toTitle;
            // Not the time already passed on the screen before
            inputs.resetIdleTime();
        }

        void update() {
            if (inputs.idleTime() >= IDLE_SECONDS)
                toTitle.run();
        }
    }
    // @end
}
