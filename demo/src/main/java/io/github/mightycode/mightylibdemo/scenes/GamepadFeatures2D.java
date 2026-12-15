package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.EGamepadButtonLabel;
import io.github.mightycode.mightylib.inputs.EGamepadSensor;
import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepadGyro;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/**
 * What SDL gives of each gamepad: model, source, capabilities, buttons by their label, rumble, sensors, light and
 * touchpad. Fixed interface (no camera to move: an exception to the demo camera, like the menus).
 * Buttons of any gamepad: SOUTH a short tap, EAST an explosion that fades, WEST a purr on or off with NORTH an impact
 * over it (the effects combine), the shoulders the triggers, DPAD up and down the rumble scale, START the sensors (the
 * crosshair follows the gyroscope, LEFT_STICK centers it), RIGHT_STICK the color of the light. BACK or ESCAPE: menu.
 */
public class GamepadFeatures2D extends Scene {
    // Pixels of the crosshair per radian turned
    private static final float AIM_PIXELS_PER_RADIAN = 900;
    private static final float CROSSHAIR = 14;
    private static final float TOUCHPAD_WIDTH = 240;
    private static final float TOUCHPAD_HEIGHT = 120;
    private static final float FINGER = 12;
    private static final int SHOWN_FINGERS = 4;

    /*
     * What the buttons do, without GL: the rumble presets, the scale, the sensors, the colors and the crosshair moved
     * by the gyroscope (tested by GamepadFeatures2DTest with a virtual gamepad).
     */
    static final class Controls {
        static final float[][] COLORS = {{1, 0, 0}, {0, 1, 0}, {0, 0.4f, 1}, {1, 0.6f, 0}, {1, 1, 1}};

        final Vector2f aim = new Vector2f();
        private final Vector2f center = new Vector2f();
        // Handle of the purr of each gamepad slot, 0 when off
        private final int[] purrs = new int[GamepadManager.REAL_SLOTS + GamepadManager.VIRTUAL_SLOTS];
        private int color = -1;

        Controls(float centerX, float centerY) {
            center.set(centerX, centerY);
            aim.set(center);
        }

        // The presses of the tick on every gamepad; aimX, aimY: what the gyroscope moved the crosshair, in pixels
        void update(GamepadManager gamepads, float aimX, float aimY) {
            List<Gamepad> connected = gamepads.getConnectedGamepads();
            for (int i = 0; i < connected.size(); ++i)
                handle(gamepads, connected.get(i));

            aim.add(aimX, aimY);
        }

        private void handle(GamepadManager gamepads, Gamepad gamepad) {
            if (gamepad.buttonPressed(Gamepad.BUTTON_SOUTH))
                gamepad.rumble(0.3f, 0.6f, 0.15f);
            if (gamepad.buttonPressed(Gamepad.BUTTON_EAST))
                gamepad.rumble(1, 1, 1.2f, 1);
            if (gamepad.buttonPressed(Gamepad.BUTTON_WEST)) {
                int id = gamepad.getId();
                if (gamepad.isRumbling(purrs[id])) {
                    gamepad.stopRumble(purrs[id]);
                    purrs[id] = 0;
                } else {
                    purrs[id] = gamepad.rumble(0.25f, 0, 600);
                }
            }
            if (gamepad.buttonPressed(Gamepad.BUTTON_NORTH))
                gamepad.rumble(0, 1, 0.2f);
            if (gamepad.buttonPressed(Gamepad.BUTTON_LEFT_SHOULDER))
                gamepad.rumbleTriggers(0.8f, 0, 0.4f);
            if (gamepad.buttonPressed(Gamepad.BUTTON_RIGHT_SHOULDER))
                gamepad.rumbleTriggers(0, 0.8f, 0.4f);

            if (gamepad.buttonPressed(Gamepad.BUTTON_DPAD_UP))
                gamepads.setRumbleScale(Math.min(1, Math.round(gamepads.getRumbleScale() * 10 + 1) / 10f));
            if (gamepad.buttonPressed(Gamepad.BUTTON_DPAD_DOWN))
                gamepads.setRumbleScale(Math.max(0, Math.round(gamepads.getRumbleScale() * 10 - 1) / 10f));

            if (gamepad.buttonPressed(Gamepad.BUTTON_START))
                gamepads.setSensorsEnabled(!gamepads.isSensorsEnabled());
            if (gamepad.buttonPressed(Gamepad.BUTTON_LEFT_STICK))
                aim.set(center);
            if (gamepad.buttonPressed(Gamepad.BUTTON_RIGHT_STICK)) {
                color = (color + 1) % COLORS.length;
                for (Gamepad each : gamepads.getConnectedGamepads())
                    each.setLightColor(COLORS[color][0], COLORS[color][1], COLORS[color][2]);
            }
        }

