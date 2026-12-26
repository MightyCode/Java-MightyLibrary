package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.EGamepadBackend;
import io.github.mightycode.mightylib.inputs.EGamepadButtonLabel;
import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepadGyro;
import io.github.mightycode.mightylib.inputs.inputType.AxisSum;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadButton;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * The example of the guide "Gamepads": the actions of a gamepad, the label to show for a button, the rumble of a hit
 * and of an explosion, a pause of its own, the setting of the player, aiming with the gyroscope.
 */
public final class GamepadFeedback {
    private GamepadFeedback() {}

    // @start region=controls
    static final InputAction JUMP = InputAction.of("feedback:jump");
    static final InputAxis AIM_X = InputAxis.of("feedback:aim_x");

    // The buttons are named by their place: SOUTH is A on an Xbox pad, B on a Nintendo pad, a cross on a PlayStation pad
    static final class Controls implements IPlugin {
        @Override
        public String namespace() {
            return "feedback";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .action(JUMP, new InputOr(new InputSimple(GLFW_KEY_SPACE, EInputType.Keyboard),
                            new InputGamepadButton(Gamepad.BUTTON_SOUTH)))
                    // Pixels per tick: the right stick (pixels per second) and the turns of the pad (pixels per radian)
                    .axis(AIM_X, new AxisSum(
                            new AxisGamepad(Gamepad.AXIS_RIGHT_X).scale(600).perSecond(),
                            new AxisGamepadGyro(EGyroAxis.YAW, -900)));
        }
    }
    // @end

    // @start region=config
    public static EngineConfig config() {
        return new EngineConfig()
                .addPlugin(new Controls())
                // SDL is the default: GLFW reads the buttons and axes only (no rumble, sensors nor labels)
                .setGamepadBackend(EGamepadBackend.SDL);
    }
    // @end

    // @start region=prompt
    // "Press A to jump" on an Xbox pad, "Press B to jump" on a Nintendo pad, "Press CROSS to jump" on a PlayStation pad
    static String jumpPrompt(Gamepad gamepad) {
        EGamepadButtonLabel label = gamepad.buttonLabel(Gamepad.BUTTON_SOUTH);
        return "Press " + label + " to jump";
    }
    // @end

    // @start region=rumble
    // A hit: a short knock on the pad of the player who took it
    static void onHit(GamepadManager gamepads, int player) {
        gamepads.rumble(player, 0.6f, 0.9f, 0.25f);
    }

    // An explosion felt by every player: strong, then fading out over its last second
    static void onExplosion(GamepadManager gamepads) {
        gamepads.rumble(GamepadManager.ANY_PLAYER, 1f, 1f, 1.5f, 1f);
    }

    // An engine that runs while the car moves: kept to stop it when the car stops
    static int startEngine(Gamepad gamepad) {
        return gamepad.rumble(0.2f, 0f, 3600f);
    }

    static void stopEngine(Gamepad gamepad, int handle) {
        gamepad.stopRumble(handle);
    }
    // @end

    // @start region=pause
    static void onPause(GamepadManager gamepads, boolean paused) {
        // A pause of the game outside the time of the game (which holds the rumble by itself): the effects wait and
        // play on from where they were
        if (paused)
            gamepads.pauseRumble();
        else
            gamepads.resumeRumble();
    }
    // @end

    // @start region=options
    // The slider of the options menu, for everybody: the engine applies it and keeps it for the next runs
    static void setRumble(Engine engine, float strength) {
        engine.options().set(EngineOptionKeys.RUMBLE, strength);
    }

    // The one a player sets as they join, times the option
    static void setRumbleOf(GamepadManager gamepads, int player, float strength) {
        gamepads.setRumbleScale(player, strength);
    }
    // @end

    // @start region=sensors
    // The gyroscope aims only while the player wants it: the sensors cost battery
    static void setGyroAiming(GamepadManager gamepads, boolean on) {
        gamepads.setSensorsEnabled(on);
    }
    // @end
}
