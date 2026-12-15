package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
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
 * The inputs of the game as a scene sees them, three zones of a fixed interface (DemoZones.screen): each action
 * followed tick by tick (held and for how many ticks, presses and releases with the tick of the last one, value,
 * simulated or not), the value of each axis, and the keys held with their label in the layout of the system and the
 * text typed. What a real key, a gamepad or the commands input of the console do to them. No free camera: ZQSD, the
 * arrows, the wheel and the clicks are inputs shown here. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Inputs2D" wait-loaded "input key hold D" "zone keyboard" "?zone"
 */
public class Inputs2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] ACTIONS = {20, 60, 880, 640};
    private static final float[] AXES = {940, 60, 320, 200};
    private static final float[] KEYBOARD = {940, 320, 320, 380};

    private static final float TEXT_SIZE = 14f;
    // The gap between the two columns of the actions
    private static final float COLUMN_GAP = 20f;
    private static final Color4f TEXT_COLOR = new Color4f(0.92f, 0.92f, 0.92f, 1f);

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
    private final List<InputAxis> axes = new ArrayList<>();
    private final StringBuilder typed = new StringBuilder();
    private long tick;

    // The tick and the meaning of a line, then the actions in two columns, the axes, the keyboard; a text is set
    // again only when its lines change
    private final List<Text> texts = new ArrayList<>();
    private final List<String> shown = new ArrayList<>();
    private int linesPerColumn;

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

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("ESCAPE goes back to the menu",
                        "Every key, button, wheel and stick of the game shows in the zones")
                .commands("input key hold D",
                        "input scroll 3",
                        "input ENTER",
                        "input text \"hello\"",
                        "input move_right_2d 30",
                        "input axis look_right 0.5 60");

        setClearColor(0.1f, 0.12f, 0.15f);

        zones = DemoZones.screen(this)
                .place("actions", ACTIONS[0], ACTIONS[1], ACTIONS[2], ACTIONS[3])
                .place("axes", AXES[0], AXES[1], AXES[2], AXES[3])
                .place("keyboard", KEYBOARD[0], KEYBOARD[1], KEYBOARD[2], KEYBOARD[3]);

        actions.clear();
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

        float columnWidth = (ACTIONS[2] - COLUMN_GAP) * 0.5f;
        Text header = text(ACTIONS[0], ACTIONS[1]);
        float lineHeight = header.lineHeight();
        // The header takes two lines
        linesPerColumn = Math.max(1, (int) ((ACTIONS[3] - 2 * lineHeight) / lineHeight));
        text(ACTIONS[0], ACTIONS[1] + 2 * lineHeight);
        text(ACTIONS[0] + columnWidth + COLUMN_GAP, ACTIONS[1] + 2 * lineHeight);
        text(AXES[0], AXES[1]);
        text(KEYBOARD[0], KEYBOARD[1]).setMaxWidth(KEYBOARD[2]);
        show();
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
            followed.tick(tick, input.inputPressed(followed.action), input.inputReleased(followed.action),
                    input.getState(followed.action));

        KeyboardManager keyboard = input.getKeyboardManager();
        typed.append(keyboard.getTypedText());
        if (typed.length() > TYPED_LENGTH)
            typed.delete(0, typed.length() - TYPED_LENGTH);

        show();

        if (input.inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    // Sets each text from its lines, when they changed
    private void show() {
        IInputManager input = context().getInputManager();

        List<String> lines = new ArrayList<>();
        for (Followed followed : actions)
            lines.add(followed.line(input.getValue(followed.action), input.isSimulated(followed.action)));
        int split = Math.min(lines.size(), linesPerColumn);

        StringBuilder axesText = new StringBuilder();
        for (InputAxis axis : axes) {
            if (axesText.length() > 0)
                axesText.append('\n');
            axesText.append(String.format(Locale.ROOT, "%s  %.2f", axis, input.getAxis(axis)));
        }

        set(0, "Tick " + tick + "    > held for ticks, ↓ presses and ↑ releases @ the tick of the last one,\n"
                + "value, sim: simulated (commands input)");
        set(1, String.join("\n", lines.subList(0, split)));
        set(2, String.join("\n", lines.subList(split, lines.size())));
        set(3, axesText.toString());
        set(4, describeKeyboard(input.getKeyboardManager()));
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
        zones.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        for (Text text : texts)
            text.unload();
        texts.clear();
        shown.clear();
    }
}
