package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;

import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.ControlChange;
import io.github.mightycode.mightylib.inputs.ControlConflict;
import io.github.mightycode.mightylib.inputs.ControlUse;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.EControlStatus;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputNames;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.IPlayerInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ArgumentType;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandCondition;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandContext;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandSyntaxException;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.ICommandHandler;
import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.choice;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.decimal;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.integer;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.suggest;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.Arguments.text;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.argument;
import static io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode.literal;

public final class InputGenCom extends BaseCommand {
    public static final String COMMAND_NAME = "input";

    private static final List<String> MOUSE_BUTTONS = Arrays.asList("left", "right", "middle");

    public InputGenCom() {
        super(ListGeneralCommand.Id(COMMAND_NAME), ECommandLevel.DEV,
                "Simulate inputs of the target window (actions, axes, mouse, keyboard, text), applied when the inputs of"
                        + " the next tick are computed; without window, the actions and axes only");
    }

    // "No window" when the engine has windows but no main window: no inputs to simulate (those of the engine without
    // window exist only when it has no window at all)
    private static CommandCondition hasInputs() {
        return CommandCondition.check(context -> {
            // No view (the commands used without engine): nothing to check here, the command answers for itself
            IView view = Views.currentOrNull();
            return view == null || view.engine().inputs() != null;
        }, CommandCondition.NO_WINDOW);
    }

    // Those of the target window; without window, those of the engine (actions and axes only)
    private static IInputManager inputManager() {
        Engine engine = Views.engine();
        if (engine.contexts().getMainWindow() == null) {
            IInputManager inputs = engine.inputs();
            if (inputs == null)
                throw new IllegalStateException("No inputs: the engine is not started");
            return inputs;
        }
        return engine.targetWindow().getInputManager();
    }

    // A handler whose mistakes (unknown key or button...) are errors of the command
    private static ICommandHandler guarded(ICommandHandler handler) {
        return context -> {
            try {
                return handler.run(context);
            } catch (IllegalArgumentException e) {
                return CommandResult.error(e.getMessage());
            }
        };
    }

    // The end of a GLFW_KEY_ name (ENTER, A, LEFT_SHIFT...) or the GLFW number of the key
    private static ArgumentType<Integer> keyType() {
        return new ArgumentType<>() {
            @Override
            public Integer parse(String word, CommandContext context) {
                try {
                    return KeyboardManager.parseKey(word);
                } catch (IllegalArgumentException e) {
                    throw CommandSyntaxException.expected("a key (the end of a GLFW_KEY_ name like ENTER, A, LEFT_SHIFT, or a number)", word);
                }
            }

            @Override
            public Collection<String> complete(String start, CommandContext context) {
                return KeyboardManager.keyNames();
            }

            @Override
            public String describe() {
                return "key";
            }
        };
    }

    // left, right, middle or the GLFW number of the button
    private static ArgumentType<Integer> mouseButtonType() {
        return new ArgumentType<>() {
            @Override
            public Integer parse(String word, CommandContext context) {
                try {
                    return parseButton(word);
                } catch (IllegalArgumentException e) {
                    throw CommandSyntaxException.expected("a mouse button (left, right, middle or a number)", word);
                }
            }

            @Override
            public Collection<String> complete(String start, CommandContext context) {
                return MOUSE_BUTTONS;
            }

            @Override
            public String describe() {
                return "mouse button";
            }
        };
    }