        // Kept on the screen
        void clamp(float width, float height) {
            aim.x = Math.max(0, Math.min(width, aim.x));
            aim.y = Math.max(0, Math.min(height, aim.y));
        }
    }

    // The crosshair follows the turns of the pad: left and up move it left and up
    private final AxisGamepadGyro aimX = new AxisGamepadGyro(EGyroAxis.YAW, -AIM_PIXELS_PER_RADIAN);
    private final AxisGamepadGyro aimY = new AxisGamepadGyro(EGyroAxis.PITCH, -AIM_PIXELS_PER_RADIAN);

    private Controls controls;
    private float previousScale;
    private Text info;
    private String shownInfo;
    private RectangleRenderer crosshair;
    private RectangleRenderer touchpad;
    private RectangleRenderer[] fingers;
    private final Vector2f touchpadCorner = new Vector2f();
    private final Vector3f vector = new Vector3f();

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("SOUTH tap, EAST explosion that fades, WEST purr with NORTH impacts",
                        "The shoulders rumble the triggers, DPAD changes the scale",
                        "START shows the sensors and a crosshair moved by the gyroscope",
                        "RIGHT_STICK changes the color of the light")
                .commands("gamepad connect --type ps5 (a virtual gamepad)");

        setClearColor(0.12f, 0.12f, 0.16f);
        Vector2i size = context().getWindow().getInfo().getVirtualSizeCopy();
        controls = new Controls(size.x * 0.75f, size.y * 0.4f);
        previousScale = gamepads().getRumbleScale();

        info = new Text();
        info.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setColor(ColorList.White())
                .setPosition(new Vector2f(16, 16));
        shownInfo = null;

        crosshair = new RectangleRenderer("colorShape2D");
        crosshair.setColorMode(ColorList.Yellow());
        crosshair.setSizePix(CROSSHAIR, CROSSHAIR);

        touchpadCorner.set(size.x * 0.75f - TOUCHPAD_WIDTH / 2, size.y * 0.75f);
        touchpad = new RectangleRenderer("colorShape2D");
        touchpad.setColorMode(ColorList.DarkGrey());
        touchpad.setSizePix(TOUCHPAD_WIDTH, TOUCHPAD_HEIGHT);
        touchpad.setPosition(new Vector2f(touchpadCorner));

