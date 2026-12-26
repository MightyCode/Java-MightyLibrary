package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundFalloff;
import io.github.mightycode.mightylib.sounds.ISoundListener;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Z;

/**
 * A small map seen from above, with sounds placed in it: four chimes that stay, at different pitches, and one that goes
 * back and forth (a target followed), each heard up to its range only. The listener goes from the character, moved by
 * the player, to the moving chime, to the center of the camera, then to the visitor of the room of the entities
 * (EntitiesZone) unless the room is left; a short sound is played once under the mouse, or on a side without any
 * place. The drawing of the sounds (listener, points, ranges) is on. The world camera of the scene does not move: a
 * unit is a pixel of the interface.
 */
public final class PlacedZone {
    /** The listener goes to its next place. */
    public static final int LISTENER = GLFW_KEY_L;
    /** Plays a short sound under the mouse. */
    public static final int SHOT = GLFW_KEY_N;
    /** Plays the short sound on a side given by the call, the left then the right: no place, whatever the listener. */
    public static final int SIDE = GLFW_KEY_Z;

    private static final String NODE = "music";
    private static final String[] LISTENER_NAMES = {"the character", "the moving chime", "the center of the camera",
            "the visitor of the room"};
    static final int CHARACTER = 0;
    static final int VISITOR = 3;
    // From the left of the zone and from its top; the pitch
    private static final float[][] CHIMES = {{110, 170, 0.7f}, {330, 85, 0.85f}, {540, 170, 1.2f}, {750, 85, 1.5f}};
    private static final float RANGE = 130;
    private static final float FULL_VOLUME_RADIUS = 25;
    private static final float PAN_WIDTH = 150;
    private static final float DEFAULT_VOLUME = 0.6f;
    private static final float SHOT_VOLUME = 0.4f;

    private static final float MARGIN = 40;
    private static final float MAP_TOP = 44;
    private static final float MAP_BOTTOM = 206;
    private static final float SQUARE = 18;
    private static final float TRAVEL_TIME = 5;
    // In pixels per second
    private static final float CHARACTER_SPEED = 260;

    private final Scene scene;
    private final float[] rect;
    private final String shortSound;
    private final EntitiesZone entities;

    private final List<ISound> chimes = new ArrayList<>();
    private final List<RectangleRenderer> squares = new ArrayList<>();
    private final Vector2f character = new Vector2f();
    private final Vector2f mover = new Vector2f();
    // Read at each tick by the listener and by the moving chime
    private final ITarget2D[] listenerTargets = {out -> out.set(character), out -> out.set(mover)};
    private int listener;
    private boolean right;
    private FloatTweening travel;

    private RectangleRenderer map;
    private RectangleRenderer moverSquare;
    private RectangleRenderer characterSquare;
    private SliderStyle sliderStyle;
    private Slider volumeSlider;
    private Slider panSlider;
    private Text state;
    private String shownState;
    private Text sliders;
    private String shownSliders;

    // rect = {left, top, width, height} in virtual pixels; shortSound = the name of the sound played under the mouse;
    // entities = the zone whose visitor the sounds can be heard from
    public PlacedZone(Scene scene, float[] rect, String shortSound, EntitiesZone entities) {
        this.scene = scene;
        this.rect = rect.clone();
        this.shortSound = shortSound;
        this.entities = entities;
    }

    public void launch() {
        float width = rect[2] - 2 * MARGIN;
        map = rectangle(new Color4f(0.13f, 0.16f, 0.14f, 1f));
        map.setPosition(new Vector2f(rect[0] + MARGIN, rect[1] + MAP_TOP));
        map.setSizePix(width, MAP_BOTTOM - MAP_TOP);

        state = text(10);
        shownState = null;
        sliders = text(MAP_BOTTOM + 6);
        shownSliders = null;
        sliderStyle = new SliderStyle();
        EngineOptions options = scene.engine().options();
        volumeSlider = slider(rect[0] + MARGIN, width / 2 - MARGIN / 2, DEFAULT_VOLUME);
        panSlider = slider(rect[0] + rect[2] / 2 + MARGIN / 2, width / 2 - MARGIN / 2,
                options.get(EngineOptionKeys.PAN_STRENGTH));
        // The option of the player, kept: its effect gives it to the sound
        panSlider.onChange(value -> options.set(EngineOptionKeys.PAN_STRENGTH, (float) value));

        ISoundService sounds = scene.engine().sound();
        for (float[] chime : CHIMES) {
            float x = rect[0] + chime[0];
            float y = rect[1] + chime[1];
            RectangleRenderer square = square(new Color4f(0.35f, 0.65f, 0.95f, 1f));
            center(square, x, y);
            squares.add(square);
            chimes.add(sounds.play(settings().pitch(chime[2]).position(x, y)));
        }

        travel = new FloatTweening();
        travel.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .initTwoValue(TRAVEL_TIME, rect[0] + MARGIN + SQUARE, rect[0] + rect[2] - MARGIN - SQUARE);
        moverSquare = square(new Color4f(0.95f, 0.8f, 0.2f, 1f));
        moveMover();
        chimes.add(sounds.play(settings().falloff(ISoundFalloff.QUADRATIC).follow(listenerTargets[1])));

        characterSquare = square(new Color4f(1f));
        character.set(rect[0] + rect[2] / 2, rect[1] + (MAP_TOP + MAP_BOTTOM) / 2);
        listener = CHARACTER;
        listen(sounds.getListener());
        sounds.setDebugDrawEnabled(true);
    }

    private static SoundSettings settings() {
        return new SoundSettings("chime").node(NODE).volume(DEFAULT_VOLUME).loop().range(RANGE)
                .fullVolumeRadius(FULL_VOLUME_RADIUS).panWidth(PAN_WIDTH);
    }

