package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EIconPlace;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUIList;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * GUI widgets, the zones of a fixed interface (DemoZones.screen). widgets: the square goes back and forth with the
 * tweening type chosen in the ValueSelector; the horizontal slider sets its size, the vertical slider the amplitude of
 * the shake that Enter starts (Shaking2D driven by a Vector2fTweening going from the amplitude to zero). textfield: a
 * TextField and the focus of the window. Click the field to type (Ctrl+A/C/X/V, arrows, Home/End, mouse selection);
 * Escape, Enter, Up, Down or a click elsewhere give the focus back. While the field has it, the scene sees no key
 * (Page Down included): the Enter counter only counts the presses the scene saw (Enter in the field submits it, it is
 * not one); Escape with the scene holding the focus goes back to the menu. svg-gui: buttons drawn by their style
 * (ButtonStyle): the four states of one SVG file (SVGDrawable, a group per state), a wide button in nine-slice, an
 * icon with a text and an icon alone, a ScrollList of SVG rows, a pixel art frame in nine-slice (TextureDrawable); T
 * draws the icons in texture or in vector. menu: a TextMenu, a column of texts with one entry always selected; an entry
 * disables the one below it, that one hides the last one, disabled from the start; a sound for a move, one for a
 * validation. Enter validates it and shakes the square: every zone works at once.
 * Check: python tools/scenario.py "scene GUIWidgets2D" wait-loaded "zone textfield" "?gl summary"
 */
