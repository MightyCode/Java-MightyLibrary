package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The navigation of a GUIGroup over two panels beside each other: on the left a grid of buttons with a hole, a wide line
 * and a disabled one, then a row of swatches written by the demo (ColorSwatches); on the right a slider of each
 * orientation, a selector, two check boxes, a field and a list. A line of text gives the element selected and the last
 * value changed.
 */
public final class NavigationZone {
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f IDLE = new Color4f(0.25f, 0.28f, 0.36f, 1f);
    private static final Color4f SELECTED = new Color4f(0.3f, 0.45f, 0.75f, 1f);
    private static final Color4f PRESSED = new Color4f(0.2f, 0.32f, 0.55f, 1f);
    private static final Color4f DISABLED = new Color4f(0.16f, 0.17f, 0.2f, 1f);
    private static final Color4f GRAY = new Color4f(0.5f, 0.5f, 0.55f, 1f);
    private static final List<Color4f> SWATCHES = List.of(new Color4f(0.9f, 0.3f, 0.3f, 1f),
            new Color4f(0.95f, 0.7f, 0.2f, 1f), new Color4f(0.35f, 0.8f, 0.4f, 1f), new Color4f(0.3f, 0.6f, 0.95f, 1f),
            new Color4f(0.7f, 0.4f, 0.9f, 1f));

    // The grid: its left top corner in the zone, its cells
    private static final float LEFT = 10f, TOP = 10f, CELL_WIDTH = 80f, CELL_HEIGHT = 40f, GAP = 10f;
    // The panel on the right, and the width of its lines
    private static final float RIGHT = 300f, LINE = 280f;

    private final Scene scene;
    private final float x, y;

    private GUIGroup group;
    private final Map<GUI, String> names = new HashMap<>();
    private ButtonStyle style, arrowStyle;
    private SliderStyle sliderStyle;
    private ColorDrawable checked, unchecked;
    private TextField field;
    private ScrollList list;

    private String lastChange = "-";
    private Text text;
    private String shown;

    // rect = {left, top, width, height} in virtual pixels
    public NavigationZone(Scene scene, float[] rect) {
        this.scene = scene;
        x = rect[0];
        y = rect[1];
    }

    public void launch() {
        group = new GUIGroup(scene.context());
        style = new ButtonStyle().setBackground(new ColorDrawable(IDLE).setColor(EGUIState.HOVERED, SELECTED)
                        .setColor(EGUIState.PRESSED, PRESSED).setColor(EGUIState.DISABLED, DISABLED))
                .setTextColor(EGUIState.NORMAL, WHITE).setTextColor(EGUIState.DISABLED, GRAY);
        arrowStyle = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, GRAY).setTextColor(EGUIState.HOVERED, WHITE)
                .setTextColor(EGUIState.PRESSED, WHITE);
        sliderStyle = new SliderStyle();
        checked = new ColorDrawable(new Color4f(0.35f, 0.8f, 0.4f, 1f));
        unchecked = new ColorDrawable(new Color4f(0.1f, 0.1f, 0.12f, 1f));

        launchGrid();
        launchValues();