    @Override
    protected void syntax(CommandNode root) {
        // The actions and axes by their full identifier, or their path alone (accepted when unique), checked when run
        ArgumentType<String> actions = suggest(() -> actionNames(inputManager()));
        ArgumentType<String> axes = suggest(() -> axisNames(inputManager()));
        ArgumentType<Integer> key = keyType();
        ArgumentType<Integer> button = mouseButtonType();
        ArgumentType<String> schemes = suggest(() -> schemeNames(inputManager()));
        ArgumentType<String> remappable = suggest(InputGenCom::remappableNames);
        ArgumentType<String> groups = suggest(() -> {
            List<String> names = schemeNames(inputManager());
            inputManager().registry().gamepadGroups().forEach(group -> names.add(group.toString()));
            return names;
        });

        // Without window: the actions and axes only (no keyboard, mouse nor text to simulate)
        root.requires(hasInputs())
                .then(literal("list", "List the actions with their id, then the axes")
                        .executes(context -> list(inputManager())))
                .then(literal("state", "Inputs seen by the current tick (mouse, keys, text, actions, those of each player)")
                        .executes(context -> state(inputManager())))
                .then(literal("bindings", "List the inputs of the actions and their labels, by scheme and for the gamepads")
                        .executes(guarded(context -> bindings(inputManager(), null)))
                        .then(argument("action", actions, "Name or id of an action")
                                .executes("List the inputs of an action", guarded(context ->
                                        bindings(inputManager(), findDeclared(context.get("action")))))))
                // The inputs the player chooses, with the rules of a choice (engine.controls)
                .then(literal("bind", "Give an input to an action the player can change, as they do")
                        .then(argument("action", remappable, "Name or id of an action the player can change")
                                .then(argument("group", groups, "Name or id of a scheme, gamepads, or gamepads/0 for a player")
                                        .then(argument("number", integer(1, Integer.MAX_VALUE),
                                                "The input to replace, from 1 (input bindings); the next number adds one")
                                                .then(argument("input", text(), "key:X, button:SOUTH, axis:LEFT_X:NEGATIVE...")
                                                        .executes(guarded(InputGenCom::bind)))))))
                .then(literal("unbind", "Take an input from an action the player can change")
                        .then(argument("action", remappable, "Name or id of an action the player can change")
                                .then(argument("group", groups, "Name or id of a scheme, gamepads, or gamepads/0 for a player")
                                        .then(argument("number", integer(1, Integer.MAX_VALUE), "The input, from 1")
                                                .executes(guarded(InputGenCom::unbind))))))
                .then(literal("reset", "Give the actions the inputs of the game back")
                        .executes(guarded(context -> changed(Views.engine().controls().resetAll(), null, null)))
                        .then(argument("action", remappable, "Name or id of an action the player can change")
                                .executes("Give an action the inputs of the game back, with the rules of a choice",
                                        guarded(context -> {
                                            InputAction action = findDeclared(context.get("action"));
                                            return changed(Views.engine().controls().reset(action), action, null);
                                        }))))
                .then(literal("conflicts", "List the inputs that several actions have though none of them shares it")
                        .executes(context -> conflicts()))
                .then(literal("press", "Press an action during ticks (1 by default)")
                        .then(pressAction(actions)))
                .then(literal("hold", "Press an action until it is released")
                        .then(withPlayer(argument("action", actions, "Name or id of an action"), context ->
                                press(context, Simulation.UNTIL_RELEASE))))
                .then(literal("release", "Release a held action")
                        .then(withPlayer(argument("action", actions, "Name or id of an action"), InputGenCom::release)))
                .then(literal("players", "List the schemes of the keyboard and the mouse and the gamepads with their player")
                        .executes(context -> players(inputManager())))
                .then(literal("assign", "Give a scheme to a player (gamepad assign: a gamepad)")
                        .then(argument("scheme", schemes, "Name or id of a scheme")
                                .then(literal("none", "Nobody has the scheme").executes(guarded(context ->
                                        assign(context, InputPlayers.NO_PLAYER))))
                                .then(argument("player", integer(0, Integer.MAX_VALUE), "Number of the player")
                                        .executes(guarded(context -> assign(context, context.get("player")))))))
                // Mouse : positions in window pixels, origin at the top left (like screenshots)
                .then(literal("mouse", "Move the cursor (kept until the real cursor moves), or hold and release a button")
                        .requires(CommandCondition.window())
                        .then(literal("hold", "Hold a button (drag)")
                                .executes(guarded(context -> holdButton(GLFW.GLFW_MOUSE_BUTTON_LEFT, true)))
                                .then(argument("button", button, "left, right, middle or a number")
                                        .executes(guarded(context -> holdButton(context.get("button"), true)))))
                        .then(literal("release", "Release a button")
                                .executes(guarded(context -> holdButton(GLFW.GLFW_MOUSE_BUTTON_LEFT, false)))
                                .then(argument("button", button, "left, right, middle or a number")
                                        .executes(guarded(context -> holdButton(context.get("button"), false)))))
                        .then(argument("x", decimal(), "Pixels of the window, from the left")
                                .then(argument("y", decimal(), "Pixels of the window, from the top")
                                        .executes("Move the cursor", guarded(context -> {
                                            float x = context.<Double>get("x").floatValue();
                                            float y = context.<Double>get("y").floatValue();
                                            inputManager().getMouseManager().simulateMove(x, y);
                                            return CommandResult.ok("Cursor at (" + x + ", " + y
                                                    + ") from the next tick, until the real cursor moves");
                                        })))))
                .then(literal("click", "Click (one tick), after moving the cursor if x y are given")
                        .requires(CommandCondition.window())
                        .executes(guarded(context -> click(GLFW.GLFW_MOUSE_BUTTON_LEFT, null, null)))
                        .then(argument("x", decimal(), "Pixels of the window, from the left")
                                .then(argument("y", decimal(), "Pixels of the window, from the top")
                                        .executes("Click the left button at a position", guarded(context -> click(
                                                GLFW.GLFW_MOUSE_BUTTON_LEFT, context.<Double>get("x").floatValue(),
                                                context.<Double>get("y").floatValue())))))
                        .then(argument("button", choice("left", "right", "middle"), "The button")
                                .executes(guarded(context -> click(parseButton(context.get("button")), null, null)))
                                .then(argument("x", decimal(), "Pixels of the window, from the left")
                                        .then(argument("y", decimal(), "Pixels of the window, from the top")
                                                .executes("Click a button at a position", guarded(context -> click(
                                                        parseButton(context.get("button")),
                                                        context.<Double>get("x").floatValue(),
                                                        context.<Double>get("y").floatValue())))))))
                .then(literal("scroll", "Scroll, positive y is up")
                        .requires(CommandCondition.window())
                        .then(argument("y", decimal(), "Vertical scroll")
                                .executes(guarded(context -> scroll(context.<Double>get("y").floatValue(), 0)))
                                .then(argument("x", decimal(), "Horizontal scroll")
                                        .executes(guarded(context -> scroll(context.<Double>get("y").floatValue(),
                                                context.<Double>get("x").floatValue()))))))
                // Keyboard
                .then(literal("key", "Press a key during ticks (1 by default), hold it or release it")
                        .requires(CommandCondition.window())
                        .then(literal("hold", "Hold a key until it is released")
                                .then(argument("key", key, "The key").executes(guarded(context -> {
                                    int code = context.get("key");
                                    inputManager().getKeyboardManager().simulateKey(code, Simulation.UNTIL_RELEASE);
                                    return CommandResult.ok("Key " + KeyboardManager.keyName(code) + " held from the next tick");
                                }))))
                        .then(literal("release", "Release a held key")
                                .then(argument("key", key, "The key").executes(guarded(context -> {
                                    int code = context.get("key");
                                    inputManager().getKeyboardManager().simulateKeyRelease(code);
                                    return CommandResult.ok("Key " + KeyboardManager.keyName(code) + " released from the next tick");
                                }))))
                        .then(argument("key", key, "The end of a GLFW_KEY_ name (ENTER, BACKSPACE, A, LEFT_SHIFT...) or a number")
                                .executes(guarded(context -> pressKey(context.get("key"), 1)))
                                .then(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks")
                                        .executes(guarded(context -> pressKey(context.get("key"), context.get("ticks")))))))
                .then(literal("text", "Type a text, read by KeyboardManager.getTypedText() at the next tick")
                        .requires(CommandCondition.window())
                        .then(argument("text", text(), "The text, between quotes if it has spaces")
                                .executes(guarded(context -> {
                                    String typed = context.get("text");
                                    inputManager().getKeyboardManager().simulateText(typed);
                                    return CommandResult.ok(typed.length() + " character(s) typed at the next tick");
                                }))))
                // Axes : replace the bindings of the axis (LOOK_X...)
                .then(literal("axis", "Set an axis during ticks (1 by default), replacing its bindings, hold it or release it")
                        .then(argument("axis", axes, "Name or id of an axis")
                                .then(literal("hold", "Hold the axis at a value until it is released")
                                        .then(withPlayer(argument("value", decimal(), "Value of the axis"), context ->
                                                moveAxis(context, Simulation.UNTIL_RELEASE))))
                                .then(withPlayer(literal("release", "Release the axis"), context -> {
                                    InputAxis axis = findAxis(inputManager(), context.get("axis"));
                                    player(context).simulateAxisRelease(axis);
                                    return CommandResult.ok(axis + " released from the next tick" + forPlayer(context));
                                }))
                                .then(argument("value", decimal(), "Value of the axis")
                                        .executes(guarded(context -> moveAxis(context, 1)))
                                        .then(withPlayer(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks"),
                                                context -> moveAxis(context, context.get("ticks")))))))
                // Shortcut : input ACTION [ticks] [player]
                .then(pressAction(actions));
    }

