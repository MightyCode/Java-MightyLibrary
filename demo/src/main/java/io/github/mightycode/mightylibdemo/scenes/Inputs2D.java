package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputDevice;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.IPlayerInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.main.SchemeId;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The inputs of the game as a scene sees them, five zones of a fixed interface (DemoZones.screen): each action
 * followed tick by tick (held and for how many ticks, presses and releases with the tick of the last one, value,
 * simulated or not) with the real time of the longest one held and the time without input, the value of each axis, the
 * keys held with their label in the layout of the system and the text typed, two players who read the same actions
 * (demo:duel_...), each with a half of the keyboard and a gamepad, and the inputs the player chose for three actions
 * (input bind, or the button, that opens the page of the options where they are changed). What a real key, a gamepad or
 * the commands input of the console do to them. No free camera: ZQSD, the arrows, the wheel and the clicks are inputs
 * shown here.
 * R swaps the halves of the keyboard, ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Inputs2D" wait-loaded "input key hold D" "zone keyboard" "?zone"
 */
public class Inputs2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] ACTIONS = {20, 60, 880, 440};
    private static final float[] PLAYERS = {20, 560, 880, 140};
    private static final float[] AXES = {940, 60, 320, 200};
    private static final float[] KEYBOARD = {940, 300, 320, 150};
    private static final float[] CONTROLS = {940, 490, 320, 210};

    private static final float TEXT_SIZE = 14f;
    private static final float BUTTON_HEIGHT = 28f;
    // The gap between the two columns of the actions, and of the players
    private static final float COLUMN_GAP = 20f;
    private static final Color4f TEXT_COLOR = new Color4f(0.92f, 0.92f, 0.92f, 1f);

    // The players 0 and 1 of the zone players, and the actions both read
    private static final int DUEL_PLAYERS = 2;
    private static final List<InputAction> DUEL_ACTIONS = List.of(ActionId.DUEL_LEFT, ActionId.DUEL_RIGHT,
            ActionId.DUEL_UP, ActionId.DUEL_DOWN, ActionId.DUEL_FIRE);

    // Typed text kept on the screen
    private static final int TYPED_LENGTH = 40;

    // Names of the GLFW_KEY_... constants by key, read once
    private static final Map<Integer, String> KEY_CONSTANTS = KeyConstants();
    private static final String KEY_PREFIX = "GLFW_KEY_";

    /** What the scene saw of an action since its launch: the state of one line of the zone actions, without GL. */
    static final class Followed {
        private final InputAction action;
        private int heldTicks;
        private int presses;
        private int releases;
        private long lastPress = -1;
        private long lastRelease = -1;

        Followed(InputAction action) {
            this.action = action;
        }

        /** What these readings (those of the game, or those of one player) say of the action at this tick. */
        void tick(long tick, IInputs inputs) {
            tick(tick, inputs.inputPressed(action), inputs.inputReleased(action), inputs.getState(action));
        }

        /** What the action did at this tick: pressed, released, held (down at the end of the tick). */
        void tick(long tick, boolean pressed, boolean released, boolean held) {
            if (pressed) {
                ++presses;
                lastPress = tick;
            }
            if (released) {
                ++releases;
                lastRelease = tick;
            }
            heldTicks = held ? heldTicks + 1 : 0;
        }

        /**
         * Its compact line: "> demo:jump  held 12  ↓3@120 ↑2@118  1.00  sim" (held for 12 ticks, 3 presses the
         * last one at tick 120, 2 releases the last one at tick 118, value, simulated); "  demo:jump  up  ↓0 ↑0
         * 0.00" for an action never pressed.
         */
        String line(float value, boolean simulated) {
            StringBuilder line = new StringBuilder(heldTicks > 0 ? "> " : "  ").append(action);
            line.append(heldTicks > 0 ? "  held " + heldTicks : "  up");
            line.append("  ↓").append(presses);
            if (lastPress >= 0)
                line.append('@').append(lastPress);
            line.append(" ↑").append(releases);
            if (lastRelease >= 0)
                line.append('@').append(lastRelease);
            line.append(String.format(Locale.ROOT, "  %.2f", value));
            if (simulated)
                line.append("  sim");
            return line.toString();
        }
    }

    private final List<Followed> actions = new ArrayList<>();
    // By player, the actions of the duel
    private final List<List<Followed>> duel = new ArrayList<>();
    private final List<InputAxis> axes = new ArrayList<>();
    private final StringBuilder typed = new StringBuilder();
    private long tick;

    // The tick and the meaning of a line, then the actions in two columns, the axes, the keyboard, the two players, the
    // inputs chosen; a text is set again only when its lines change
    private final List<Text> texts = new ArrayList<>();
    private final List<String> shown = new ArrayList<>();
    private int linesPerColumn;
    private ControlsText controls;
    // The options the zone controls was made with: none of its lines moves without them
    private int controlsVersion;
    // The mouse only: the keys are what the scene shows
    private GUIGroup buttons;
    private ButtonStyle buttonStyle;
    private Button change;

    private DemoHelp demoHelp;
    private DemoZones zones;

    private static Map<Integer, String> KeyConstants() {
        Map<Integer, String> names = new TreeMap<>();
        for (Field field : GLFW.class.getFields()) {
            String name = field.getName();
            if (!name.startsWith(KEY_PREFIX) || field.getType() != int.class || !Modifier.isStatic(field.getModifiers())
                    || "GLFW_KEY_LAST".equals(name) || "GLFW_KEY_UNKNOWN".equals(name))
                continue;
            try {
                names.putIfAbsent(field.getInt(null), name);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Public constant of GLFW not readable: " + name, e);
            }
        }
        return names;
    }

    /** The devices of a player: "Player 0: duel_left_side, keyboard_mouse, gamepad 1 (PS5)". */
    static String devices(InputPlayers players, int player) {
        List<String> devices = new ArrayList<>();
        for (InputScheme scheme : players.schemes(player))
            devices.add(scheme.identifier().path());
        // Without window: no gamepad
        Gamepad gamepad = players.gamepads() == null ? null : players.gamepads().getPlayerGamepad(player);
        if (gamepad != null)
            devices.add("gamepad " + gamepad.getId() + " (" + gamepad.getType() + ")");
        return "Player " + player + ": " + (devices.isEmpty() ? "no device" : String.join(", ", devices));
    }

    /** Each half of the keyboard to the player of the other one, the bindings unchanged. */
    static void swapSides(InputPlayers players) {
        int left = players.playerOf(SchemeId.DUEL_LEFT);
        int right = players.playerOf(SchemeId.DUEL_RIGHT);
        give(players, SchemeId.DUEL_LEFT, right);
        give(players, SchemeId.DUEL_RIGHT, left);
    }

    private static void give(InputPlayers players, InputScheme scheme, int player) {
        if (player == InputPlayers.NO_PLAYER)
            players.unassign(scheme);
        else
            players.assign(scheme, player);
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(GLFW.GLFW_KEY_W) + demoHelp.key(GLFW.GLFW_KEY_A) + demoHelp.key(GLFW.GLFW_KEY_S)
                                + demoHelp.key(GLFW.GLFW_KEY_D) + " and space: a player; the arrows and enter: the other",
                        demoHelp.key(GLFW.GLFW_KEY_R) + " swaps their halves of the keyboard",
                        "Every key, button, wheel and stick of the game shows in the zones")
                .commands("input key hold D",
                        "input scroll 3",
                        "input ENTER",
                        "input text \"hello\"",
                        "input move_right_2d 30",
                        "input axis look_right 0.5 60",
                        "input hold duel_fire 1",
                        "input bind jump keyboard_mouse 1 key:X",
                        "input reset",
                        "input players",
                        "input assign duel_left_side none");

        setClearColor(0.1f, 0.12f, 0.15f);

        zones = DemoZones.screen(this)
                .place("actions", ACTIONS[0], ACTIONS[1], ACTIONS[2], ACTIONS[3])
                .place("axes", AXES[0], AXES[1], AXES[2], AXES[3])
                .place("keyboard", KEYBOARD[0], KEYBOARD[1], KEYBOARD[2], KEYBOARD[3])
                .place("players", PLAYERS[0], PLAYERS[1], PLAYERS[2], PLAYERS[3])
                .place("controls", CONTROLS[0], CONTROLS[1], CONTROLS[2], CONTROLS[3]);

        actions.clear();
        duel.clear();
        axes.clear();
        typed.setLength(0);
        tick = 0;
        IInputManager input = context().getInputManager();
        for (ActionInput bound : input.getActions())
            actions.add(new Followed(bound.action()));
        actions.sort(Comparator.comparing(followed -> followed.action.toString()));
        for (AxisInput bound : input.getAxes())
            axes.add(bound.axis());
        axes.sort(Comparator.comparing(InputAxis::toString));
        for (int player = 0; player < DUEL_PLAYERS; ++player) {
            List<Followed> followed = new ArrayList<>();
            for (InputAction action : DUEL_ACTIONS)
                followed.add(new Followed(action));
            duel.add(followed);
        }

        float columnWidth = (ACTIONS[2] - COLUMN_GAP) * 0.5f;
        Text header = text(ACTIONS[0], ACTIONS[1]);
        float lineHeight = header.lineHeight();
        // The header takes two lines
        linesPerColumn = Math.max(1, (int) ((ACTIONS[3] - 2 * lineHeight) / lineHeight));
        text(ACTIONS[0], ACTIONS[1] + 2 * lineHeight);
        text(ACTIONS[0] + columnWidth + COLUMN_GAP, ACTIONS[1] + 2 * lineHeight);
        text(AXES[0], AXES[1]);
        text(KEYBOARD[0], KEYBOARD[1]).setMaxWidth(KEYBOARD[2]);
        for (int player = 0; player < DUEL_PLAYERS; ++player)
            text(PLAYERS[0] + player * (columnWidth + COLUMN_GAP), PLAYERS[1]).setMaxWidth(columnWidth);
        text(CONTROLS[0], CONTROLS[1]).setMaxWidth(CONTROLS[2]);
        controls = new ControlsText(engine().controls());
        showControls();
        makeButton();
        show();
    }

    private void makeButton() {
        buttons = new GUIGroup(context());
        buttons.setupActions(null, null, null, null, null, null, null, null);
        buttonStyle = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(0.25f, 0.28f, 0.36f, 1f))
                .setColor(EGUIState.HOVERED, new Color4f(0.3f, 0.45f, 0.75f, 1f)))
                .setTextColor(EGUIState.NORMAL, TEXT_COLOR);
        change = buttons.add(new Button(context(), buttonStyle)).setText("Change them")
                .setPosition(CONTROLS[0], CONTROLS[1] + CONTROLS[3] - BUTTON_HEIGHT)
                .setSize(CONTROLS[2], BUTTON_HEIGHT);
        change.text().setFontSize(TEXT_SIZE);
    }

    // A text of the scene at this left top corner, in virtual pixels
    private Text text(float x, float y) {
        Text text = new Text();
        text.setFontSize(TEXT_SIZE)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(x, y))
                .setColor(TEXT_COLOR)
                .setText(" ");
        text.setReferenceCamera(screenCamera2D());
        texts.add(text);
        shown.add(" ");
        return text;
    }

    @Override
    public void update() {
        super.update();
        ++tick;

        IInputManager input = context().getInputManager();
        for (Followed followed : actions)
            followed.tick(tick, input);
        for (int player = 0; player < DUEL_PLAYERS; ++player) {
            for (Followed followed : duel.get(player))
                followed.tick(tick, input.player(player));
        }
        // Read without player: the key belongs to nobody. After the readings of the tick
        if (input.inputPressed(ActionId.DUEL_SWAP))
            swapSides(input.players());

        KeyboardManager keyboard = input.getKeyboardManager();
        typed.append(keyboard.getTypedText());
        if (typed.length() > TYPED_LENGTH)
            typed.delete(0, typed.length() - TYPED_LENGTH);

        if (controlsVersion != engine().options().version())
            showControls();
        show();

        buttons.update();
        if (buttons.activated() == change)
            screens().open(MenuSounds.On(new OptionsScreen().setFirstPage(InputsSection.CONTROLS_PAGE)));

        if (input.inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    // Sets each text from its lines, when they changed
    private void show() {
        IInputManager input = context().getInputManager();

        List<String> lines = new ArrayList<>();
        for (Followed followed : actions)
            lines.add(followed.line(input.getValue(followed.action), isSimulated(input, followed.action)));
        int split = Math.min(lines.size(), linesPerColumn);

        StringBuilder axesText = new StringBuilder();
        for (InputAxis axis : axes) {
            if (axesText.length() > 0)
                axesText.append('\n');
            axesText.append(String.format(Locale.ROOT, "%s  %.2f", axis, input.getAxis(axis)));
        }

        set(0, "Tick " + tick + "    " + describeTimes(input)
                + "\n> held for ticks, ↓ presses and ↑ releases @ the tick of the last one, value, sim: simulated");
        set(1, String.join("\n", lines.subList(0, split)));
        set(2, String.join("\n", lines.subList(split, lines.size())));
        set(3, axesText.toString());
        set(4, describeKeyboard(input.getKeyboardManager()));
        for (int player = 0; player < DUEL_PLAYERS; ++player)
            set(5 + player, describePlayer(input, player));
    }

    private void showControls() {
        controlsVersion = engine().options().version();
        set(5 + DUEL_PLAYERS, controls.text());
    }

    // Since when nobody plays, and the action held for the longest, in real seconds
    private String describeTimes(IInputManager input) {
        InputAction longest = null;
        for (Followed followed : actions) {
            if (input.getState(followed.action)
                    && (longest == null || input.heldTime(followed.action) > input.heldTime(longest)))
                longest = followed.action;
        }
        String idle = String.format(Locale.ROOT, "no input for %.1f s", input.idleTime());
        return longest == null ? idle
                : idle + String.format(Locale.ROOT, ", %s held for %.1f s", longest, input.heldTime(longest));
    }

    // For any player, as the value read without player
    static boolean isSimulated(IInputManager input, InputAction action) {
        for (IPlayerInputs player : input.playerViews()) {
            if (player.isSimulated(action))
                return true;
        }
        return false;
    }

    /** The device a player used last, whose names their actions have: "last used: gamepad 1". */
    static String lastDevice(IPlayerInputs player) {
        IInputDevice device = player.lastDevice();
        if (device == null)
            return "last used: none";
        return "last used: " + (device instanceof Gamepad ? "gamepad " + ((Gamepad) device).getId()
                : ((InputScheme) device).identifier().path());
    }

    // The devices of the player, the one used last, then a line per action of the duel with its name on that one
    private String describePlayer(IInputManager input, int player) {
        IPlayerInputs own = input.player(player);
        StringBuilder builder = new StringBuilder(devices(input.players(), player)).append('\n').append(lastDevice(own));
        for (Followed followed : duel.get(player))
            builder.append('\n').append(followed.line(own.getValue(followed.action), own.isSimulated(followed.action)))
                    .append("  ").append(own.text(followed.action));
        return builder.toString();
    }

    private void set(int index, String text) {
        String value = text.isEmpty() ? " " : text;
        if (!value.equals(shown.get(index))) {
            shown.set(index, value);
            texts.get(index).setText(value);
        }
    }

    // The keys held, position -> label in the layout of the system, then the text typed
    private String describeKeyboard(KeyboardManager keyboard) {
        StringBuilder builder = new StringBuilder("Position -> label in the layout of the system\n");
        boolean any = false;
        for (Map.Entry<Integer, String> key : KEY_CONSTANTS.entrySet()) {
            if (!keyboard.getKeyState(key.getKey()))
                continue;
            any = true;
            builder.append(key.getValue().substring(KEY_PREFIX.length())).append(" -> ")
                    .append(keyboard.keyLabel(key.getKey())).append('\n');
        }
        if (!any)
            builder.append("No key held\n");

        builder.append("\nTyped: ").append(typed);
        return builder.toString();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (Text text : texts)
            text.display();
        buttons.display();
        zones.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // The next scene finds the players as they were declared, whatever was swapped here
        context().getInputManager().players().reset();

        buttons.unload();
        buttonStyle.unload();
        for (Text text : texts)
            text.unload();
        texts.clear();
        shown.clear();
    }
}
