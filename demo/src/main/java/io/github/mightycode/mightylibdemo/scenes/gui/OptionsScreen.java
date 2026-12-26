package io.github.mightycode.mightylibdemo.scenes.gui;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * A screen written by the demo, registered under its identifier: widgets in the group of the screen, which hides the
 * menu it was opened from. The field takes the first Escape, the screen the next one. Nothing it changes is kept.
 */
public final class OptionsScreen extends Screen {
    public static final Identifier IDENTIFIER = Identifier.parse("demo:options");

    private static final float WIDTH = 400, HEIGHT = 40, TOP = 260, STEP = 60;

    private ButtonStyle style;
    private SliderStyle sliderStyle;
    private ColorDrawable checked, unchecked;
    private Button back;
    private Text title;

    public OptionsScreen() {
        setHidesBelow(true);
        setVeil(new Color4f(0.05f, 0.05f, 0.1f, 0.9f));
    }

    @Override
    protected void launch() {
        style = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(0.25f, 0.28f, 0.36f, 1f))
                .setColor(EGUIState.HOVERED, new Color4f(0.3f, 0.45f, 0.75f, 1f)))
                .setTextColor(EGUIState.NORMAL, ColorList.White());
        sliderStyle = new SliderStyle();
        checked = new ColorDrawable(new Color4f(0.35f, 0.8f, 0.4f, 1f));
        unchecked = new ColorDrawable(new Color4f(0.1f, 0.1f, 0.12f, 1f));

        float center = screenCamera2D().getViewWidth() * 0.5f;
        title = new Text();
        title.setReferenceCamera(screenCamera2D());
        title.setFontSize(48).setColor(ColorList.White()).setReference(EDirection.Up)
                .setPosition(new Vector2f(center, 170)).setText("Options");

        float left = center - WIDTH * 0.5f;
        group().add(new Slider(context(), sliderStyle, EOrientation.HORIZONTAL, 0, 100))
                .setPosition(left, TOP).setSize(WIDTH, HEIGHT).setStep(5).setValue(50);
        CheckBox box = group().add(new CheckBox(context(), style, checked, unchecked));
        box.setPosition(left, TOP + STEP).setSize(WIDTH, HEIGHT).setLabel("Subtitles").text().setFontSize(22);
        group().add(new TextField(context(), left, TOP + 2 * STEP, WIDTH, HEIGHT, engine().config().getDefaultFont(),
                22)).setHint("Name...");
        back = group().add(new Button(context(), style));
        back.setPosition(left, TOP + 3 * STEP).setSize(WIDTH, HEIGHT).setText("Back").text().setFontSize(22);
    }

    @Override
    protected void update() {
        if (group().activated() == back)
            back();
    }

    @Override
    protected void display() { title.display(); }

    @Override
    protected void unload() {
        title.unload();
        style.unload();
        sliderStyle.unload();
        checked.unload();
        unchecked.unload();
    }
}