    // <action> [ticks] [player]: press an action (after "press", or directly)
    private static CommandNode pressAction(ArgumentType<String> actions) {
        return argument("action", actions, "Name (case insensitive) or id of an action")
                .executes("Press the action during one tick", guarded(context -> press(context, 1)))
                .then(withPlayer(argument("ticks", integer(1, Integer.MAX_VALUE), "Number of ticks"),
                        context -> press(context, context.get("ticks"))));
    }

    // The node run as it is (player 0), or followed by the number of a player
    private static CommandNode withPlayer(CommandNode node, ICommandHandler handler) {
        return node.executes(guarded(handler))
                .then(argument("player", integer(0, Integer.MAX_VALUE), "Number of the player, 0 by default")
                        .executes(guarded(handler)));
    }

    // The player the simulation is for
    private static IPlayerInputs player(CommandContext context) {
        return inputManager().player(context.getOr("player", 0));
    }

    // Said only when the player was typed
    private static String forPlayer(CommandContext context) {
        return context.has("player") ? " for the player " + context.get("player") : "";
    }

    private static CommandResult holdButton(int button, boolean hold) {
        MouseManager mouseManager = inputManager().getMouseManager();
        if (hold)
            mouseManager.simulateButton(button, Simulation.UNTIL_RELEASE);
        else
            mouseManager.simulateButtonRelease(button);

        return CommandResult.ok("Mouse button " + button + (hold ? " held" : " released") + " from the next tick");
    }

