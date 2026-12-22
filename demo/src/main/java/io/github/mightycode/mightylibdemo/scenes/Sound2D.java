package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.HorizontalSlider;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.sound.VoicesZone;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Sounds to listen to, three zones of a fixed interface (DemoZones.screen). formats: the same sound loaded in each
 * supported format (ogg, wav, mp3, flac) through the batch "soundformats" (with the chime), each line shows the
 * state of its sound and plays it when the mouse enters it (ENTER plays the next one). voices: more sounds
 * than the voices of the engine (VoicesZone). positional: a looping chime
 * follows a square that goes back and forth, the listener at the middle of its track (use headphones), its volume set
 * by the slider.
 * ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Sound2D" wait-loaded "input key C" "input key B" "?sounds"
 */
public class Sound2D extends Scene {
    // The zones, in virtual pixels of the window of 1280 x 720: {left, top, width, height}
    private static final float[] FORMATS_ZONE = {20, 60, 1240, 140};
    private static final float[] VOICES = {20, 236, 1240, 140};
    private static final float[] POSITIONAL = {20, 420, 1240, 280};

    private static final String[] SOUNDS = {"selectogg", "selectwav", "selectmp3", "selectflac"};
    private static final String[] FORMATS = {"ogg", "wav", "mp3", "flac"};
    private static final float LINE_SIZE = 20f;
    private static final float LINE_GAP = 31f;
    private static final Color4f TEXT_COLOR = new Color4f(1f);

    // The track of the chime, in the zone positional: the listener at its middle, the middle of the zone
    private static final float LEFT = 60f;
    private static final float RIGHT = 1220f;
    private static final float TRACK_Y = 560f;
    private static final float SQUARE = 40f;
    private static final float LISTENER = 16f;
    private static final float TRAVEL_TIME = 3f;
    // Distance between the listener and the line of the square, in sound units
    private static final float SOUND_DEPTH = 2f;
    private static final float DEFAULT_VOLUME = 0.6f;

    private final List<Text> lines = new ArrayList<>();
    private final List<String> shownLines = new ArrayList<>();
    private int next;
    private int lastPlayed = -1;
    // Line under the mouse at the previous tick, a sound is played when it changes
    private int hovered = -1;

    private VoicesZone voices;

    private HorizontalSlider volumeSlider;
    private RectangleRenderer track;
    private RectangleRenderer square;
    private RectangleRenderer listener;
    private Text volumeText;
    private String shownVolume;
    private FloatTweening travel;
    private ISound chime;

    private DemoHelp demoHelp;
    private DemoZones zones;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{ "soundformats" };
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("The mouse over a line of format plays its sound",
                        "ENTER plays the next format",
                        demoHelp.key(VoicesZone.CHIMES) + " adds looping chimes, " + demoHelp.key(VoicesZone.STOP)
                                + " stops them, their slider sets their pitch",
                        demoHelp.key(VoicesZone.BURST) + " launches a burst of short sounds",
                        demoHelp.key(VoicesZone.PAUSE) + " pauses the time of the game: the chimes added and the "
                                + "bursts wait, the positional chime goes on",
                        "The last slider sets the volume of the positional chime: use headphones",
                        "ESCAPE goes back to the menu")
                .commands("input ENTER",
                        "sounds");

        setClearColor(0.2f, 0.2f, 0.2f);
        context().getMouseManager().setCursor(true);

        zones = DemoZones.screen(this)
                .place("formats", FORMATS_ZONE[0], FORMATS_ZONE[1], FORMATS_ZONE[2], FORMATS_ZONE[3])
                .place("voices", VOICES[0], VOICES[1], VOICES[2], VOICES[3])
                .place("positional", POSITIONAL[0], POSITIONAL[1], POSITIONAL[2], POSITIONAL[3]);

        for (int i = 0; i < SOUNDS.length; ++i) {
            lines.add(text(new Vector2f(FORMATS_ZONE[0] + 40, FORMATS_ZONE[1] + 10 + LINE_GAP * i), LINE_SIZE));
            shownLines.add(" ");
        }
        showLines();