public class GUIWidgets2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] WIDGETS = {20, 60, 640, 400};
    private static final float[] SVG_GUI = {680, 60, 580, 400};
    private static final float[] TEXT_FIELD = {20, 520, 940, 180};
    private static final float[] MENU = {980, 520, 280, 180};

    // The track of the square, in the zone widgets
    private static final float LEFT = 60f;
    private static final float RIGHT = 560f;
    private static final float TRACK_Y = 290f;
    private static final float TRAVEL_TIME = 2f;
    private static final float SHAKE_TIME = 0.7f;

    private static final Color4f TEXT_COLOR = new Color4f(1, 1, 1, 1);

    private ButtonStyle selectorStyle, arrowStyle;
    private ValueSelector<ETweeningType> typeSelector;
    private SliderStyle sliderStyle;
    private Slider sizeSlider;
    private Slider amplitudeSlider;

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

    // The zone svg-gui: the styles (owned by the scene), the buttons, a list of SVG rows
    private ButtonStyle svgStyle, iconStyle, iconAloneStyle, pixelStyle, rowStyle;
    private SVGDrawable playIcon, gearIcon;
    private GUIList buttons;
    private final List<String> buttonNames = new ArrayList<>();
    private ScrollList svgList;
    private Text svgInfo;
    private String shownSvgInfo;
    private String lastActivated = "-";

    // The zone menu: its entries change each other
    private TextMenu menu;
    private Text menuInfo;

    private DemoHelp demoHelp;
    private DemoZones zones;

    // The files of the zones svg-gui and menu (assets/demo/batchs/gui.batch)
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"gui"};
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ENTER shakes the square, when the scene has the focus",
                        "Clicking a button or a row of the zone svg-gui activates it",
                        demoHelp.key(GLFW_KEY_W) + " and " + demoHelp.key(GLFW_KEY_S)
                                + " choose an entry of the zone menu, ENTER or a click on it validates it",
                        demoHelp.key(GLFW_KEY_T) + " draws the icons of the zone svg-gui in texture or in vector",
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
                .place("svg-gui", SVG_GUI[0], SVG_GUI[1], SVG_GUI[2], SVG_GUI[3])
                .place("textfield", TEXT_FIELD[0], TEXT_FIELD[1], TEXT_FIELD[2], TEXT_FIELD[3])
                .place("menu", MENU[0], MENU[1], MENU[2], MENU[3]);

        launchWidgets();
        launchSVGGui();
        launchTextField();
        launchMenu();
    }

    private void launchWidgets() {
        selectorStyle = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(0.85f, 0.87f, 0.92f, 1f))
                .setColor(EGUIState.HOVERED, new Color4f(1f)).setColor(EGUIState.PRESSED, new Color4f(1f)));
        arrowStyle = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, new Color4f(0.5f))
                .setTextColor(EGUIState.PRESSED, new Color4f(0.5f));
        typeSelector = new ValueSelector<>(context(), selectorStyle, arrowStyle, List.of(ETweeningType.values()))
                .setPosition(40, 80).setSize(360, 56).setFontSize(24).onChange(type -> startTravel());

        sliderStyle = new SliderStyle();
        sizeSlider = new Slider(context(), sliderStyle, EOrientation.HORIZONTAL, 20, 200)
                .setPosition(LEFT, 400).setSize(RIGHT - LEFT, 40).setValue(100);
        amplitudeSlider = new Slider(context(), sliderStyle, EOrientation.VERTICAL, 0, 40)
                .setPosition(590, 100).setSize(50, 340).setValue(15);

        track = new RectangleRenderer("colorShape2D");
        track.setColorMode(new Color4f(0.2f, 0.22f, 0.28f, 1f));
        track.setReferenceCamera(screenCamera2D());
        track.setPosition(new Vector2f(LEFT, TRACK_Y - 5));
        track.setSizePix(RIGHT - LEFT, 10);

        square = new RectangleRenderer("colorShape2D");
        square.setColorMode(new Color4f(0.95f, 0.8f, 0.2f, 1f));
        square.setReferenceCamera(screenCamera2D());

        info = text(40, 150, 24);
        shownInfo = null;

        startTravel();
    }

    // The buttons of the zone svg-gui, in a GUIList (mouse, activation by a click)
    private void launchSVGGui() {
        Color4f white = new Color4f(1f, 1f, 1f, 1f);
        Color4f gray = new Color4f(0.85f, 0.88f, 0.95f, 1f);
        svgStyle = new ButtonStyle().setBackground(new SVGDrawable("gui-button"))
                .setTextColor(EGUIState.NORMAL, white).setTextColor(EGUIState.DISABLED, gray);
        playIcon = new SVGDrawable("gui-play").setCurrentColor(white);
        iconStyle = new ButtonStyle().setBackground(svgStyle.background()).setIcon(playIcon).setIconSize(24, 24)
                .setPadding(10, 4, 10, 4).setTextColor(EGUIState.NORMAL, white);
        gearIcon = new SVGDrawable("gear");
        iconAloneStyle = new ButtonStyle().setBackground(svgStyle.background()).setIcon(gearIcon)
                .setIconSize(30, 30).setIconPlace(EIconPlace.ALONE);
        // Pixel art: the frame of 16 x 16 pixels, its corners of 4 drawn twice as big; lit by the tint
        pixelStyle = new ButtonStyle().setBackground(new TextureDrawable("pixelFrame").setNineSlice(4, 4, 4, 4)
                .setCornerScale(2).setTint(EGUIState.NORMAL, new Color4f(0.85f, 0.85f, 0.85f, 1f))
                .setTint(EGUIState.HOVERED, white).setTint(EGUIState.PRESSED, new Color4f(0.65f, 0.65f, 0.65f, 1f)))
                .setTextColor(EGUIState.NORMAL, new Color4f(0.1f, 0.08f, 0.05f, 1f));

        buttons = new GUIList(context().getInputManager(), context().getMouseManager());
        buttons.setupActivationActions(ActionId.LEFT_CLICK);
        String[] row = {"Play", "Options", "Credits", "Locked"};
        for (int i = 0; i < row.length; ++i)
            addButton(svgStyle, row[i], 690 + i * 140, 80, 130, 40).setEnabled(i < row.length - 1);
        addButton(svgStyle, "A wide button: its corners kept (nine-slice)", 690, 140, 560, 48);
        addButton(iconStyle, "Start", 690, 208, 170, 44);
        addButton(iconAloneStyle, "Settings", 875, 208, 44, 44);
        addButton(pixelStyle, "Pixel art", 935, 208, 200, 44);

        rowStyle = new ButtonStyle().setBackground(new SVGDrawable("gui-row"))
                .setTextColor(EGUIState.NORMAL, white);
        svgList = new ScrollList(context(), 690, 272, 300, 180, 36, engine().config().getDefaultFont(), 20f);
        svgList.setRowStyle(rowStyle);
        List<String> items = new ArrayList<>();
        for (int i = 1; i <= 12; ++i)
            items.add("Save slot " + i);
        svgList.setItems(items);
        svgList.setupActivationActions(ActionId.LEFT_CLICK);

        svgInfo = text(1010, 276, 20);
        shownSvgInfo = null;
    }

    private Button addButton(ButtonStyle style, String name, float x, float y, float width, float height) {
        Button button = new Button(context(), style);
        button.setPosition(x, y).setSize(width, height);
        // An icon alone draws no text: its name is only shown by the activation
        button.setText(style.iconPlace() == EIconPlace.ALONE ? "" : name).text().setFontSize(20);
        buttons.put(buttonNames.size(), button);
        buttonNames.add(name);
        return button;
    }

    private void launchTextField() {
        field = new TextField(context(), 40, 540, 600, 56, engine().config().getDefaultFont(), 30);
        field.setHint("Type something...");

        fieldInfo = text(680, 530, 22);
        shownFieldInfo = null;
        showTexts();
    }

    private void launchMenu() {
        menu = new TextMenu(context());
        menu.setPosition(MENU[0] + MENU[2] * 0.5f, MENU[1] + 24).setSpacing(32).setFontSize(22)
                .setupActions(ActionId.SELECT_UP, ActionId.SELECT_DOWN, ActionId.ENTER)
                .setClickActions(ActionId.LEFT_CLICK)
                .setMoveSound(resources().getResource(SoundData.class, "menumove"))
                .setValidateSound(resources().getResource(SoundData.class, "menuvalidate"));
        Color4f selected = new Color4f(0.95f, 0.8f, 0.2f, 1f);
        menu.style().setTextColor(EGUIState.NORMAL, TEXT_COLOR).setTextColor(EGUIState.HOVERED, selected)
                .setTextColor(EGUIState.PRESSED, selected);

        menuInfo = text(MENU[0] + 12, MENU[1] + 146, 20);
        menuInfo.setText("Last: -");

        menu.add("Play", () -> menuInfo.setText("Last: Play"));
        TextMenuEntry lock = menu.add("Lock the next");
        TextMenuEntry hide = menu.add("Hide the last");
        TextMenuEntry last = menu.add("Locked").setEnabled(false);
        lock.setAction(() -> {
            hide.setEnabled(!hide.isEnabled());
            lock.setLabel(hide.isEnabled() ? "Lock the next" : "Unlock the next");
        });
        hide.setAction(() -> {
            last.setVisible(!last.isVisible());
            hide.setLabel(last.isVisible() ? "Hide the last" : "Show the last");
        });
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

        typeSelector.update(input, ActionId.LEFT_CLICK);
        sizeSlider.update(input, ActionId.LEFT_CLICK);
        amplitudeSlider.update(input, ActionId.LEFT_CLICK);

        travel.update();
        if (shaking != null) {
            shaking.update();

            if (shaking.isFinished())
                shaking = null;
        }

        buttons.update();
        Integer activated = buttons.getActivated();
        if (activated != null)
            lastActivated = buttonNames.get(activated);
        svgList.update();
        Integer row = svgList.getActivated();
        if (row != null)
            lastActivated = "Save slot " + (row + 1);
        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_T)) {
            ESVGDrawMode mode = playIcon.getDrawMode() == ESVGDrawMode.TEXTURE ? ESVGDrawMode.VECTOR
                    : ESVGDrawMode.TEXTURE;
            playIcon.setDrawMode(mode);
            gearIcon.setDrawMode(mode);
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

        menu.update();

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

        String svg = "Icons: " + (playIcon.getDrawMode() == ESVGDrawMode.TEXTURE ? "texture" : "vector")
                + "\nActivated: " + lastActivated;
        if (!svg.equals(shownSvgInfo)) {
            shownSvgInfo = svg;
            svgInfo.setText(svg);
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

        buttons.display();
        svgList.display();
        svgInfo.display();

        field.display();
        fieldInfo.display();

        menu.display();
        menuInfo.display();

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
        selectorStyle.unload();
        arrowStyle.unload();
        sizeSlider.unload();
        amplitudeSlider.unload();
        sliderStyle.unload();
        square.unload();
        track.unload();
        info.unload();
        field.unload();
        fieldInfo.unload();
        menu.unload();
        menuInfo.unload();

        buttons.unload();
        svgList.unload();
        svgInfo.unload();
        // The background of the gui-button is shared by four styles: unloaded once, by its first one
        svgStyle.unload();
        playIcon.unload();
        gearIcon.unload();
        pixelStyle.unload();
        rowStyle.unload();
    }
}