    // x and y null: the cursor is not moved
    private static CommandResult click(int button, Float x, Float y) {
        MouseManager mouseManager = inputManager().getMouseManager();
        if (x != null && y != null)
            mouseManager.simulateMove(x, y);

        mouseManager.simulateButton(button, 1);

        return CommandResult.ok("Mouse button " + button + " clicked at the next tick");
    }

    private static CommandResult scroll(float y, float x) {
        inputManager().getMouseManager().simulateScroll(x, y);

        return CommandResult.ok("Scroll (" + x + ", " + y + ") at the next tick");
    }

    private static CommandResult pressKey(int key, int ticks) {
        inputManager().getKeyboardManager().simulateKey(key, ticks);

        return CommandResult.ok("Key " + KeyboardManager.keyName(key) + " pressed from the next tick during " + ticks + " tick(s)");
    }

    private static InputAxis findAxis(IInputManager inputManager, String name) {
        List<AxisInput> matches = inputManager.matchAxes(name);
        if (matches.size() != 1)
            throw new IllegalArgumentException(notFound("axis", name,
                    matches.stream().map(axis -> axis.axis().toString()).collect(Collectors.toList())).getMessage());

        return matches.get(0).axis();
    }

    private static CommandResult moveAxis(CommandContext context, int ticks) {
        InputAxis axis = findAxis(inputManager(), context.get("axis"));
        float value = context.<Double>get("value").floatValue();
        player(context).simulateAxis(axis, value, ticks);

        if (ticks == Simulation.UNTIL_RELEASE)
            return CommandResult.ok(axis + " held at " + value + " from the next tick" + forPlayer(context));
        return CommandResult.ok(axis + " at " + value + " from the next tick during " + ticks + " tick(s)" + forPlayer(context));
    }

    private static InputAction findAction(String name) {
        List<ActionInput> matches = inputManager().matchActions(name);
        if (matches.size() != 1)
            throw new IllegalArgumentException(notFound("action", name,
                    matches.stream().map(action -> action.action().toString()).collect(Collectors.toList())).getMessage());

        return matches.get(0).action();
    }

    private static CommandResult press(CommandContext context, int ticks) {
        InputAction action = findAction(context.get("action"));
        player(context).simulatePress(action, ticks);

        // The command that releases it names the same player
        String released = action + (context.has("player") ? " " + context.get("player") : "");
        return CommandResult.ok(action + " pressed from the next tick" + (ticks == Simulation.UNTIL_RELEASE
                ? " until -> input release " + released + " <-"
                : " during " + ticks + " tick(s)" + forPlayer(context)));
    }

    private static CommandResult release(CommandContext context) {
        InputAction action = findAction(context.get("action"));
        player(context).simulateRelease(action);

        return CommandResult.ok(action + " released from the next tick" + forPlayer(context));
    }

