package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.EnumSelector;
import io.github.mightycode.mightylib.graphics.gui.HorizontalSlider;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.gui.VerticalSlider;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

/**
 * GUI widgets, two zones of a fixed interface (DemoZones.screen). widgets: the square goes back and forth with the
 * tweening type chosen in the EnumSelector; the horizontal slider sets its size, the vertical slider the amplitude of
 * the shake that Enter starts (Shaking2D driven by a Vector2fTweening going from the amplitude to zero). textfield: a
 * TextField and the focus of the window. Click the field to type (Ctrl+A/C/X/V, arrows, Home/End, mouse selection);
 * Escape, Enter, Up, Down or a click elsewhere give the focus back. While the field has it, the scene sees no key
 * (Page Down included): the Enter counter only counts the presses the scene saw (Enter in the field submits it, it is
 * not one); Escape with the scene holding the focus goes back to the menu.
 * Check: python tools/scenario.py "scene GUIWidgets2D" wait-loaded "zone textfield" "?gl summary"
 */
public class GUIWidgets2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] WIDGETS = {20, 60, 1240, 400};
    private static final float[] TEXT_FIELD = {20, 520, 1240, 180};

    // The track of the square, in the zone widgets
    private static final float LEFT = 60f;
    private static final float RIGHT = 1100f;
    private static final float TRACK_Y = 270f;
    private static final float TRAVEL_TIME = 2f;
    private static final float SHAKE_TIME = 0.7f;

    private static final Color4f TEXT_COLOR = new Color4f(1, 1, 1, 1);

    private EnumSelector<ETweeningType> typeSelector;
    private HorizontalSlider sizeSlider;
    private VerticalSlider amplitudeSlider;

    private RectangleRenderer square;
    private RectangleRenderer track;
    private Text info;
    private String shownInfo;

    private FloatTweening travel;
    private Shaking2D shaking;
    private final Vector2f shake = new Vector2f();

    private TextField field;
    private Text fieldInfo;
    private String shownFieldInfo;
    private int changes;
    private int submissions;
    private int enterSeenByScene;
    private String lastSubmitted = "";
    private String leftWith = "";
    private boolean hadFocus;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("ENTER shakes the square, when the scene has the focus",
                        "A click on the field gives it the focus; ESCAPE, ENTER, UP, DOWN or a click elsewhere "
                                + "give it back",
                        "ESCAPE goes back to the menu, when the scene has the focus")
                .commands("input ENTER",
                        "input mouse 300 560",
                        "input click",
                        "input text \"hello\"");

        setClearColor(0.1f, 0.1f, 0.12f);
        context().getMouseManager().setCursor(true);

        zones = DemoZones.screen(this)
                .place("widgets", WIDGETS[0], WIDGETS[1], WIDGETS[2], WIDGETS[3])
                .place("textfield", TEXT_FIELD[0], TEXT_FIELD[1], TEXT_FIELD[2], TEXT_FIELD[3]);

        launchWidgets();
        launchTextField();
    }

    private void launchWidgets() {
        IInputManager input = context().getInputManager();

        typeSelector = new EnumSelector<>(ETweeningType.values(), context(), new Vector2f(40, 80), 360);
        typeSelector.init(ActionId.LEFT_CLICK);

        sizeSlider = new HorizontalSlider(screenCamera2D(), input, context().getMouseManager(),
                new Vector2f(LEFT, 390), new Vector2f(RIGHT - LEFT, 50), 20f, 200f);
        sizeSlider.init(ActionId.LEFT_CLICK);
        sizeSlider.setValue(100);

        amplitudeSlider = new VerticalSlider(screenCamera2D(), input, context().getMouseManager(),
                new Vector2f(1160, 100), new Vector2f(60, 340), 0f, 40f);
        amplitudeSlider.init(ActionId.LEFT_CLICK);
        amplitudeSlider.setValue(15);

        track = new RectangleRenderer("colorShape2D");
        track.setColorMode(new Color4f(0.2f, 0.22f, 0.28f, 1f));
        track.setReferenceCamera(screenCamera2D());
        track.setPosition(new Vector2f(LEFT, TRACK_Y - 5));
        track.setSizePix(RIGHT - LEFT, 10);

        square = new RectangleRenderer("colorShape2D");
        square.setColorMode(new Color4f(0.95f, 0.8f, 0.2f, 1f));
        square.setReferenceCamera(screenCamera2D());

        info = text(440, 90, 24);
        shownInfo = null;

        startTravel();
    }

    private void launchTextField() {
        field = new TextField(context(), 40, 540, 600, 56, engine().config().getDefaultFont(), 30);
        field.setHint("Type something...");

        fieldInfo = text(680, 530, 22);
        shownFieldInfo = null;
        showTexts();
    }

    // A text of the scene at this left top corner, in virtual pixels
    private Text text(float x, float y, float size) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(TEXT_COLOR)
                .setPosition(new Vector2f(x, y));
        text.setReferenceCamera(screenCamera2D());
        return text;
    }

    private float squareSize() {
        return (float) sizeSlider.getCurrentValue();
    }

    // The tweening goes from LEFT to RIGHT : the square stays inside the track whatever its size
    private float squareX() {
        float progress = (travel.value() - LEFT) / (RIGHT - LEFT);
        return LEFT + progress * (RIGHT - LEFT - squareSize());
    }

    private void startTravel() {
        travel = new FloatTweening();
        travel.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(typeSelector.getSelected(), ETweeningBehaviour.InOut)
                .initTwoValue(TRAVEL_TIME, LEFT, RIGHT);
    }

    private void startShake() {
        float amplitude = (float) amplitudeSlider.getCurrentValue();

        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(SHAKE_TIME, new Vector2f(amplitude, amplitude), new Vector2f(0, 0));

        shaking = new Shaking2D(decay);
    }

    @Override
    public void update() {
        super.update();

        IInputManager input = context().getInputManager();

        typeSelector.update();
        sizeSlider.update();
        amplitudeSlider.update();

        if (typeSelector.isUpdated())
            startTravel();

        travel.update();
        if (shaking != null) {
            shaking.update();

            if (shaking.isFinished())
                shaking = null;
        }

        field.update();
        if (field.isChanged())
            ++changes;
        if (field.isSubmitted()) {
            ++submissions;
            lastSubmitted = field.getText();
        }
        // A key gives the focus back, or else a click elsewhere
        if (field.getLeftWith() != -1)
            leftWith = KeyName(field.getLeftWith());
        else if (hadFocus && !field.hasFocus())
            leftWith = "a click elsewhere";
        hadFocus = field.hasFocus();

        // While the field has the focus, the scene sees none of these
        if (input.inputPressed(ActionId.ENTER)) {
            ++enterSeenByScene;
            startShake();
        }

        if (input.inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());

        showTexts();
    }

    // Each text set again only when it changes
    private void showTexts() {
        String widgets = "Type: " + typeSelector.getSelectedName()
                + "    size: " + Math.round(sizeSlider.getCurrentValue())
                + "    amplitude: " + Math.round(amplitudeSlider.getCurrentValue());
        if (!widgets.equals(shownInfo)) {
            shownInfo = widgets;
            info.setText(widgets);
        }

        String focus = "Focus: " + (field.hasFocus() ? "the field" : "the scene")
                + "\nChanges: " + changes
                + "\nSubmitted: " + submissions + " (last: \"" + lastSubmitted + "\")"
                + "\nFocus given back by: " + (leftWith.isEmpty() ? "-" : leftWith)
                + "\nEnter seen by the scene: " + enterSeenByScene;
        if (!focus.equals(shownFieldInfo)) {
            shownFieldInfo = focus;
            fieldInfo.setText(focus);
        }
    }

    private static String KeyName(int key) {
        switch (key) {
            case GLFW_KEY_ESCAPE:
                return "Escape";
            case GLFW_KEY_UP:
                return "Up";
            case GLFW_KEY_DOWN:
                return "Down";
            default:
                return "Enter";
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        float size = squareSize();
        if (shaking == null)
            shake.zero();
        else
            shaking.value(shake);

        track.display();

        square.setSizePix(size, size);
        square.setPosition(new Vector2f(squareX() + shake.x, TRACK_Y - size / 2f + shake.y));
        square.display();

        info.display();

        sizeSlider.display();
        amplitudeSlider.display();
        typeSelector.display();

        field.display();
        fieldInfo.display();

        zones.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (square == null)
            return;

        typeSelector.unload();
        sizeSlider.unload();
        amplitudeSlider.unload();
        square.unload();
        track.unload();
        info.unload();
        field.unload();
        fieldInfo.unload();
    }
}
