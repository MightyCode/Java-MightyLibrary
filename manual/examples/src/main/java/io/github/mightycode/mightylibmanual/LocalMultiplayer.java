package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis.NEGATIVE;
import static io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis.POSITIVE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * The example of the guide "Several players on one screen": two paddles moved by the same actions, a screen where each
 * player joins with a half of the keyboard or a gamepad, a device lost during the match. Nothing is drawn.
 */
public final class LocalMultiplayer {
    private LocalMultiplayer() {}

    // @start region=controls
    static final InputScheme LEFT_KEYS = InputScheme.of("paddles:left_keys");
    static final InputScheme RIGHT_KEYS = InputScheme.of("paddles:right_keys");

    static final InputAction UP = InputAction.of("paddles:up");
    static final InputAction DOWN = InputAction.of("paddles:down");
    static final InputAction START = InputAction.of("paddles:start");

    static final class Controls implements IPlugin {
        @Override
        public String namespace() {
            return "paddles";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    // Each half of the keyboard with its first player
                    .scheme(LEFT_KEYS, 0)
                    .scheme(RIGHT_KEYS, 1)
                    // One action per intention, whoever plays
                    .action(UP, any(on(LEFT_KEYS, key(GLFW_KEY_W)), on(RIGHT_KEYS, key(GLFW_KEY_UP)),
                            stick(Gamepad.AXIS_LEFT_Y, NEGATIVE)))
                    .action(DOWN, any(on(LEFT_KEYS, key(GLFW_KEY_S)), on(RIGHT_KEYS, key(GLFW_KEY_DOWN)),
                            stick(Gamepad.AXIS_LEFT_Y, POSITIVE)))
                    .action(START, any(on(LEFT_KEYS, key(GLFW_KEY_SPACE)), on(RIGHT_KEYS, key(GLFW_KEY_ENTER)),
                            button(Gamepad.BUTTON_SOUTH)));
        }
    }
    // @end

    // @start region=own-buttons
    static final class ControlsPage implements IPlugin {
        @Override
        public String namespace() {
            return "paddles_options";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .gamepad(0, "Gamepad - Left player")
                    .gamepad(1, "Gamepad - Right player")
                    .remappable(UP, "Up")
                    .remappable(DOWN, "Down")
                    .remappable(START, "Start");
        }
    }
    // @end

    static EngineConfig config() {
        return new EngineConfig().addPlugin(new Controls()).addPlugin(new ControlsPage());
    }

    // @start region=paddle
    static final class Paddle {
        private static final float SPEED = 300;

        private final IInputs inputs;
        private float y;

        Paddle(IInputs inputs) {
            this.inputs = inputs;
        }

        void update(float seconds) {
            y += (inputs.getValue(DOWN) - inputs.getValue(UP)) * SPEED * seconds;
        }

        float y() {
            return y;
        }
    }
    // @end

    static final class Match extends Scene {
        private static final int PLAYERS = 2;

        private final Paddle[] paddles = new Paddle[PLAYERS];
        private boolean started;

        // @start region=open
        // What each player joined with, null for nobody yet
        private final IInputDevice[] devices = new IInputDevice[PLAYERS];
        private InputPlayers players;

        @Override
        public void launch(String[] args) {
            IInputManager inputs = context().getInputManager();
            for (int player = 0; player < PLAYERS; ++player)
                paddles[player] = new Paddle(inputs.player(player));

            // Every device is free: the first one that starts is player 0
            players = inputs.players();
            players.gamepads().setAutoAssign(false);
            players.unassign(LEFT_KEYS);
            players.unassign(RIGHT_KEYS);
            for (Gamepad gamepad : players.gamepads().getConnectedGamepads())
                players.unassign(gamepad);
        }
        // @end

        // @start region=join
        // The first player without device, NO_PLAYER when everybody is there
        private int missing() {
            for (int player = 0; player < PLAYERS; ++player) {
                if (devices[player] == null || players.playerOf(devices[player]) != player)
                    return player;
            }
            return InputPlayers.NO_PLAYER;
        }

        // The free devices that press START at this tick take the free places
        private void join() {
            int player = missing();
            while (player != InputPlayers.NO_PLAYER) {
                IInputDevice device = context().getInputManager().joining(START);
                if (device == null)
                    return;
                devices[player] = device;
                players.assign(device, player);
                player = missing();
            }
        }
        // @end

        // @start region=lost
        // Its own pause: the one of a menu opened meanwhile stays
        private static final Identifier DEVICE_LOST = Identifier.of("paddles", "device_lost");

        @Override
        public void update() {
            super.update();
            join();
            boolean complete = missing() == InputPlayers.NO_PLAYER;
            started |= complete;

            // A device lost during the match: the game waits, not this method
            Clock game = engine().time().game();
            if (started && !complete)
                game.pause(DEVICE_LOST);
            else
                game.resume(DEVICE_LOST);

            if (started) {
                for (Paddle paddle : paddles)
                    paddle.update(GameTime.DeltaTime());
            }
        }
        // @end

        // @start region=close
        @Override
        public void unload() {
            super.unload();
            engine().time().game().resume(DEVICE_LOST);
            if (players != null) {
                // The keys to their first player, a player for each gamepad without one, then the places from 0
                players.reset();
                players.gamepads().setAutoAssign(true);
                players.gamepads().compactPlayers();
            }
        }
        // @end

        boolean isStarted() {
            return started;
        }

        IInputDevice device(int player) {
            return devices[player];
        }

        Paddle paddle(int player) {
            return paddles[player];
        }
    }
}