    private static InputScheme findScheme(String name) {
        List<InputScheme> matches = inputManager().registry().matchSchemes(name);
        if (matches.isEmpty())
            throw new IllegalArgumentException("Unknown scheme ->" + name + "<-, write -> input players <- to list them");
        if (matches.size() > 1)
            throw new IllegalArgumentException("Ambiguous scheme ->" + name + "<-, write the full identifier : "
                    + matches.stream().map(InputScheme::toString).collect(Collectors.joining(", ")));

        return matches.get(0);
    }

    private static InputGroup findGroup(String name) {
        List<InputGroup> gamepads = inputManager().registry().gamepadGroups();
        for (InputGroup group : gamepads) {
            if (name.equals(group.toString()))
                return group;
        }
        if (name.startsWith(InputGroup.GAMEPADS.toString()))
            throw new IllegalArgumentException("Unknown group ->" + name + "<-, the gamepads are "
                    + gamepads.stream().map(InputGroup::toString).collect(Collectors.joining(", ")));
        return inputManager().registry().group(findScheme(name));
    }

    // Also an action without input yet
    private static InputAction findDeclared(String name) {
        List<InputAction> matches = inputManager().registry().matchActions(name);
        if (matches.size() != 1)
            throw new IllegalArgumentException(notFound("action", name,
                    matches.stream().map(InputAction::toString).collect(Collectors.toList())).getMessage());

        return matches.get(0);
    }

    private static CommandResult bind(CommandContext context) {
        InputAction action = findDeclared(context.get("action"));
        InputGroup group = findGroup(context.get("group"));
        int index = index(context, action, group, true);
        ControlChange change = Views.engine().controls().choose(action, group, index, Bindings.parse(context.get("input")));
        return changed(change, action, group);
    }

    private static CommandResult unbind(CommandContext context) {
        InputAction action = findDeclared(context.get("action"));
        InputGroup group = findGroup(context.get("group"));
        int index = index(context, action, group, false);
        return changed(Views.engine().controls().remove(action, group, index), action, group);
    }

    // From the number typed; the first free one adds an input
    private static int index(CommandContext context, InputAction action, InputGroup group, boolean canAdd) {
        Controls controls = Views.engine().controls();
        // Before the number: an action the player cannot change has none
        controls.option(action);
        int number = context.get("number");
        int count = controls.entries(action, group).size();
        if (number > (canAdd ? count + 1 : count))
            throw new IllegalArgumentException(action + " has " + count + " input(s) to change in " + group);

        return number - 1;
    }

    // A choice that changes nothing because it is refused is an error, with its reason. action, group: null for all
    private static CommandResult changed(ControlChange change, InputAction action, InputGroup group) {
        JSONObject data = new JSONObject().put("status", change.status().name()).put("others", usesData(change.others()));
        if (action != null)
            data.put("action", action.toString());
        if (group != null)
            data.put("group", group.toString()).put("inputs", inputsData(
                    Views.engine().controls().entries(action, group)));

        String message = change.message(inputManager());
        boolean isError = !change.isDone() && change.status() != EControlStatus.UNCHANGED;
        return isError ? CommandResult.error(message, data) : CommandResult.ok(message, data);
    }

    private static JSONArray inputsData(List<IAction> entries) {
        JSONArray data = new JSONArray();
        for (IAction entry : entries)
            data.put(Bindings.format(entry));
        return data;
    }

    // input: the one it has now, null when it lost it
    private static JSONArray usesData(List<ControlUse> uses) {
        JSONArray data = new JSONArray();
        for (ControlUse use : uses) {
            JSONObject one = new JSONObject().put("group", use.group().toString())
                    .put("input", use.entry() == null ? JSONObject.NULL : Bindings.format(use.entry()));
            if (use.action() != null)
                one.put("action", use.action().toString());
            else
                one.put("axis", use.axis().toString());
            data.put(one);
        }
        return data;
    }

    private static CommandResult conflicts() {
        StringBuilder lines = new StringBuilder();
        JSONArray conflicts = new JSONArray();
        for (ControlConflict conflict : Views.engine().controls().conflicts()) {
            String input = Bindings.format(conflict.entry());
            lines.append(lines.length() == 0 ? "" : "\n").append(input).append(": ").append(conflict.uses().stream()
                    .map(use -> use.name() + " (" + use + ")").collect(Collectors.joining(", ")));
            conflicts.put(new JSONObject().put("input", input).put("uses", usesData(conflict.uses())));
        }
        return CommandResult.ok(lines.length() == 0 ? "No conflict" : lines.toString(),
                new JSONObject().put("conflicts", conflicts));
    }

