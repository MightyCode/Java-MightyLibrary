package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Y;

/**
 * The music of the game (engine().music()): a music of three layers played together (sounds/cave.music), whose mixes
 * bring each layer to its volume, then one made by the code, without end (GeneratedTune). A bar per layer, a click on
 * it sets its volume; the circle beats with the music. The world camera of the scene does not move: a unit is a pixel
 * of the interface.
 */
public final class MusicZone {
    /** Goes to the next music, in a fade: the cave, the one made by the code, none. */
    public static final int NEXT = GLFW_KEY_Y;
    /** Goes to the next mix of the music. */
    public static final int MIX = GLFW_KEY_X;
    /** Pauses and resumes the music. */
    public static final int PAUSE = GLFW_KEY_I;

    private static final String GENERATED = "generatedtune";
    private static final String[] MUSICS = {"cave", GENERATED};
    // Of the click on a bar, in seconds
    private static final float LAYER_FADE = 0.2f;

    private static final Color4f BACK = new Color4f(0.35f, 0.38f, 0.42f, 1f);
    private static final Color4f VOLUME = new Color4f(0.35f, 0.6f, 0.75f, 1f);
    private static final Color4f BEAT = new Color4f(0.95f, 0.8f, 0.2f, 1f);

    private static final float MARGIN = 12;
    private static final float FONT_SIZE = 16;
    private static final int MOST_LAYERS = 3;
    private static final float LAYER_Y = 72;
    private static final float LAYER_GAP = 34;
    private static final float BAR_X = 100;
    private static final float BAR_HEIGHT = 22;
    private static final float CIRCLE_Y = 224;
    private static final float RADIUS = 16;
    private static final float GROWTH = 20;
    // How fast the circle comes back to its size, per beat
    private static final float SHRINK = 5;

    private final Scene scene;
    private final float[] rect;

    private Text state;
    private String shownState;
    private Text place;
    private String shownPlace;
    private final List<Text> names = new ArrayList<>();
    private final List<RectangleRenderer> backs = new ArrayList<>();
    private final List<RectangleRenderer> volumes = new ArrayList<>();
    private CircleRenderer circle;
    // The layers of the music shown, null without one
    private Music shown;