        voices = new VoicesZone(this, VOICES, "selectwav");
        voices.launch();
        launchPositional();
    }

    private void launchPositional() {
        volumeSlider = new HorizontalSlider(screenCamera2D(), context().getInputManager(),
                context().getMouseManager(), new Vector2f(LEFT, 620), new Vector2f(RIGHT - LEFT, 40), 0f, 1f);
        volumeSlider.init(ActionId.LEFT_CLICK);
        volumeSlider.setValue(DEFAULT_VOLUME);

        volumeText = text(new Vector2f(LEFT, POSITIONAL[1] + 16), 22);
        shownVolume = null;

        track = rectangle(new Color4f(0.3f, 0.32f, 0.38f, 1f));
        track.setPosition(new Vector2f(LEFT, TRACK_Y - 5));
        track.setSizePix(RIGHT - LEFT, 10);

        listener = rectangle(new Color4f(1f));
        listener.setPosition(new Vector2f((LEFT + RIGHT - LISTENER) / 2f, TRACK_Y + 20));
        listener.setSizePix(LISTENER, LISTENER);

        square = rectangle(new Color4f(0.95f, 0.8f, 0.2f, 1f));
        square.setSizePix(SQUARE, SQUARE);

        travel = new FloatTweening();
        travel.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .initTwoValue(TRAVEL_TIME, LEFT, RIGHT - SQUARE);

        // The listener sits at the middle of the track, the looping chime follows the square
        engine().sound().getListener().setPosition(toSoundSpace(new Vector2f((LEFT + RIGHT) / 2f, TRACK_Y)));

        // The volume falls slowly with the distance: still audible at the ends of the track. Stops with the scene
        chime = engine().sound().play(new SoundSettings("chime").node("music").volume(DEFAULT_VOLUME).loop()
                .referenceDistance(2).position(soundPosition()));
    }

    private Text text(Vector2f position, float size) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(TEXT_COLOR)
                .setText(" ");
        text.setReferenceCamera(screenCamera2D());
        return text;
    }

    private RectangleRenderer rectangle(Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setColorMode(color);
        rectangle.setReferenceCamera(screenCamera2D());
        return rectangle;
    }

    // Pixels to sound units: the track is about 12 units long
    private static Vector2f toSoundSpace(Vector2f pixels) {
        return new Vector2f(pixels).div(100f);
    }

    /*
     * OpenAL pans from the direction of the source, not its distance: on the listener's line, the direction is only
     * full left or full right. The source is put in front of the listener (it faces -z), so the angle changes smoothly
     * along the track (about -70 to 70 degrees).
     */
    private Vector3f soundPosition() {
        return new Vector3f(toSoundSpace(new Vector2f(travel.value() + SQUARE / 2f, TRACK_Y)), -SOUND_DEPTH);
    }

    private String state(int index) {
        SoundData data = resources().getResource(SoundData.class, SOUNDS[index]);
        String state = data.hasFailed() ? " (failed)" : data.isLoaded() ? "" : " (loading)";
        return (index == lastPlayed ? "> " : "  ") + "Play the sound in " + FORMATS[index] + state;
    }

    // The box of the text with a margin at its sides, in virtual pixels (the texts are on the screen camera)
    private int lineUnderMouse() {
        Vector2f mouse = screenCamera2D().transformPosition(context().getMouseManager().pos());

        for (int i = 0; i < lines.size(); ++i) {
            Vector2f position = lines.get(i).leftUpPosition();
            Vector2f size = lines.get(i).size();

            if (mouse.x >= position.x - size.x * 0.1f && mouse.x <= position.x + size.x * 1.1f
                    && mouse.y >= position.y && mouse.y <= position.y + size.y)
                return i;
        }

        return -1;
    }

    private void play(int index) {
        // At the listener: the listener is moved to the track of the chime, a sound at the origin would be ~8 units
        // away and nearly silent
        engine().sound().play(new SoundSettings(SOUNDS[index]).node("noise").volume(0.2f).relative());

        lastPlayed = index;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        if (context().getInputManager().inputPressed(ActionId.ENTER)) {
            play(next);
            next = (next + 1) % SOUNDS.length;
        }

        int under = lineUnderMouse();
        if (under != hovered && under != -1)
            play(under);
        hovered = under;
        showLines();

        voices.update();
        volumeSlider.update();
        travel.update();
        square.setPosition(new Vector2f(travel.value(), TRACK_Y - SQUARE / 2f));
        updateChime();

        String volume = "Volume of the chime: " + Math.round(volumeSlider.getCurrentValue() * 100) + " %"
                + "    the listener: the white square, in the middle";
        if (!volume.equals(shownVolume)) {
            shownVolume = volume;
            volumeText.setText(volume);
        }
    }

    // Each line set again only when it changes
    private void showLines() {
        for (int i = 0; i < lines.size(); ++i) {
            String line = state(i);
            if (!line.equals(shownLines.get(i))) {
                shownLines.set(i, line);
                lines.get(i).setText(line);
            }
        }
    }

    private void updateChime() {
        chime.setPosition(soundPosition()).setVolume((float) volumeSlider.getCurrentValue());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (Text line : lines)
            line.display();
        voices.display();

        volumeText.display();
        track.display();
        listener.display();
        square.display();
        volumeSlider.display();

        zones.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        for (Text line : lines)
            line.unload();
        lines.clear();
        shownLines.clear();
        if (voices != null)
            voices.unload();

        if (square == null)
            return;

        // The chime stops with the scene; the listener goes back to the origin
        engine().sound().getListener().setPosition(new Vector2f());

        volumeSlider.unload();
        volumeText.unload();
        track.unload();
        listener.unload();
        square.unload();
    }
}