    // Applied at once, as gamepad assign
    private static CommandResult assign(CommandContext context, int player) {
        IInputManager inputManager = inputManager();
        InputScheme scheme = findScheme(context.get("scheme"));
        if (player == InputPlayers.NO_PLAYER)
            inputManager.players().unassign(scheme);
        else
            inputManager.players().assign(scheme, player);

        return CommandResult.ok(scheme + (player == InputPlayers.NO_PLAYER ? " without player" : " to the player " + player),
                schemeData(inputManager.players(), scheme));
    }

    // player: null when nobody has the device
    private static JSONObject schemeData(InputPlayers players, InputScheme scheme) {
        return new JSONObject().put("scheme", scheme.toString()).put("player", playerData(players.playerOf(scheme)));
    }

    private static Object playerData(int player) {
        return player == InputPlayers.NO_PLAYER ? JSONObject.NULL : player;
    }

    private static CommandResult players(IInputManager inputManager) {
        InputPlayers players = inputManager.players();
        JSONArray schemes = new JSONArray();
        for (InputScheme scheme : inputManager.registry().getSchemes())
            schemes.put(schemeData(players, scheme));

        // Without window: no gamepad
        JSONArray gamepads = new JSONArray();
        if (players.gamepads() != null) {
            for (Gamepad gamepad : players.gamepads().getConnectedGamepads())
                gamepads.put(new JSONObject().put("id", gamepad.getId()).put("name", gamepad.getName())
                        .put("player", playerData(players.playerOf(gamepad))));
        }

        return CommandResult.ok(schemes.length() + " scheme(s) and " + gamepads.length() + " gamepad(s) with their player",
                new JSONObject().put("schemes", schemes).put("gamepads", gamepads));
    }

    // The players with a device, and those already read or simulated (a player without device can be simulated)
    private static SortedSet<Integer> knownPlayers(IInputManager inputManager) {
        SortedSet<Integer> known = new TreeSet<>();
        InputPlayers players = inputManager.players();
        for (InputScheme scheme : inputManager.registry().getSchemes())
            known.add(players.playerOf(scheme));
        if (players.gamepads() != null) {
            for (Gamepad gamepad : players.gamepads().getConnectedGamepads())
                known.add(players.playerOf(gamepad));
        }
        for (IPlayerInputs player : inputManager.playerViews())
            known.add(player.player());
        known.remove(InputPlayers.NO_PLAYER);
        return known;
    }

    // Unknown name, or a path shared by several namespaces
    private static CommandResult notFound(String kind, String name, List<String> candidates) {
        if (candidates.isEmpty())
            return CommandResult.error("Unknown " + kind + " ->" + name + "<-, write -> input list <- to list them");

        return CommandResult.error("Ambiguous " + kind + " ->" + name + "<-, write the full identifier : " + String.join(", ", candidates));
    }

    // Identifiers of the bound actions and axes, sorted
    private static CommandResult list(IInputManager inputManager) {
        JSONObject data = new JSONObject();

        JSONArray actions = new JSONArray();
        inputManager.getActions().stream().map(action -> action.action().toString()).sorted().forEach(actions::put);
        data.put("actions", actions);

        JSONArray axes = new JSONArray();
        inputManager.getAxes().stream().map(axis -> axis.axis().toString()).sorted().forEach(axes::put);
        data.put("axes", axes);

        return CommandResult.ok("Bound actions and axes (full identifier, or path alone when unique)", data);
    }

