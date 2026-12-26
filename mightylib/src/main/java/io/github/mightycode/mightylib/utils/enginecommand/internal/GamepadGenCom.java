package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.main.Views;

import io.github.mightycode.mightylib.inputs.EGamepadSensor;
import io.github.mightycode.mightylib.inputs.EGamepadType;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandSyntaxException;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ICommandHandler;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.Option;
import org.json.JSONArray;
import org.json.JSONObject;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.enumOf;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.text;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class GamepadGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "gamepad";

    public GamepadGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Gamepads (shared by all the windows), connect virtual ones, simulate buttons and axes. Changes apply"
                        + " when the inputs of the next tick are computed");
    }

    // The id of a gamepad, completed from the connected ones
    private static ArgumentType<Integer> gamepadId() {
        return new ArgumentType<>() {
            @Override
            public Integer parse(String word, CommandContext context) {
                try {
                    return Integer.parseInt(word);
                } catch (NumberFormatException e) {
                    throw CommandSyntaxException.expected("a gamepad id (see gamepad list)", word);
                }
            }

            @Override
            public Collection<String> complete(String start, CommandContext context) {
                return connectedIds(manager());
            }

            @Override
            public String describe() {
                return "gamepad id";
            }
        };
    }

    private static List<String> connectedIds(GamepadManager manager) {
        List<String> ids = new ArrayList<>();
        for (Gamepad gamepad : manager.getConnectedGamepads())
            ids.add(String.valueOf(gamepad.getId()));
        return ids;
    }

    private static GamepadManager manager() {
        return Views.engine().contexts().getGamepadManager();
    }

    // A handler whose mistakes (unknown gamepad, button or axis) are errors of the command
    private static ICommandHandler guarded(ICommandHandler handler) {
        return context -> {
            try {
                return handler.run(context);
            } catch (IllegalArgumentException e) {
                return CommandResult.error(e.getMessage());
            }
        };
    }

    @Override
    protected void syntax(CommandNode root) {
        ArgumentType<Integer> id = gamepadId();
        ArgumentType<String> buttons = suggest(Gamepad::buttonNames);
        ArgumentType<String> axes = suggest(Gamepad::axisNames);

        root.executes("Connected gamepads (buttons held, axes out of their dead zone) and players",
                        context -> list(manager()))
                .then(literal("list", "The same as gamepad alone").executes(context -> list(manager())))
                .then(literal("connect", "Connect a virtual gamepad (tests, several players with one gamepad), gives its id")
                        .option(Option.of("type", "Model of the gamepad, which gives its labels (VIRTUAL by default)")
                                .value("type", enumOf(EGamepadType.class)))
                        .executes(context -> {
                            Gamepad gamepad = manager().connectVirtual(context.has("type")
                                    ? context.get("type") : EGamepadType.VIRTUAL);
                            if (gamepad == null)
                                return CommandResult.error("All the virtual slots are used");

                            JSONObject data = new JSONObject().put("id", gamepad.getId());
                            return CommandResult.ok("Virtual gamepad " + gamepad.getId() + " connected from the next tick",
                                    data);
                        }))
                .then(literal("disconnect", "Disconnect a virtual gamepad")
                        .then(argument("id", id, "Id of the virtual gamepad").executes(guarded(context -> {
                            int number = context.get("id");
                            manager().disconnectVirtual(gamepad(manager(), number, false));
                            return CommandResult.ok("Virtual gamepad " + number + " disconnected from the next tick",
                                    new JSONObject().put("id", number));
                        }))))
                .then(literal("assign", "Give a player to a gamepad (swapped if taken)")
                        .then(argument("id", id, "Id of the gamepad")
                                .then(argument("player", integer(0, Integer.MAX_VALUE), "Number of the player")
                                        .executes(guarded(context -> {
                                            Gamepad gamepad = gamepad(manager(), context.get("id"), true);
                                            manager().assignPlayer(gamepad, context.get("player"));
                                            return CommandResult.ok(gamepad.toString(), playerData(gamepad));
                                        })))))
                .then(literal("unassign", "Remove the player of a gamepad")
                        .then(argument("id", id, "Id of the gamepad").executes(guarded(context -> {
                            Gamepad gamepad = gamepad(manager(), context.get("id"), true);
                            manager().unassignPlayer(gamepad);
                            return CommandResult.ok(gamepad.toString(), playerData(gamepad));
                        }))))
                .then(literal("autoassign", "Gamepads without player take the lowest free one or not")
                        .then(argument("state", choice("on", "off"),
                                "on: the gamepads plugged without player and the next ones, off: no new one")
                                .executes(context -> {
                                    manager().setAutoAssign(context.get("state").equals("on"));
                                    return CommandResult.ok("Auto assignment " + (manager().isAutoAssign() ? "on" : "off"),
                                            new JSONObject().put("autoAssign", manager().isAutoAssign()));
                                })))
                .then(literal("rumble", "The rumble of every gamepad")
                        .then(literal("scale", "Scale of the rumbles, 0 to 1, until the end (the option"
                                + " mightylib:gamepads.rumble is kept)")
                                .then(argument("scale", decimal(0, 1), "The scale")
                                        .executes("Of every rumble", context -> {
                                            manager().setRumbleScale(context.<Double>get("scale").floatValue());
                                            return CommandResult.ok("Rumble scale " + manager().getRumbleScale(),
                                                    new JSONObject().put("scale", manager().getRumbleScale()));
                                        })
                                        .then(argument("player", integer(0, Integer.MAX_VALUE), "A player, from 0")
                                                .executes("Of one player, times the one of every rumble",
                                                        GamepadGenCom::scalePlayer))))
                        .then(literal("pause", "Every pad silent, the time of the effects stopped (pause of the game)")
                                .executes(context -> {
                                    manager().pauseRumble();
                                    return CommandResult.ok("Rumble paused", new JSONObject().put("rumblePaused", true));
                                }))
                        .then(literal("resume", "The effects play on from where they were").executes(context -> {
                            manager().resumeRumble();
                            return CommandResult.ok("Rumble resumed", new JSONObject().put("rumblePaused", false));
                        })))
                .then(literal("mapping", "Add an SDL_GameControllerDB mapping for an unknown joystick")
                        .then(argument("line", text(), "The mapping line, between quotes")
                                .executes(context -> manager().addMappings(context.get("line"))
                                        ? CommandResult.ok("Mapping added", new JSONObject().put("added", true)) : CommandResult.error("Invalid mapping"))))
                // gamepad ID ... : buttons and axes, -1 to 1 for a stick (y positive downward), 0 to 1 for a trigger
                .then(argument("id", id, "Id of the gamepad, to simulate its buttons and axes or make it rumble")
                        .then(literal("rumble", "Rumble the two motors (low frequency, high frequency) from the next tick")
                                .option(fade())
                                .then(literal("stop", "Stop every effect of the gamepad").executes(guarded(context -> {
                                    int number = context.get("id");
                                    gamepad(manager(), number, true).stopRumble();
                                    return CommandResult.ok("Rumble stopped", new JSONObject().put("id", number));
                                })))
                                .then(argument("low", decimal(0, 1), "Low frequency motor, 0 to 1")
                                        .then(argument("high", decimal(0, 1), "High frequency motor, 0 to 1")
                                                .then(argument("seconds", decimal(0.001, 3600), "Duration")
                                                        .executes(guarded(context -> rumble(context, false)))))))
                        .then(literal("sensors", "Turn the gyroscope and the accelerometer of the gamepad on or off")
                                .then(argument("state", choice("on", "off"), "On or off").executes(guarded(context -> {
                                    Gamepad gamepad = gamepad(manager(), context.get("id"), true);
                                    gamepad.setSensorsEnabled(context.get("state").equals("on"));
                                    return CommandResult.ok("Sensors " + context.get("state") + " from the next tick",
                                            new JSONObject().put("id", gamepad.getId())
                                                    .put("sensors", gamepad.isSensorsEnabled()));
                                }))))
                        .then(literal("led", "Color of the light of the gamepad (DualShock 4, DualSense), 0 to 1")
                                .then(argument("red", decimal(0, 1), "Red")
                                        .then(argument("green", decimal(0, 1), "Green")
                                                .then(argument("blue", decimal(0, 1), "Blue").executes(guarded(context -> {
                                                    Gamepad gamepad = gamepad(manager(), context.get("id"), true);
                                                    if (!gamepad.hasLight())
                                                        return CommandResult.error(gamepad + " has no color light");
                                                    float red = context.<Double>get("red").floatValue();
                                                    float green = context.<Double>get("green").floatValue();
                                                    float blue = context.<Double>get("blue").floatValue();
                                                    gamepad.setLightColor(red, green, blue);
                                                    return CommandResult.ok("Light color set from the next tick",
                                                            new JSONObject().put("id", gamepad.getId()).put("color",
                                                                    new JSONArray().put(red).put(green).put(blue)));
                                                }))))))
                        .then(literal("touch", "Put a finger on a touchpad, x and y from 0 to 1 from the top left")
                                .then(argument("touchpad", integer(0, 7), "Touchpad")
                                        .then(argument("finger", integer(0, 15), "Finger")
                                                .then(argument("x", decimal(0, 1), "x")
                                                        .then(argument("y", decimal(0, 1), "y")
                                                                .executes(guarded(context -> touch(context, 1)))
                                                                .then(argument("ticks", integer(1, Integer.MAX_VALUE),
                                                                        "Number of ticks").executes(guarded(context ->
                                                                        touch(context, context.get("ticks"))))))))))
                        .then(sensorSimulation("gyro", "Simulate the gyroscope, radians per second around x (pitch), y (yaw), z (roll)"))
                        .then(sensorSimulation("accel", "Simulate the accelerometer, meters per second squared"))
                        .then(literal("triggers", "Rumble the motors of the triggers from the next tick")
                                .option(fade())
                                .then(argument("left", decimal(0, 1), "Left trigger, 0 to 1")
                                        .then(argument("right", decimal(0, 1), "Right trigger, 0 to 1")
                                                .then(argument("seconds", decimal(0.001, 3600), "Duration")
                                                        .executes(guarded(context -> rumble(context, true)))))))
                        .then(literal("button", "Press a button during some ticks (1 by default)")
                                .then(argument("button", buttons, "By position: SOUTH, EAST, WEST, NORTH, BACK, GUIDE, START,"
                                        + " LEFT_STICK, RIGHT_STICK, LEFT_SHOULDER, RIGHT_SHOULDER, DPAD_UP, DPAD_DOWN,"
                                        + " DPAD_LEFT, DPAD_RIGHT, MISC_1 to MISC_6, LEFT_PADDLE_1, RIGHT_PADDLE_1,"
                                        + " LEFT_PADDLE_2, RIGHT_PADDLE_2, TOUCHPAD")
                                        .executes(guarded(context -> pressButton(context, 1)))
                                        .then(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks")
                                                .executes(guarded(context -> pressButton(context, context.get("ticks")))))))
                        .then(literal("hold", "Hold a button until it is released")
                                .then(argument("button", buttons, "The button").executes(guarded(context -> {
                                    int button = Gamepad.parseButton(context.get("button"));
                                    int number = context.get("id");
                                    gamepad(manager(), number, true).simulateButton(button, Simulation.UNTIL_RELEASE);
                                    return CommandResult.ok(Gamepad.buttonName(button) + " held from the next tick",
                                            buttonData(number, button, Simulation.UNTIL_RELEASE));
                                }))))
                        .then(literal("release", "Release a button")
                                .then(argument("button", buttons, "The button").executes(guarded(context -> {
                                    int button = Gamepad.parseButton(context.get("button"));
                                    int number = context.get("id");
                                    gamepad(manager(), number, true).simulateButtonRelease(button);
                                    return CommandResult.ok(Gamepad.buttonName(button) + " released from the next tick",
                                            buttonData(number, button, 0));
                                }))))
                        .then(literal("axis", "Set an axis during some ticks, hold it or release it")
                                .then(argument("axis", axes, "LEFT_X, LEFT_Y, RIGHT_X, RIGHT_Y, LEFT_TRIGGER, RIGHT_TRIGGER")
                                        .then(literal("hold", "Hold the axis at a value until it is released")
                                                .then(argument("value", decimal(-1, 1), "Value of the axis")
                                                        .executes(guarded(context -> moveAxis(context, Simulation.UNTIL_RELEASE)))))
                                        .then(literal("release", "Release the axis").executes(guarded(context -> {
                                            int axis = Gamepad.parseAxis(context.get("axis"));
                                            int number = context.get("id");
                                            gamepad(manager(), number, true).simulateAxisRelease(axis);
                                            return CommandResult.ok(Gamepad.axisName(axis) + " released from the next tick",
                                                    new JSONObject().put("id", number).put("axis", Gamepad.axisName(axis))
                                                            .put("ticks", 0));
                                        })))
                                        .then(argument("value", decimal(-1, 1), "Value of the axis")
                                                .executes(guarded(context -> moveAxis(context, 1)))
                                                .then(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks")
                                                        .executes(guarded(context -> moveAxis(context, context.get("ticks")))))))));
    }

    private static CommandResult touch(CommandContext context, int ticks) {
        Gamepad gamepad = gamepad(manager(), context.get("id"), true);
        int touchpad = context.get("touchpad");
        int finger = context.get("finger");
        float x = context.<Double>get("x").floatValue();
        float y = context.<Double>get("y").floatValue();
        gamepad.simulateTouch(touchpad, finger, x, y, ticks);
        return CommandResult.ok("Finger " + finger + " on the touchpad " + touchpad + " from the next tick during "
                + ticks + " tick(s)", new JSONObject().put("id", gamepad.getId()).put("touchpad", touchpad)
                .put("finger", finger).put("x", x).put("y", y).put("ticks", ticks));
    }

    // gamepad ID gyro|accel X Y Z [TICKS]
    private static CommandNode sensorSimulation(String name, String description) {
        return literal(name, description)
                .then(argument("x", decimal(-1000, 1000), "x")
                        .then(argument("y", decimal(-1000, 1000), "y")
                                .then(argument("z", decimal(-1000, 1000), "z")
                                        .executes(guarded(context -> simulateSensor(context, name, 1)))
                                        .then(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks")
                                                .executes(guarded(context -> simulateSensor(context, name,
                                                        context.get("ticks"))))))));
    }

    private static CommandResult simulateSensor(CommandContext context, String sensor, int ticks) {
        Gamepad gamepad = gamepad(manager(), context.get("id"), true);
        float x = context.<Double>get("x").floatValue();
        float y = context.<Double>get("y").floatValue();
        float z = context.<Double>get("z").floatValue();
        if (sensor.equals("gyro"))
            gamepad.simulateGyro(x, y, z, ticks);
        else
            gamepad.simulateAccel(x, y, z, ticks);
        return CommandResult.ok(sensor + " (" + x + ", " + y + ", " + z + ") from the next tick during " + ticks
                + " tick(s)", new JSONObject().put("id", gamepad.getId()).put("sensor", sensor)
                .put("value", new JSONArray().put(x).put(y).put(z)).put("ticks", ticks));
    }

    private static Option fade() {
        return Option.of("fade", "Linear fade to 0 over the last seconds of the effect")
                .value("seconds", decimal(0, 3600));
    }

    private static CommandResult scalePlayer(CommandContext context) {
        int player = context.get("player");
        manager().setRumbleScale(player, context.<Double>get("scale").floatValue());
        float scale = manager().getRumbleScale(player);
        return CommandResult.ok("Rumble scale of the player " + player + ": " + scale,
                new JSONObject().put("player", player).put("scale", scale));
    }

    private static CommandResult rumble(CommandContext context, boolean triggers) {
        Gamepad gamepad = gamepad(manager(), context.get("id"), true);
        float first = context.<Double>get(triggers ? "left" : "low").floatValue();
        float second = context.<Double>get(triggers ? "right" : "high").floatValue();
        float seconds = context.<Double>get("seconds").floatValue();
        float fade = context.has("fade") ? context.<Double>get("fade").floatValue() : 0;
        int handle = triggers ? gamepad.rumbleTriggers(first, second, seconds, fade)
                : gamepad.rumble(first, second, seconds, fade);
        if (handle == 0)
            return CommandResult.error(gamepad + (triggers ? " has no trigger rumble" : " cannot rumble"));

        return CommandResult.ok((triggers ? "Triggers" : "Motors") + " rumble from the next tick during " + seconds
                + " s", new JSONObject().put("id", gamepad.getId()).put("handle", handle)
                .put(triggers ? "left" : "low", first).put(triggers ? "right" : "high", second)
                .put("seconds", seconds).put("fade", fade));
    }

    private static CommandResult pressButton(CommandContext context, int ticks) {
        int button = Gamepad.parseButton(context.get("button"));
        int number = context.get("id");
        gamepad(manager(), number, true).simulateButton(button, ticks);
        return CommandResult.ok(Gamepad.buttonName(button) + " pressed from the next tick during " + ticks + " tick(s)",
                buttonData(number, button, ticks));
    }

    private static CommandResult moveAxis(CommandContext context, int ticks) {
        int axis = Gamepad.parseAxis(context.get("axis"));
        float value = context.<Double>get("value").floatValue();
        int number = context.get("id");
        gamepad(manager(), number, true).simulateAxis(axis, value, ticks);

        String name = Gamepad.axisName(axis);
        JSONObject data = new JSONObject().put("id", number).put("axis", name).put("value", value).put("ticks", ticks);
        if (ticks == Simulation.UNTIL_RELEASE)
            return CommandResult.ok(name + " held at " + value + " from the next tick", data);
        return CommandResult.ok(name + " at " + value + " from the next tick during " + ticks + " tick(s)", data);
    }

    // ticks: Simulation.UNTIL_RELEASE while held, 0 for a release
    private static JSONObject buttonData(int id, int button, int ticks) {
        return new JSONObject().put("id", id).put("button", Gamepad.buttonName(button)).put("ticks", ticks);
    }

    private static JSONObject playerData(Gamepad gamepad) {
        return new JSONObject().put("id", gamepad.getId()).put("player", gamepad.getPlayer());
    }

    private static Gamepad gamepad(GamepadManager manager, int id, boolean mustBeConnected) {
        Gamepad gamepad = manager.getGamepad(id);
        if (gamepad == null || (mustBeConnected && !gamepad.isConnected()))
            throw new IllegalArgumentException("No connected gamepad " + id + ", write -> gamepad list <-");

        return gamepad;
    }

    private CommandResult list(GamepadManager manager) {
        JSONArray gamepads = new JSONArray();
        for (Gamepad gamepad : manager.getConnectedGamepads())
            gamepads.put(describe(gamepad));

        JSONArray players = new JSONArray();
        JSONArray lost = new JSONArray();
        for (int player = 0; player < manager.getPlayerSlots(); ++player) {
            Gamepad gamepad = manager.getPlayerGamepad(player);
            players.put(gamepad == null ? JSONObject.NULL : gamepad.getId());
            if (manager.isGamepadLost(player))
                lost.put(player);
        }

        JSONObject data = new JSONObject()
                .put("gamepads", gamepads)
                .put("players", players)
                .put("lostPlayers", lost)
                .put("autoAssign", manager.isAutoAssign())
                .put("rumbleScale", manager.getRumbleScale())
                .put("rumblePaused", manager.isRumblePaused())
                .put("source", source(manager));

        return CommandResult.ok(manager.getConnectedGamepads().size() + " connected gamepad(s) (read through "
                + source(manager) + "), state of the current tick"
                + (lost.isEmpty() ? "" : "; lost their gamepad: player " + lost.join(", ")), data);
    }

    // sdl, glfw or none
    private static String source(GamepadManager manager) {
        return manager.getBackend().name().toLowerCase(Locale.ROOT);
    }

    private static JSONArray vector(Vector3f vector) {
        return new JSONArray().put(round(vector.x)).put(round(vector.y)).put(round(vector.z));
    }

    private static double round(float value) {
        return Math.round(value * 1000) / 1000.0;
    }

    private static JSONObject describe(Gamepad gamepad) {
        JSONObject data = new JSONObject()
                .put("id", gamepad.getId())
                .put("name", gamepad.getName())
                .put("guid", gamepad.getGuid())
                .put("mapped", gamepad.isMapped())
                .put("virtual", gamepad.isVirtual())
                .put("player", gamepad.getPlayer())
                .put("type", gamepad.getType().name())
                .put("rumble", gamepad.canRumble())
                .put("triggerRumble", gamepad.canRumbleTriggers());

        data.put("gyro", gamepad.hasSensor(EGamepadSensor.GYRO))
                .put("accel", gamepad.hasSensor(EGamepadSensor.ACCEL))
                .put("sensors", gamepad.isSensorsEnabled());
        if (gamepad.hasSensor(EGamepadSensor.GYRO) || gamepad.hasSensor(EGamepadSensor.ACCEL)) {
            Vector3f vector = new Vector3f();
            data.put("gyroSpeed", vector(gamepad.getGyro(vector)))
                    .put("gyroDelta", vector(gamepad.getGyroDelta(vector)))
                    .put("acceleration", vector(gamepad.getAccel(vector)));
        }

        data.put("light", gamepad.hasLight());
        Vector3f color = new Vector3f();
        if (gamepad.getLightColor(color))
            data.put("lightColor", vector(color));
        if (gamepad.touchpads() > 0) {
            JSONArray touchpads = new JSONArray();
            for (int pad = 0; pad < gamepad.touchpads(); ++pad) {
                JSONArray down = new JSONArray();
                for (int finger = 0; finger < gamepad.touchpadFingers(pad); ++finger) {
                    if (gamepad.getTouchpadFinger(pad, finger, color))
                        down.put(new JSONObject().put("finger", finger).put("place", vector(color)));
                }
                touchpads.put(new JSONObject().put("fingers", gamepad.touchpadFingers(pad)).put("down", down));
            }
            data.put("touchpads", touchpads);
        }

        // Output of the tick, after the scale, the pause and the focus
        if (gamepad.canRumble() || gamepad.canRumbleTriggers()) {
            data.put("rumbleOutput", new JSONObject()
                    .put("low", round(gamepad.getRumbleLow()))
                    .put("high", round(gamepad.getRumbleHigh()))
                    .put("leftTrigger", round(gamepad.getRumbleLeftTrigger()))
                    .put("rightTrigger", round(gamepad.getRumbleRightTrigger())));
        }

        // What is printed on the face buttons of this model
        JSONObject labels = new JSONObject();
        for (int button = Gamepad.BUTTON_SOUTH; button <= Gamepad.BUTTON_NORTH; ++button)
            labels.put(Gamepad.buttonName(button), gamepad.buttonLabel(button).name());
        data.put("labels", labels);

        JSONArray buttons = new JSONArray();
        for (int button = 0; button < Gamepad.BUTTONS; ++button) {
            if (gamepad.getButton(button))
                buttons.put(Gamepad.buttonName(button));
        }
        data.put("buttons", buttons);

        JSONObject axes = new JSONObject();
        for (int axis = 0; axis < Gamepad.AXES; ++axis) {
            float value = gamepad.getAxis(axis);
            if (value != 0)
                axes.put(Gamepad.axisName(axis), Math.round(value * 1000) / 1000.0);
        }
        data.put("axes", axes);

        return data;
    }
}
