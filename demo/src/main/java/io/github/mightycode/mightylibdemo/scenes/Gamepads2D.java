package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.EGamepadButtonLabel;
import io.github.mightycode.mightylib.inputs.EGamepadSensor;
import io.github.mightycode.mightylib.inputs.EGyroAxis;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/**
 * The gamepads, three zones of a fixed interface (DemoZones.screen; no camera to move: an exception to the demo
 * camera, like the menus). pads: what SDL gives of each gamepad (model, source, capabilities, buttons by their label,
 * rumble, sensors); sensors: a crosshair moved by the gyroscope and the fingers of a touchpad; players: one square per
 * player (up to 4), moved by the sticks.
 * Buttons of any gamepad: SOUTH a short tap, EAST an explosion that fades, WEST a purr on or off with NORTH an impact
 * over it (the effects combine), the shoulders the triggers, DPAD up and down the option of the rumble, START the sensors (the
 * crosshair follows the gyroscope, LEFT_STICK centers it), RIGHT_STICK the color of the light. The square of a
 * player: left stick moves it, right stick faster, right trigger makes it bigger, SOUTH turns it white (and taps).
 * ESCAPE: menu. Several players with one real gamepad: the command gamepad connect.
 * Check: python tools/scenario.py "scene Gamepads2D" wait-loaded "gamepad connect --type ps5" "zone players"
 */