        fingers = new RectangleRenderer[SHOWN_FINGERS];
        for (int i = 0; i < SHOWN_FINGERS; ++i) {
            fingers[i] = new RectangleRenderer("colorShape2D");
            fingers[i].setColorMode(ColorList.Cyan());
            fingers[i].setSizePix(FINGER, FINGER);
        }
    }

    private GamepadManager gamepads() {
        return context().getInputManager().getGamepadManager();
    }

    @Override
    public void update() {
        super.update();

        IInputManager inputs = context().getInputManager();
        if (inputs.inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        Vector2i size = context().getWindow().getInfo().getVirtualSizeCopy();
        controls.update(gamepads(), aimX.getAxis(inputs), aimY.getAxis(inputs));
        controls.clamp(size.x, size.y);
        crosshair.setPosition(new Vector2f(controls.aim).sub(CROSSHAIR / 2, CROSSHAIR / 2));

        String text = describe(gamepads());
        if (!text.equals(shownInfo)) {
            info.setText(text);
            shownInfo = text;
        }
    }

    private String describe(GamepadManager gamepads) {
        StringBuilder builder = new StringBuilder();
        builder.append("Gamepads read through ").append(gamepads.getBackend().name().toLowerCase(Locale.ROOT))
                .append(", rumble scale ").append(Math.round(gamepads.getRumbleScale() * 100)).append(" %")
                .append(gamepads.isSensorsEnabled() ? ", sensors on" : ", sensors off").append('\n');
        builder.append("SOUTH tap, EAST explosion, WEST purr, NORTH impact, shoulders triggers, DPAD scale,\n")
                .append("START sensors, LEFT_STICK center, RIGHT_STICK light color, BACK menu\n\n");
        if (gamepads.getConnectedGamepads().isEmpty())
            builder.append("No gamepad connected (gamepad connect --type ps5 for a virtual one)");

        for (Gamepad gamepad : gamepads.getConnectedGamepads()) {
            builder.append(gamepad.getId()).append(' ').append(gamepad.getName()).append(" - ")
                    .append(gamepad.getType());
            if (gamepad.getPlayer() != Gamepad.NO_PLAYER)
                builder.append(", player ").append(gamepad.getPlayer());
            if (!gamepad.isMapped()) {
                builder.append(" (no mapping)\n");
                continue;
            }

            builder.append("\n  can:");
            appendIf(builder, gamepad.canRumble(), " rumble");
            appendIf(builder, gamepad.canRumbleTriggers(), " triggers");
            appendIf(builder, gamepad.hasLight(), " light");
            appendIf(builder, gamepad.hasSensor(EGamepadSensor.GYRO), " gyro");
            appendIf(builder, gamepad.hasSensor(EGamepadSensor.ACCEL), " accel");
            if (gamepad.touchpads() > 0)
                builder.append(" touchpad");

            builder.append("\n  held: ");
            for (int button = 0; button < Gamepad.BUTTONS; ++button) {
                if (!gamepad.getButton(button))
                    continue;
                EGamepadButtonLabel label = gamepad.buttonLabel(button);
                builder.append(label == EGamepadButtonLabel.UNKNOWN ? Gamepad.buttonName(button) : label.name())
                        .append(' ');
            }

            builder.append("\n  rumble ").append(round(gamepad.getRumbleLow())).append(' ')
                    .append(round(gamepad.getRumbleHigh())).append(", triggers ")
                    .append(round(gamepad.getRumbleLeftTrigger())).append(' ')
                    .append(round(gamepad.getRumbleRightTrigger()));
            if (gamepad.isSensorsEnabled()) {
                gamepad.getGyro(vector);
                builder.append("\n  gyro ").append(round(vector.x)).append(' ').append(round(vector.y)).append(' ')
                        .append(round(vector.z)).append(" rad/s");
                gamepad.getAccel(vector);
                builder.append(", accel ").append(round(vector.x)).append(' ').append(round(vector.y)).append(' ')
                        .append(round(vector.z)).append(" m/s2");
            }
            builder.append('\n');
        }
        return builder.toString();
    }

    private static void appendIf(StringBuilder builder, boolean condition, String text) {
        if (condition)
            builder.append(text);
    }

    private static float round(float value) {
        return Math.round(value * 100) / 100f;
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        info.display();
        crosshair.display();

        // The fingers of the first touchpad of the first gamepad that has one
        for (Gamepad gamepad : gamepads().getConnectedGamepads()) {
            if (gamepad.touchpads() == 0)
                continue;
            touchpad.display();
            int shown = Math.min(SHOWN_FINGERS, gamepad.touchpadFingers(0));
            for (int finger = 0; finger < shown; ++finger) {
                if (!gamepad.getTouchpadFinger(0, finger, vector))
                    continue;
                fingers[finger].setPosition(new Vector2f(touchpadCorner.x + vector.x * TOUCHPAD_WIDTH - FINGER / 2,
                        touchpadCorner.y + vector.y * TOUCHPAD_HEIGHT - FINGER / 2));
                fingers[finger].display();
            }
            break;
        }

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // The game leaves this scene: nothing rumbles on, the sensors are off again, the scale as it was
        GamepadManager gamepads = gamepads();
        gamepads.stopRumble(GamepadManager.ANY_PLAYER);
        gamepads.setSensorsEnabled(false);
        gamepads.setRumbleScale(previousScale);

        if (info != null) {
            info.unload();
            crosshair.unload();
            touchpad.unload();
            for (RectangleRenderer finger : fingers)
                finger.unload();
        }
    }
}