    private Text text(float dy) {
        Text text = new Text();
        text.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(rect[0] + MARGIN, rect[1] + dy)).setColor(new Color4f(1f)).setText(" ");
        text.setReferenceCamera(scene.screenCamera2D());
        return text;
    }

    private Slider slider(float left, float width, float value) {
        return new Slider(scene.context(), sliderStyle, EOrientation.HORIZONTAL, 0, 1)
                .setPosition(left, rect[1] + MAP_BOTTOM + 34).setSize(width, 32).setValue(value);
    }

    private RectangleRenderer rectangle(Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setColorMode(color);
        rectangle.setReferenceCamera(scene.camera2D());
        return rectangle;
    }

    private RectangleRenderer square(Color4f color) {
        RectangleRenderer square = rectangle(color);
        square.setSizePix(SQUARE, SQUARE);
        return square;
    }

    private static void center(RectangleRenderer square, float x, float y) {
        square.setPosition(new Vector2f(x - SQUARE / 2, y - SQUARE / 2));
    }

    private void moveMover() {
        mover.set(travel.value(), rect[1] + (MAP_TOP + MAP_BOTTOM) / 2 + 10);
        center(moverSquare, mover.x, mover.y);
    }

    // The visitor is not there while the room is left
    static int NextListener(int listener, boolean roomIn) {
        int next = (listener + 1) % LISTENER_NAMES.length;
        return next == VISITOR && !roomIn ? CHARACTER : next;
    }

    private void listen(ISoundListener place) {
        if (listener < listenerTargets.length)
            place.follow(listenerTargets[listener]);
        else if (listener != VISITOR)
            place.followCamera();
        // Its script takes the listener
        entities.setVisited(listener == VISITOR);
    }

    public void update() {
        ISoundService sounds = scene.engine().sound();
        if (scene.context().getKeyboardManager().keyPressed(LISTENER)) {
            listener = NextListener(listener, entities.isIn());
            listen(sounds.getListener());
        }
        if (scene.context().getKeyboardManager().keyPressed(SHOT)) {
            Vector2f mouse = scene.camera2D().transformPosition(scene.context().getMouseManager().pos());
            sounds.playOnce(scene.engine().resources().getResource(SoundData.class, shortSound), NODE, SHOT_VOLUME,
                    1, mouse.x, mouse.y);
        }
        if (scene.context().getKeyboardManager().keyPressed(SIDE)) {
            sounds.playOnce(scene.engine().resources().getResource(SoundData.class, shortSound), NODE, SHOT_VOLUME,
                    1, right ? 1 : -1);
            right = !right;
        }

        // The move keys move one of the two characters
        if (listener != VISITOR)
            moveCharacter();
        travel.update();
        moveMover();

        volumeSlider.update(scene.context().getInputManager(), ActionId.LEFT_CLICK);
        panSlider.update(scene.context().getInputManager(), ActionId.LEFT_CLICK);
        // The option may change elsewhere (command option), and it has steps
        if (!panSlider.isGettingDragged())
            panSlider.setValue(scene.engine().options().get(EngineOptionKeys.PAN_STRENGTH));
        for (ISound chime : chimes)
            chime.setVolume((float) volumeSlider.getCurrentValue());
        show();
    }

    // Inside the map
    private void moveCharacter() {
        IInputManager inputs = scene.context().getInputManager();
        float step = CHARACTER_SPEED * GameTime.DeltaTime();
        float right = inputs.getValue(ActionId.MOVE_RIGHT_2D) - inputs.getValue(ActionId.MOVE_LEFT_2D);
        float down = inputs.getValue(ActionId.MOVE_DOWN_2D) - inputs.getValue(ActionId.MOVE_UP_2D);
        float half = SQUARE / 2;
        float left = rect[0] + MARGIN + half;
        float top = rect[1] + MAP_TOP + half;
        character.set(
                Math.max(left, Math.min(rect[0] + rect[2] - MARGIN - half, character.x + right * step)),
                Math.max(top, Math.min(rect[1] + MAP_BOTTOM - half, character.y + down * step)));
        center(characterSquare, character.x, character.y);
    }

    // Each text set again only when it changes
    private void show() {
        int heard = 0;
        for (ISound chime : chimes) {
            if (chime.distanceVolume() > 0)
                ++heard;
        }
        String line = "Listener: " + LISTENER_NAMES[listener] + "    chimes in range: " + heard + " / " + chimes.size();
        if (!line.equals(shownState)) {
            shownState = line;
            state.setText(line);
        }
        String values = "Volume of the chimes: " + Math.round(volumeSlider.getCurrentValue() * 100)
                + " %    strength of the pan (right slider): " + Math.round(panSlider.getCurrentValue() * 100) + " %";
        if (!values.equals(shownSliders)) {
            shownSliders = values;
            sliders.setText(values);
        }
    }

    public void display() {
        map.display();
        for (RectangleRenderer square : squares)
            square.display();
        moverSquare.display();
        characterSquare.display();
        state.display();
        sliders.display();
        volumeSlider.display();
        panSlider.display();
        scene.engine().sound().debugDraw(scene.debugDraw());
    }

    /** The chimes and the listener go with the scene; the drawing belongs to the engine. */
    public void unload() {
        if (state == null)
            return;
        ISoundService sounds = scene.engine().sound();
        sounds.setDebugDrawEnabled(false);
        chimes.clear();
        for (RectangleRenderer square : squares)
            square.unload();
        squares.clear();
        map.unload();
        moverSquare.unload();
        characterSquare.unload();
        state.unload();
        sliders.unload();
        volumeSlider.unload();
        panSlider.unload();
        sliderStyle.unload();
        state = null;
    }
}