public class Gamepads2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] PADS = {20, 60, 600, 640};
    private static final float[] SENSORS = {660, 60, 600, 280};
    private static final float[] PLAYERS = {660, 420, 600, 280};

    private static final float TEXT_SIZE = 16f;
    private static final Color4f AREA_COLOR = new Color4f(0.18f, 0.18f, 0.24f, 1f);

    // Pixels of the crosshair per radian turned
    private static final float AIM_PIXELS_PER_RADIAN = 900;
    private static final float CROSSHAIR = 14;
    private static final float TOUCHPAD_WIDTH = 240;
    private static final float TOUCHPAD_HEIGHT = 120;
    // The gap between the area of the crosshair and the touchpad, and around them in the zone
    private static final float SENSORS_GAP = 20;
    private static final float FINGER = 12;
    private static final int SHOWN_FINGERS = 4;

    private static final int PLAYER_COUNT = 4;
    private static final float SQUARE_SPEED = 400;
    private static final float SQUARE_SIZE = 60;
    private static final Color4f[] PLAYER_COLORS = {
            ColorList.Red(), ColorList.Green(), ColorList.Blue(), ColorList.Yellow()
    };

    /*
     * What the buttons do, without GL: the rumble presets, their option, the sensors, the colors and the crosshair moved
     * by the gyroscope (tested by Gamepads2DTest with a virtual gamepad).
     */
    static final class Controls {
        static final float[][] COLORS = {{1, 0, 0}, {0, 1, 0}, {0, 0.4f, 1}, {1, 0.6f, 0}, {1, 1, 1}};

        final Vector2f aim = new Vector2f();
        private final EngineOptions options;
        private final Vector2f center = new Vector2f();
        // Handle of the purr of each gamepad slot, 0 when off
        private final int[] purrs = new int[GamepadManager.REAL_SLOTS + GamepadManager.VIRTUAL_SLOTS];
        private int color = -1;

        Controls(EngineOptions options, float centerX, float centerY) {
            this.options = options;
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
                changeRumble(0.1f);
            if (gamepad.buttonPressed(Gamepad.BUTTON_DPAD_DOWN))
                changeRumble(-0.1f);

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

        // The option of the player: kept in its bounds, and for the next runs
        private void changeRumble(float change) {
            options.set(EngineOptionKeys.RUMBLE, options.get(EngineOptionKeys.RUMBLE) + change);
        }

        // Kept in this rectangle of the screen
        void clamp(float left, float top, float right, float bottom) {
            aim.x = Math.max(left, Math.min(right, aim.x));
            aim.y = Math.max(top, Math.min(bottom, aim.y));
        }
    }

    private Controls controls;
    private Text info;
    private String shownInfo;
    // The rectangle the crosshair stays in: {left, top, right, bottom}
    private final float[] aimArea = new float[4];
    private RectangleRenderer aimBackground;
    private RectangleRenderer crosshair;
    private RectangleRenderer touchpad;
    private RectangleRenderer[] fingers;
    private final Vector2f touchpadCorner = new Vector2f();
    private final Vector3f vector = new Vector3f();

    private RectangleRenderer[] squares;
    private Text[] labels;
    private final Vector2f[] positions = new Vector2f[PLAYER_COUNT];
    private final Vector2f stick = new Vector2f();

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("SOUTH tap, EAST explosion that fades, WEST purr with NORTH impacts",
                        "The shoulders rumble the triggers, DPAD changes their option (kept)",
                        "START shows the sensors and a crosshair moved by the gyroscope",
                        "RIGHT_STICK changes the color of the light",
                        "The square of a player: left stick moves it, right stick faster, right trigger makes it "
                                + "bigger, SOUTH turns it white",
                        "ESCAPE goes back to the menu")
                .commands("gamepad connect --type ps5 (a virtual gamepad)");

        setClearColor(0.12f, 0.12f, 0.16f);
        zones = DemoZones.screen(this)
                .place("pads", PADS[0], PADS[1], PADS[2], PADS[3])
                .place("sensors", SENSORS[0], SENSORS[1], SENSORS[2], SENSORS[3])
                .place("players", PLAYERS[0], PLAYERS[1], PLAYERS[2], PLAYERS[3]);

        info = new Text();
        info.setFontSize(TEXT_SIZE)
                .setReference(EDirection.LeftUp)
                .setColor(ColorList.White())
                .setPosition(new Vector2f(PADS[0], PADS[1]))
                .setMaxWidth(PADS[2]);
        info.setReferenceCamera(screenCamera2D());
        shownInfo = null;

        launchSensors();
        launchPlayers();
    }

    // The crosshair in the left part of the zone sensors, the touchpad in its right part
    private void launchSensors() {
        aimArea[0] = SENSORS[0];
        aimArea[1] = SENSORS[1];
        aimArea[2] = SENSORS[0] + SENSORS[2] - TOUCHPAD_WIDTH - 2 * SENSORS_GAP;
        aimArea[3] = SENSORS[1] + SENSORS[3];
        controls = new Controls(engine().options(), (aimArea[0] + aimArea[2]) * 0.5f, (aimArea[1] + aimArea[3]) * 0.5f);

        aimBackground = new RectangleRenderer("colorShape2D");
        aimBackground.setColorMode(AREA_COLOR);
        aimBackground.setReferenceCamera(screenCamera2D());
        aimBackground.setPosition(new Vector2f(aimArea[0], aimArea[1]));
        aimBackground.setSizePix(aimArea[2] - aimArea[0], aimArea[3] - aimArea[1]);

        crosshair = new RectangleRenderer("colorShape2D");
        crosshair.setColorMode(ColorList.Yellow());
        crosshair.setReferenceCamera(screenCamera2D());
        crosshair.setSizePix(CROSSHAIR, CROSSHAIR);

        touchpadCorner.set(SENSORS[0] + SENSORS[2] - TOUCHPAD_WIDTH - SENSORS_GAP,
                SENSORS[1] + (SENSORS[3] - TOUCHPAD_HEIGHT) * 0.5f);
        touchpad = new RectangleRenderer("colorShape2D");
        touchpad.setColorMode(ColorList.DarkGrey());
        touchpad.setReferenceCamera(screenCamera2D());
        touchpad.setSizePix(TOUCHPAD_WIDTH, TOUCHPAD_HEIGHT);
        touchpad.setPosition(new Vector2f(touchpadCorner));

        fingers = new RectangleRenderer[SHOWN_FINGERS];
        for (int i = 0; i < SHOWN_FINGERS; ++i) {
            fingers[i] = new RectangleRenderer("colorShape2D");
            fingers[i].setColorMode(ColorList.Cyan());
            fingers[i].setReferenceCamera(screenCamera2D());
            fingers[i].setSizePix(FINGER, FINGER);
        }
    }

    // One square per player, side by side in the zone players, its number written on it
    private void launchPlayers() {
        squares = new RectangleRenderer[PLAYER_COUNT];
        labels = new Text[PLAYER_COUNT];
        for (int player = 0; player < PLAYER_COUNT; ++player) {
            positions[player] = new Vector2f(PLAYERS[0] + PLAYERS[2] * (player + 1) / (PLAYER_COUNT + 1f),
                    PLAYERS[1] + PLAYERS[3] * 0.5f);

            squares[player] = new RectangleRenderer("colorShape2D");
            squares[player].setColorMode(PLAYER_COLORS[player]);
            squares[player].setReferenceCamera(screenCamera2D());
            labels[player] = new Text();
            labels[player].setFontSize(TEXT_SIZE)
                    .setReference(EDirection.None)
                    .setColor(ColorList.White())
                    .setText("P" + player);
            labels[player].setReferenceCamera(screenCamera2D());
            placeSquare(player, 1f);
        }
    }

    // The square of a player at its position, scaled, and its label over it
    private void placeSquare(int player, float scale) {
        float size = SQUARE_SIZE * scale;
        squares[player].setSizePix(size, size);
        squares[player].setPosition(new Vector2f(positions[player]).sub(size / 2, size / 2));
        labels[player].setPosition(new Vector2f(positions[player]));
    }

    private GamepadManager gamepads() {
        return context().getInputManager().getGamepadManager();
    }

    @Override
    public void update() {
        super.update();

        IInputManager inputs = context().getInputManager();
        if (inputs.inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        controls.update(gamepads(), aim(EGyroAxis.YAW), aim(EGyroAxis.PITCH));
        controls.clamp(aimArea[0] + CROSSHAIR / 2, aimArea[1] + CROSSHAIR / 2, aimArea[2] - CROSSHAIR / 2,
                aimArea[3] - CROSSHAIR / 2);
        crosshair.setPosition(new Vector2f(controls.aim).sub(CROSSHAIR / 2, CROSSHAIR / 2));

        updatePlayers(gamepads());

        String text = describe(gamepads());
        if (!text.equals(shownInfo)) {
            info.setText(text);
            shownInfo = text;
        }
    }

    // What the gyroscope of any gamepad moved the crosshair during the tick, in pixels: left and up move it left and up
    private float aim(EGyroAxis axis) {
        return -AIM_PIXELS_PER_RADIAN * gamepads().getGyroDelta(axis, GamepadManager.ANY_PLAYER);
    }

    // The squares moved by the sticks of the gamepad of their player, kept whole in the zone players
    private void updatePlayers(GamepadManager gamepads) {
        for (int player = 0; player < PLAYER_COUNT; ++player) {
            Gamepad gamepad = gamepads.getPlayerGamepad(player);
            if (gamepad == null)
                continue;

            gamepad.getLeftStick(stick).mul(SQUARE_SPEED * GameTime.DeltaTime());
            positions[player].add(stick);
            gamepad.getRightStick(stick).mul(SQUARE_SPEED * 3 * GameTime.DeltaTime());
            positions[player].add(stick);

            float scale = 1 + 2 * gamepad.getAxis(Gamepad.AXIS_RIGHT_TRIGGER);
            float half = SQUARE_SIZE * scale / 2;
            positions[player].x = Math.max(PLAYERS[0] + half, Math.min(PLAYERS[0] + PLAYERS[2] - half,
                    positions[player].x));
            positions[player].y = Math.max(PLAYERS[1] + half, Math.min(PLAYERS[1] + PLAYERS[3] - half,
                    positions[player].y));
            placeSquare(player, scale);

            if (gamepad.buttonPressed(Gamepad.BUTTON_SOUTH))
                squares[player].setColorMode(ColorList.White());
            else if (gamepad.buttonReleased(Gamepad.BUTTON_SOUTH))
                squares[player].setColorMode(PLAYER_COLORS[player]);
        }
    }

    private String describe(GamepadManager gamepads) {
        StringBuilder builder = new StringBuilder();
        builder.append("Gamepads read through ").append(gamepads.getBackend().name().toLowerCase(Locale.ROOT))
                .append(", rumble option ").append(Math.round(engine().options().get(EngineOptionKeys.RUMBLE) * 100)).append(" %")
                .append(gamepads.isSensorsEnabled() ? ", sensors on" : ", sensors off").append("\n\n");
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
        aimBackground.display();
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

        // A square for each player who has a gamepad; the label of every player, at the place of its square
        GamepadManager gamepads = gamepads();
        for (int player = 0; player < PLAYER_COUNT; ++player) {
            if (gamepads.getPlayerGamepad(player) != null)
                squares[player].display();
            labels[player].display();
        }

        zones.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // The game leaves this scene: nothing rumbles on, the sensors are off again
        GamepadManager gamepads = gamepads();
        gamepads.stopRumble(GamepadManager.ANY_PLAYER);
        gamepads.setSensorsEnabled(false);

        if (info != null) {
            info.unload();
            aimBackground.unload();
            crosshair.unload();
            touchpad.unload();
            for (RectangleRenderer finger : fingers)
                finger.unload();
            for (int player = 0; player < PLAYER_COUNT; ++player) {
                squares[player].unload();
                labels[player].unload();
            }
        }
    }
}