    // action: null for every bound one
    private static CommandResult bindings(IInputManager inputManager, InputAction action) {
        List<InputAction> shown = new ArrayList<>();
        if (action != null) {
            shown.add(action);
        } else {
            for (ActionInput bound : inputManager.getActions())
                shown.add(bound.action());
            shown.sort(Comparator.comparing(InputAction::identifier));
        }

        IInputNames names = inputManager.names();
        Controls controls = Views.engine().controls();

        StringBuilder lines = new StringBuilder();
        JSONArray actions = new JSONArray();
        for (InputAction one : shown) {
            ActionBindings bindings = inputManager.bindings(one);
            if (lines.length() > 0)
                lines.append('\n');
            boolean isRemappable = controls.isRemappable(one);
            boolean isChanged = isRemappable && !controls.isDefault(one);
            List<String> sets = inputManager.registry().sets(one).stream().map(ActionSet::toString)
                    .collect(Collectors.toList());
            lines.append(one).append(about(isRemappable, isChanged, sets)).append(':');

            JSONObject schemes = new JSONObject();
            for (InputScheme scheme : bindings.schemes())
                schemes.put(scheme.toString(), entriesData(bindings.entries(scheme), names, scheme.toString(),
                        imposed(controls, one, InputGroup.of(scheme)), lines));
            JSONObject data = new JSONObject().put("id", one.toString()).put("remappable", isRemappable)
                    .put("changed", isChanged).put("sets", new JSONArray(sets)).put("schemes", schemes);
            // "gamepads" is always there, "gamepads/0" for a player who has their own
            data.put(InputGroup.GAMEPADS.toString(), gamepadsData(controls, one, bindings, InputGroup.GAMEPADS, names, lines));
            for (InputGroup group : bindings.groups()) {
                if (group.player() != InputPlayers.NO_PLAYER)
                    data.put(group.toString(), gamepadsData(controls, one, bindings, group, names, lines));
            }
            actions.put(data.put("others", othersData(bindings.others(), names, lines)));
            if (bindings.binding() == null)
                lines.append(" no input");
        }
        return CommandResult.ok(lines.length() == 0 ? "No action is bound" : lines.toString(),
                new JSONObject().put("actions", actions));
    }

    private static JSONArray gamepadsData(Controls controls, InputAction action, ActionBindings bindings,
                                          InputGroup group, IInputNames names, StringBuilder lines) {
        return entriesData(bindings.entries(group), names, group.toString(), imposed(controls, action, group), lines);
    }

    // " (remappable, changed; game:driving)", empty for an action the player cannot change without set
    private static String about(boolean isRemappable, boolean isChanged, List<String> sets) {
        String state = isRemappable ? "remappable" + (isChanged ? ", changed" : "") : "";
        String parts = Stream.of(state, String.join(", ", sets)).filter(part -> !part.isEmpty())
                .collect(Collectors.joining("; "));
        return parts.isEmpty() ? "" : " (" + parts + ")";
    }

    // The inputs that stay in an action the player can change; empty for the others, that keep all of theirs
    private static List<String> imposed(Controls controls, InputAction action, InputGroup group) {
        // The code may have bound the action in another scheme (IInputManager.init)
        if (!controls.isRemappable(action) || !controls.groups(action).contains(group))
            return List.of();
        return controls.imposed(action, group).stream().map(Bindings::format).collect(Collectors.toList());
    }

    // The entries of a group, added to the line of their action
    private static JSONArray entriesData(List<IAction> entries, IInputNames names, String group, List<String> imposed,
                                         StringBuilder line) {
        JSONArray data = new JSONArray();
        for (IAction entry : entries) {
            String input = Bindings.format(entry);
            String label = entry.text(names);
            boolean isImposed = imposed.contains(input);
            line.append(data.isEmpty() ? " [" + group + "] " : ", ").append(input).append(" (").append(label)
                    .append(isImposed ? ", imposed)" : ")");
            data.put(new JSONObject().put("input", input).put("label", label).put("imposed", isImposed));
        }
        return data;
    }

    // The entries the engine cannot write: their label alone, "" when the game gives none
    private static JSONArray othersData(List<IAction> others, IInputNames names, StringBuilder line) {
        JSONArray data = new JSONArray();
        for (IAction other : others) {
            String label = other.text(names);
            line.append(data.isEmpty() ? " [others] " : ", ").append(label.isEmpty() ? "without name" : label);
            data.put(new JSONObject().put("label", label));
        }
        return data;
    }

    // Inputs seen by the current tick
    private static CommandResult state(IInputManager inputManager) {
        MouseManager mouse = inputManager.getMouseManager();
        KeyboardManager keyboard = inputManager.getKeyboardManager();
        JSONObject data = new JSONObject();
        // Without window: the actions and axes only
        if (mouse != null)
            data.put("mouse", mouseState(mouse));
        if (keyboard != null) {
            JSONArray keys = new JSONArray();
            for (int key = 0; key <= GLFW.GLFW_KEY_LAST; ++key) {
                if (keyboard.getKeyState(key))
                    keys.put(KeyboardManager.keyName(key));
            }
            data.put("keys", keys);
            data.put("text", keyboard.getTypedText());
        }

        data.put("actions", heldActions(inputManager, inputManager));
        data.put("lastDevice", deviceData(inputManager.lastDevice()));

        JSONObject players = new JSONObject();
        for (int player : knownPlayers(inputManager))
            players.put(String.valueOf(player), new JSONObject()
                    .put("actions", heldActions(inputManager, inputManager.player(player)))
                    .put("lastDevice", deviceData(inputManager.player(player).lastDevice())));
        data.put("players", players);

        JSONObject axes = new JSONObject();
        for (AxisInput axis : inputManager.getAxes()) {
            float value = inputManager.getAxis(axis.axis());
            if (value != 0)
                axes.put(axis.axis().toString(), value);
        }
        data.put("axes", axes);

        return CommandResult.ok("Inputs of the current tick (mouse position in virtual coordinates)", data);
    }