        text = new Text();
        text.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(WHITE)
                .setPosition(new Vector2f(x + LEFT, y + 270));
        text.setReferenceCamera(scene.screenCamera2D());
        shown = null;
        giveKeys(false);
        show();
    }

    private void launchGrid() {
        button("A1", 0, 0, 1);
        button("A2", 1, 0, 1);
        button("A3", 2, 0, 1);
        // A hole between B1 and B3
        button("B1", 0, 1, 1);
        button("B3", 2, 1, 1);
        button("Wide line", 0, 2, 3);
        button("C1", 0, 3, 1);
        button("Off", 1, 3, 1).setEnabled(false);
        button("C3", 2, 3, 1);
        add("swatches", new ColorSwatches(scene.context(), SWATCHES, x + LEFT, y + TOP + 4 * (CELL_HEIGHT + GAP),
                3 * CELL_WIDTH + 2 * GAP, 36, index -> changed("swatch " + (index + 1))));
    }

    private Button button(String name, int column, int row, int columns) {
        Button button = add(name, new Button(scene.context(), style));
        button.setPosition(x + LEFT + column * (CELL_WIDTH + GAP), y + TOP + row * (CELL_HEIGHT + GAP))
                .setSize(columns * CELL_WIDTH + (columns - 1) * GAP, CELL_HEIGHT).setText(name).text().setFontSize(20);
        return button;
    }

    private void launchValues() {
        float left = x + RIGHT;
        add("volume", new Slider(scene.context(), sliderStyle, EOrientation.HORIZONTAL, 0, 100))
                .setPosition(left, y + 10).setSize(LINE, 30).setStep(5).setValue(50)
                .onChange(value -> changed("volume " + Math.round(value)));
        add("quality", new ValueSelector<>(scene.context(), style, arrowStyle, List.of("Low", "Medium", "High")))
                .setPosition(left, y + 48).setSize(LINE, 34).setFontSize(20)
                .onChange(value -> changed("quality " + value));
        checkBox("Music", left).setChecked(true);
        checkBox("Subtitles", left + (LINE + GAP) / 2);

        String font = scene.engine().config().getDefaultFont();
        field = add("name", new TextField(scene.context(), left, y + 128, LINE, 34, font, 20));
        field.setHint("Name...");
        list = add("slots", new ScrollList(scene.context(), left, y + 170, LINE, 90, 30, font, 18));
        list.setRowStyle(style);
        list.setItems(List.of("Slot 1", "Slot 2", "Slot 3", "Slot 4", "Slot 5", "Slot 6"));

        add("zoom", new Slider(scene.context(), sliderStyle, EOrientation.VERTICAL, 1, 5))
                .setPosition(left + LINE + 15, y + 10).setSize(34, 250).setStep(0.5)
                .onChange(value -> changed("zoom " + value));
    }

    private CheckBox checkBox(String name, float left) {
        CheckBox box = add(name, new CheckBox(scene.context(), style, checked, unchecked));
        box.setPosition(left, y + 90).setSize((LINE - GAP) / 2, 30).setLabel(name)
                .onChange(value -> changed(name + (value ? " on" : " off"))).text().setFontSize(18);
        return box;
    }

    private <T extends GUI> T add(String name, T element) {
        names.put(element, name);
        return group.add(element);
    }

    private void changed(String change) {
        lastChange = change;
    }

    /** The arrows, Tab, Enter and the gamepad drive the group, or the mouse only. */
    public void giveKeys(boolean given) {
        if (given)
            group.setupActions(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT, MenuActions.RIGHT,
                    MenuActions.VALIDATE, null, MenuActions.NEXT, MenuActions.PREVIOUS);
        else
            group.setupActions(null, null, null, null, null, null, null, null);
    }

    public void update() {
        group.update();
        if (group.activated() instanceof Button)
            changed("button " + names.get(group.activated()));
        if (list.getActivated() != null)
            changed("slot " + (list.getActivated() + 1));
        if (field.isChanged())
            changed("name \"" + field.getText() + '"');
        show();
    }

    /** The element selected and the last value changed. */
    public String state() {
        return "Selected: " + (group.selected() == null ? "-" : names.get(group.selected()))
                + (field.hasFocus() ? " (typing)" : "") + "\nLast change: " + lastChange;
    }

    // Set again only when it changes
    private void show() {
        String state = state();
        if (!state.equals(shown)) {
            shown = state;
            text.setText(state);
        }
    }

    public void display() {
        group.display();
        text.display();
    }

    public void unload() {
        if (text == null)
            return;
        group.unload();
        names.clear();
        style.unload();
        arrowStyle.unload();
        sliderStyle.unload();
        checked.unload();
        unchecked.unload();
        text.unload();
        text = null;
    }
}
