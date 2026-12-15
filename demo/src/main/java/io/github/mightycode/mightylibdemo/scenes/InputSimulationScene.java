package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputAxis;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The state of each action of the game, followed tick by tick (held and for how many ticks, presses and releases
 * with the tick of the last one, value, simulated or not), and the value of each axis: what a real key, a gamepad or
 * the commands input of the console (key left of 1) do to them. A screen to test the inputs: the camera does not move
 * (ZQSD and the arrows are actions shown here). ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene InputSimulationScene" wait-loaded "input key hold D" "?gl summary"
 */
public class InputSimulationScene extends Scene {
    private static final int LINES_PER_COLUMN = 24;

    // What the scene saw of an action since its launch
    private static final class Followed {
        final InputAction action;
        int heldTicks, presses, releases;
        long lastPress = -1, lastRelease = -1;

        Followed(InputAction action) {
            this.action = action;
        }
    }

    private final List<Followed> actions = new ArrayList<>();
    private final List<InputAxis> axes = new ArrayList<>();
    private long tick;

    private Text help;
    // The tick alone, set again at each tick: the columns change only when their lines do
    private Text tickText;
    private Text[] columns;
    private final String[] shown = {"", ""};

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .commands("input key hold D",
                        "input scroll 3",
                        "input ENTER");

        setClearColor(0.1f, 0.12f, 0.15f);

        IInputManager input = context().getInputManager();
        for (ActionInput bound : input.getActions())
            actions.add(new Followed(bound.action()));
        actions.sort(Comparator.comparing(followed -> followed.action.toString()));
        for (AxisInput bound : input.getAxes())
            axes.add(bound.axis());
        axes.sort(Comparator.comparing(InputAxis::toString));

        help = text(new Vector2f(20, 10), 20).setText(
                "The actions of the game, tick by tick. Press keys, or open the console (key left of 1) and type:\n"
                        + "input list    input key hold D    input key release D    input move_right_2d 30\n"
                        + "input hold enter    input release enter    input axis look_right 0.5 60    ESCAPE : menu");
        tickText = text(new Vector2f(20, 100), 16);
        columns = new Text[]{text(new Vector2f(20, 124), 16), text(new Vector2f(660, 124), 16)};
        show();
    }

    private static Text text(Vector2f position, float size) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(new Color4f(1f))
                .setText(" ");
        return text;
    }

    @Override
    public void update() {
        super.update();
        ++tick;

        IInputManager input = context().getInputManager();
        for (Followed followed : actions) {
            if (input.inputPressed(followed.action)) {
                ++followed.presses;
                followed.lastPress = tick;
            }
            if (input.inputReleased(followed.action)) {
                ++followed.releases;
                followed.lastRelease = tick;
            }
            followed.heldTicks = input.getState(followed.action) ? followed.heldTicks + 1 : 0;
        }
        show();

        if (input.inputPressed(ActionId.ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[]{});
    }

    // The lines of the actions then of the axes, in two columns; a text changes only when its lines do
    private void show() {
        IInputManager input = context().getInputManager();
        List<String> lines = new ArrayList<>();
        tickText.setText("Tick " + tick);
        lines.add("Actions (held, presses, releases, value):");
        for (Followed followed : actions) {
            lines.add(String.format(Locale.ROOT, "%s%s  %s  pressed %d%s  released %d%s  %.2f%s",
                    followed.heldTicks > 0 ? "> " : "   ", followed.action,
                    followed.heldTicks > 0 ? "held " + followed.heldTicks + " ticks" : "up",
                    followed.presses, followed.lastPress < 0 ? "" : " (tick " + followed.lastPress + ")",
                    followed.releases, followed.lastRelease < 0 ? "" : " (tick " + followed.lastRelease + ")",
                    input.getValue(followed.action), input.isSimulated(followed.action) ? "  simulated" : ""));
        }
        lines.add("Axes:");
        for (InputAxis axis : axes)
            lines.add(String.format(Locale.ROOT, "   %s  %.2f", axis, input.getAxis(axis)));

        for (int column = 0; column < columns.length; ++column) {
            int from = Math.min(lines.size(), column * LINES_PER_COLUMN);
            int to = column == columns.length - 1 ? lines.size() : Math.min(lines.size(), from + LINES_PER_COLUMN);
            String text = String.join("\n", lines.subList(from, to));
            if (!text.equals(shown[column])) {
                shown[column] = text;
                columns[column].setText(text.isEmpty() ? " " : text);
            }
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        help.display();
        tickText.display();
        for (Text column : columns)
            column.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        help.unload();
        tickText.unload();
        for (Text column : columns)
            column.unload();
    }
}