    // The scheme, or the slot of the gamepad; null without device
    private static Object deviceData(IInputDevice device) {
        if (device == null)
            return JSONObject.NULL;
        return device instanceof Gamepad ? "gamepad " + ((Gamepad) device).getId() : device.toString();
    }

    // Read by the readings: those without player, or those of a player
    private static JSONArray heldActions(IInputManager inputManager, IInputs readings) {
        JSONArray actions = new JSONArray();
        for (ActionInput action : inputManager.getActions()) {
            if (readings.getState(action.action()))
                actions.put(action.action().toString());
        }
        return actions;
    }

    private static JSONObject mouseState(MouseManager mouse) {
        JSONObject mouseData = new JSONObject();
        mouseData.put("position", new JSONArray().put(mouse.posX()).put(mouse.posY()));
        mouseData.put("simulated", mouse.isCursorSimulated());
        // Asked by the game, a screen or the console (shown or captured), then what GLFW really does (no capture during
        // the tests)
        mouseData.put("cursorShown", mouse.isCursorShown());
        int cursorMode = GLFW.glfwGetInputMode(Views.engine().targetWindow().getWindow().getInfo().getWindowId(), GLFW.GLFW_CURSOR);
        mouseData.put("cursorMode", cursorMode == GLFW.GLFW_CURSOR_DISABLED ? "captured" : cursorMode == GLFW.GLFW_CURSOR_HIDDEN ? "hidden" : "normal");
        JSONArray buttons = new JSONArray();
        for (int button = 0; button < MouseManager.MOUSE_BUTTONS; ++button) {
            if (mouse.getButton(button))
                buttons.put(button);
        }
        mouseData.put("buttons", buttons);
        mouseData.put("scroll", new JSONArray().put(mouse.getMouseScroll().x).put(mouse.getMouseScroll().y));
        return mouseData;
    }

    // left, right, middle or the GLFW number of the button
    static int parseButton(String text) {
        switch (text.toLowerCase(Locale.ROOT)) {
            case "left":
                return GLFW.GLFW_MOUSE_BUTTON_LEFT;
            case "right":
                return GLFW.GLFW_MOUSE_BUTTON_RIGHT;
            case "middle":
                return GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            default:
                try {
                    return Integer.parseInt(text);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Unknown mouse button ->" + text + "<-, use left, right, middle or a number");
                }
        }
    }

    // Full identifiers and their paths alone (accepted when unique)
    private static List<String> actionNames(IInputManager inputManager) {
        List<String> names = new ArrayList<>();
        for (ActionInput action : inputManager.getActions()) {
            names.add(action.action().toString());
            names.add(action.action().identifier().path());
        }
        return names;
    }

    // Of the actions the player can change, bound or not
    private static List<String> remappableNames() {
        List<String> names = new ArrayList<>();
        for (InputAction action : Views.engine().controls().actions()) {
            names.add(action.toString());
            names.add(action.identifier().path());
        }
        return names;
    }

    // Full identifiers of the axes and their paths alone (accepted when unique)
    private static List<String> axisNames(IInputManager inputManager) {
        List<String> names = new ArrayList<>();
        for (AxisInput axis : inputManager.getAxes()) {
            names.add(axis.axis().toString());
            names.add(axis.axis().identifier().path());
        }
        return names;
    }

    // Full identifiers of the schemes and their paths alone (accepted when unique)
    private static List<String> schemeNames(IInputManager inputManager) {
        List<String> names = new ArrayList<>();
        for (InputScheme scheme : inputManager.registry().getSchemes()) {
            names.add(scheme.toString());
            names.add(scheme.identifier().path());
        }
        return names;
    }
}