    // rect = {left, top, width, height} in virtual pixels
    public MusicZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.rect = rect.clone();
    }

    public void launch() {
        scene.engine().resources().addResourceAndSetUp(MusicData.class,
                new MusicData(GENERATED, GeneratedTune.music()));

        state = text(MARGIN, 10);
        shownState = null;
        place = text(MARGIN, 36);
        shownPlace = null;
        for (int i = 0; i < MOST_LAYERS; ++i) {
            names.add(text(MARGIN, LAYER_Y + i * LAYER_GAP));
            backs.add(bar(BACK, i));
            volumes.add(bar(VOLUME, i));
        }
        circle = new CircleRenderer();
        circle.setReferenceCamera(scene.camera2D());
        circle.setColorMode(BEAT);
        circle.setPosition(new Vector2f(rect[0] + rect[2] / 2, rect[1] + CIRCLE_Y));
        circle.setRadius(RADIUS);
        shown = null;
    }

    private Text text(float dx, float dy) {
        Text text = new Text();
        text.setFontSize(FONT_SIZE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(rect[0] + dx, rect[1] + dy)).setColor(new Color4f(1f)).setText(" ");
        text.setReferenceCamera(scene.screenCamera2D());
        return text;
    }

    private RectangleRenderer bar(Color4f color, int index) {
        RectangleRenderer bar = new RectangleRenderer("colorShape2D");
        bar.setColorMode(color);
        bar.setReferenceCamera(scene.camera2D());
        bar.setSizePix(barWidth(), BAR_HEIGHT);
        bar.setPosition(new Vector2f(rect[0] + BAR_X, rect[1] + LAYER_Y + index * LAYER_GAP));
        return bar;
    }

    private float barWidth() {
        return rect[2] - BAR_X - MARGIN;
    }

    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        IMusicService music = scene.engine().music();

        if (keyboard.keyPressed(NEXT))
            next(music);
        if (keyboard.keyPressed(PAUSE)) {
            if (music.isPaused())
                music.resume();
            else
                music.pause();
        }
        showLayers(music);
        if (shown != null) {
            if (keyboard.keyPressed(MIX))
                nextMix(music);
            if (scene.context().getInputManager().inputPressed(ActionId.LEFT_CLICK))
                click(music);
        }
        showTexts(music);
        beat(music.beat());
    }

    private static void next(IMusicService music) {
        String current = music.current();
        for (int i = 0; i < MUSICS.length; ++i) {
            if (!MUSICS[i].equals(current))
                continue;
            if (i + 1 < MUSICS.length)
                music.play(MUSICS[i + 1]);
            else
                music.stop();
            return;
        }
        music.play(MUSICS[0]);
    }

    private void nextMix(IMusicService music) {
        List<String> mixes = shown.mixes();
        if (!mixes.isEmpty())
            music.mix(mixes.get((mixes.indexOf(music.currentMix()) + 1) % mixes.size()));
    }

    private void click(IMusicService music) {
        Vector2f mouse = scene.screenCamera2D().transformPosition(scene.context().getMouseManager().pos());
        float x = mouse.x - rect[0] - BAR_X;
        float y = mouse.y - rect[1] - LAYER_Y;
        int layer = (int) Math.floor(y / LAYER_GAP);
        if (x < 0 || x > barWidth() || layer < 0 || layer >= layers() || y - layer * LAYER_GAP > BAR_HEIGHT)
            return;
        music.setLayerVolume(shown.layers().get(layer).name(), x / barWidth(), LAYER_FADE);
    }

    private int layers() {
        return shown == null ? 0 : Math.min(MOST_LAYERS, shown.layers().size());
    }

    // The names set again only when the music changes
    private void showLayers(IMusicService music) {
        String current = music.current();
        Music described = current != null
                && scene.engine().resources().isExistingResource(MusicData.class, current)
                ? scene.engine().resources().getResource(MusicData.class, current).music() : null;
        if (described != shown) {
            shown = described;
            for (int i = 0; i < layers(); ++i)
                names.get(i).setText(shown.layers().get(i).name());
        }
        for (int i = 0; i < layers(); ++i) {
            float volume = Math.min(1, music.layerVolume(shown.layers().get(i).name()));
            volumes.get(i).setSizePix(barWidth() * volume, BAR_HEIGHT);
        }
    }

    // Each text set again only when it changes
    private void showTexts(IMusicService music) {
        String line = "Music: " + (music.current() == null ? "off" : music.current())
                + (music.currentMix() == null ? "" : ", " + music.currentMix()) + (music.isPaused() ? ", paused" : "");
        if (!line.equals(shownState)) {
            shownState = line;
            state.setText(line);
        }
        double beat = music.beat();
        String at = Double.isNaN(beat) ? " "
                : String.format(Locale.ROOT, "%.1f s, beat %d", music.position(), (long) Math.floor(beat));
        if (!at.equals(shownPlace)) {
            shownPlace = at;
            place.setText(at);
        }
    }

    // The largest on each beat
    private void beat(double beat) {
        double since = Double.isNaN(beat) ? 1 : beat - Math.floor(beat);
        circle.setRadius(RADIUS + GROWTH * (float) Math.exp(-SHRINK * since));
    }

    public void display() {
        for (int i = 0; i < layers(); ++i) {
            backs.get(i).display();
            volumes.get(i).display();
            names.get(i).display();
        }
        circle.display();
        state.display();
        place.display();
    }

    /** The music would go on in the next scene: this one stops it. */
    public void unload() {
        if (state == null)
            return;
        scene.engine().music().stop(0);
        scene.engine().resources().deleteResource(MusicData.class, GENERATED);
        for (int i = 0; i < MOST_LAYERS; ++i) {
            names.get(i).unload();
            backs.get(i).unload();
            volumes.get(i).unload();
        }
        names.clear();
        backs.clear();
        volumes.clear();
        circle.unload();
        state.unload();
        place.unload();
        state = null;
    }
}
