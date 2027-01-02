package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoOptions;
import io.github.mightycode.mightylibdemo.main.DemoOptions.ESubtitleColor;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The options of the subtitles of the demo, one of each type, with the widgets of the engine: each change is kept at
 * once, seen on the line below, and found again at the next run. A change from elsewhere (the command option) moves the
 * widgets.
 */
public final class OptionsZone {
    private static final float MARGIN = 20, LABEL_WIDTH = 190, ROW = 44, HEIGHT = 36, PREVIEW_TOP = 226;

    private final Scene scene;
    private final EngineOptions options;
    private final float left, top, width;

    private GUIGroup group;
    private ButtonStyle style;
    private SliderStyle sliderStyle;
    private ColorDrawable checked, unchecked;
    private CheckBox shown;
    private Slider size, opacity;
    private ValueSelector<ESubtitleColor> color;
    private Button defaults;
    private final List<Text> labels = new ArrayList<>();
    private Text sizeLabel, opacityLabel, preview;
    // The version of the options the widgets show
    private int version;

    // rect = {left, top, width, height} in virtual pixels
    public OptionsZone(Scene scene, float[] rect) {
        this.scene = scene;
        options = scene.engine().options();
        left = rect[0] + MARGIN;
        top = rect[1] + MARGIN;
        width = rect[2] - 2 * MARGIN;
    }

    public void launch() {
        group = new GUIGroup(scene.context());
        style = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(0.25f, 0.28f, 0.36f, 1f))
                        .setColor(EGUIState.HOVERED, new Color4f(0.3f, 0.45f, 0.75f, 1f)))
                .setTextColor(EGUIState.NORMAL, new Color4f(1f));
        sliderStyle = new SliderStyle();
        checked = new ColorDrawable(new Color4f(0.35f, 0.8f, 0.4f, 1f));
        unchecked = new ColorDrawable(new Color4f(0.1f, 0.1f, 0.12f, 1f));

        shown = group.add(new CheckBox(scene.context(), style, checked, unchecked));
        shown.setPosition(left, top).setSize(width, HEIGHT).setLabel(options.registered(DemoOptions.SUBTITLES).label())
                .onChange(value -> options.set(DemoOptions.SUBTITLES, value)).text().setFontSize(20);

        sizeLabel = label(1);
        size = slider(1, DemoOptions.SMALLEST_SIZE, DemoOptions.BIGGEST_SIZE).setStep(1)
                .onChange(value -> options.set(DemoOptions.SUBTITLE_SIZE, (int) Math.round(value)));
        opacityLabel = label(2);
        opacity = slider(2, 0.2, 1).setStep(0.05)
                .onChange(value -> options.set(DemoOptions.SUBTITLE_OPACITY, (float) value));

        label(3).setText(options.registered(DemoOptions.SUBTITLE_COLOR).label());
        color = group.add(new ValueSelector<>(scene.context(), style, style, List.of(ESubtitleColor.values()),
                value -> value.name().toLowerCase(Locale.ROOT)));
        color.setPosition(left + LABEL_WIDTH, rowTop(3)).setSize(width - LABEL_WIDTH, HEIGHT).setFontSize(20)
                .onChange(value -> options.set(DemoOptions.SUBTITLE_COLOR, value));

        defaults = group.add(new Button(scene.context(), style));
        defaults.setPosition(left, rowTop(4)).setSize(width, HEIGHT).setText("Back to the defaults").text()
                .setFontSize(20);

        preview = text(top + PREVIEW_TOP);
        giveKeys(false);
        show();
    }

    private float rowTop(int row) { return top + row * ROW; }

    private Slider slider(int row, double min, double max) {
        return group.add(new Slider(scene.context(), sliderStyle, EOrientation.HORIZONTAL, min, max))
                .setPosition(left + LABEL_WIDTH, rowTop(row)).setSize(width - LABEL_WIDTH, HEIGHT);
    }

    private Text label(int row) { return text(rowTop(row) + 8); }

    private Text text(float y) {
        Text text = new Text();
        text.setReferenceCamera(scene.screenCamera2D());
        text.setFontSize(20).setReference(EDirection.LeftUp).setColor(new Color4f(1f))
                .setPosition(new Vector2f(left, y)).setText(" ");
        labels.add(text);
        return text;
    }

    /** The arrows, Enter and the gamepad drive the widgets, or the mouse only. */
    public void giveKeys(boolean given) {
        if (given)
            group.setupActions(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT, MenuActions.RIGHT,
                    MenuActions.VALIDATE, null, null, null);
        else
            group.setupActions(null, null, null, null, null, null, null, null);
    }

    public void update() {
        group.update();
        if (group.activated() == defaults)
            options.resetPage(DemoOptions.SUBTITLES_PAGE);
        if (version != options.version())
            show();
    }

    // The values of the options, whoever changed them: a widget shows, it keeps nothing
    private void show() {
        version = options.version();
        int pixels = options.get(DemoOptions.SUBTITLE_SIZE);
        float alpha = options.get(DemoOptions.SUBTITLE_OPACITY);
        ESubtitleColor chosen = options.get(DemoOptions.SUBTITLE_COLOR);
        shown.setChecked(options.get(DemoOptions.SUBTITLES));
        size.setValue(pixels);
        opacity.setValue(alpha);
        color.select(chosen);
        sizeLabel.setText(labelOf(DemoOptions.SUBTITLE_SIZE));
        opacityLabel.setText(labelOf(DemoOptions.SUBTITLE_OPACITY));
        size.setEnabled(isEnabled(DemoOptions.SUBTITLE_SIZE));
        opacity.setEnabled(isEnabled(DemoOptions.SUBTITLE_OPACITY));
        color.setEnabled(isEnabled(DemoOptions.SUBTITLE_COLOR));

        preview.setFontSize(pixels).setColor(ColorOf(chosen, alpha))
                .setText(options.get(DemoOptions.SUBTITLES) ? "- Is anybody there?" : " ");
    }

    private <T> String labelOf(Option<T> option) {
        return options.registered(option).label() + "  " + options.registered(option).text(options.get(option));
    }

    private boolean isEnabled(Option<?> option) { return options.registered(option).isEnabled(options); }

    private static Color4f ColorOf(ESubtitleColor color, float alpha) {
        switch (color) {
            case YELLOW:
                return new Color4f(1f, 0.85f, 0.25f, alpha);
            case CYAN:
                return new Color4f(0.4f, 0.9f, 1f, alpha);
            default:
                return new Color4f(1f, 1f, 1f, alpha);
        }
    }

    public String state() {
        return options.get(DemoOptions.SUBTITLES) + ", " + options.get(DemoOptions.SUBTITLE_SIZE) + ", "
                + options.get(DemoOptions.SUBTITLE_OPACITY) + ", " + options.get(DemoOptions.SUBTITLE_COLOR);
    }

    public void display() {
        group.display();
        for (Text label : labels)
            label.display();
    }

    public void unload() {
        if (group == null)
            return;
        group.unload();
        for (Text label : labels)
            label.unload();
        labels.clear();
        style.unload();
        sliderStyle.unload();
        checked.unload();
        unchecked.unload();
        group = null;
    }
}
