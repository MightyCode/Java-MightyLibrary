package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.GUITick;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.List;

/**
 * The example of the guide Menus with a gamepad: a screen of settings (GUIGroup) with a slider, a check box, a choice,
 * a component of the game (Lives) and two buttons, driven by the keys, a gamepad or the mouse; a neighbor imposed.
 * Levels: a list of buttons that scrolls.
 */
public class GUINavigation extends Scene {
    /** The settings of the game: nothing to declare, the actions of the menus are those of the engine. */
    public static EngineConfig config() {
        return new EngineConfig();
    }

    private ButtonStyle style, arrows;
    private SliderStyle sliderStyle;
    private ColorDrawable full, empty;
    private GUIGroup group;

    private Slider volume;
    private CheckBox timer;
    private ValueSelector<String> difficulty;
    private Lives lives;
    private Button back, defaults;
    private boolean closed;

    @Override
    public void launch(String[] args) {
        setClearColor(0.1f, 0.12f, 0.18f);
        makeStyles();

        // @start region=group
        group = new GUIGroup(context());
        volume = group.add(new Slider(context(), sliderStyle, EOrientation.HORIZONTAL, 0, 100));
        volume.setPosition(40, 40).setSize(320, 30).setStep(5).onChange(value -> changed());
        timer = group.add(new CheckBox(context(), style, full, empty));
        timer.setPosition(40, 90).setSize(320, 40).setLabel("Show the timer").onChange(checked -> changed());
        difficulty = group.add(new ValueSelector<>(context(), style, arrows, List.of("Easy", "Normal", "Hard")));
        difficulty.setPosition(40, 140).setSize(320, 40).onChange(chosen -> changed());
        lives = group.add(new Lives(context(), 40, 190));
        back = group.add(new Button(context(), style));
        back.setPosition(40, 250).setSize(150, 40).setText("Back");
        defaults = group.add(new Button(context(), style));
        defaults.setPosition(210, 250).setSize(150, 40).setText("Defaults");
        group.onBack(this::close);
        // @end

        // @start region=neighbor
        // Both buttons are below the row of lives: Down goes to Back, never to Defaults
        group.setNeighbor(lives, EDirection.Down, back);
        // @end

        reset();
    }

    // @start region=change
    // What each element tells when the player changes its value
    private void changed() {
        defaults.setEnabled(true);
    }

    private void reset() {
        volume.setValue(80);
        timer.setChecked(false);
        difficulty.select("Normal");
        lives.count = 3;
        // Nothing to give back anymore: the selection leaves the button for Back
        defaults.setEnabled(false);
    }
    // @end

    private void makeStyles() {
        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        // @start region=style
        // The selected element is the one drawn HOVERED, whatever selected it
        style = new ButtonStyle()
                .setBackground(new ColorDrawable(new Color4f(0.2f, 0.24f, 0.34f, 1f))
                        .setColor(EGUIState.HOVERED, new Color4f(0.3f, 0.45f, 0.75f, 1f)))
                .setTextColor(EGUIState.NORMAL, white);
        // @end
        arrows = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, white);
        sliderStyle = new SliderStyle();
        full = new ColorDrawable(new Color4f(0.95f, 0.8f, 0.3f, 1f));
        empty = new ColorDrawable(new Color4f(0.1f, 0.12f, 0.18f, 1f));
    }

    private void close() {
        closed = true;
    }

    // @start region=update
    @Override
    public void update() {
        super.update();
        group.update();
        if (group.activated() == back)
            close();
        else if (group.activated() == defaults)
            reset();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        group.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (group == null)
            return;
        // The elements first, then what draws them
        group.unload();
        style.unload();
        arrows.unload();
        sliderStyle.unload();
        full.unload();
        empty.unload();
    }
    // @end

    // @start region=component
    /** The lives at the start of a game, one to five: a row of squares that takes Left and Right. */
    private final class Lives extends GUI {
        private static final int MOST = 5;
        private static final float WIDTH = 320, HEIGHT = 40, SQUARE = 24;

        private final MouseManager mouse;
        private final float x, y;
        private int count;

        Lives(WindowContext context, float x, float y) {
            mouse = context.getMouseManager();
            this.x = x;
            this.y = y;
        }

        private void choose(int number) {
            int chosen = Math.max(1, Math.min(MOST, number));
            if (chosen == count)
                return;
            count = chosen;
            changed();
        }

        // Left and Right are for this element; true: the selection stays on it, even at the ends
        @Override
        public boolean navigate(EDirection direction) {
            if (direction != EDirection.Left && direction != EDirection.Right)
                return false;
            choose(count + (direction == EDirection.Right ? 1 : -1));
            return true;
        }

        // A click chooses the square under the mouse
        @Override
        public void tick(GUITick tick) {
            if (tick.isClicked())
                choose(1 + (int) ((cursor().x - x) / (WIDTH / MOST)));
        }

        // The mouse in the units of the camera of the element
        private Vector2f cursor() {
            return referenceCamera().screenToWorld(mouse.posX(), mouse.posY(), new Vector2f());
        }

        @Override
        public boolean GUIMouseSelected() {
            Vector2f at = cursor();
            return at.x >= x && at.x < x + WIDTH && at.y >= y && at.y < y + HEIGHT;
        }

        // Its rectangle: the neighbors are found by it
        @Override
        public void bounds(Vector4f destination) {
            destination.set(x, y, x + WIDTH, y + HEIGHT);
        }

        @Override
        public void display() {
            // The background of the other elements, in the state the group gave it
            style.background().draw(referenceCamera(), x, y, WIDTH, HEIGHT, state());
            float step = WIDTH / MOST;
            for (int i = 0; i < MOST; ++i) {
                ColorDrawable square = i < count ? full : empty;
                square.draw(referenceCamera(), x + i * step + (step - SQUARE) / 2, y + (HEIGHT - SQUARE) / 2,
                        SQUARE, SQUARE, EGUIState.NORMAL);
            }
        }

        @Override
        public void unload() {
            // What it draws with belongs to the scene
        }
    }
    // @end

    /** The place of the selected element in its group. */
    int selected() {
        return group.elements().indexOf(group.selected());
    }

    /** Whether there is something to give back. */
    boolean isChanged() {
        return defaults.isEnabled();
    }

    /** The settings as the screen changed them. */
    String settings() {
        return "volume " + Math.round(volume.getCurrentValue()) + ", timer " + timer.isChecked() + ", "
                + difficulty.getSelected() + ", lives " + lives.count;
    }

    /** Whether the player left the screen. */
    boolean isClosed() {
        return closed;
    }

    /** The levels of the game, more than the screen can show. */
    static final class Levels extends Screen {
        private ButtonStyle style;
        private ScrollArea area;

        @Override
        protected void launch() {
            style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, new Color4f(1f, 1f, 1f, 1f));
            // @start region=scroll
            area = group().scrollArea().setBounds(40, 40, 320, 400);
            for (int i = 0; i < 50; ++i) {
                Button level = new Button(context(), style).setText("Level " + (i + 1));
                // Its place in the content, then where it goes on the screen each time the area scrolls
                area.add(level, i * 40, 40, top -> level.setPosition(40, top).setSize(300, 40));
            }
            // @end
        }

        @Override
        protected void unload() {
            style.unload();
        }

        String selected() {
            return ((Button) group().selected()).label();
        }

        int firstShown() {
            return area.first();
        }
    }
}
