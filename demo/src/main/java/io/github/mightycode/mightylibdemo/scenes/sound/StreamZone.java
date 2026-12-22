package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_U;

/**
 * A long music decoded while it plays: an introduction heard once, then the loop between the points of its file (the
 * lighter part of the bar), and its end when the loop is cut. A click on the bar goes to a position. The world camera of
 * the scene does not move: a unit is a pixel of the interface.
 */
public final class StreamZone {
    /** Starts the music, or stops it. */
    public static final int MUSIC = GLFW_KEY_M;
    /** Pauses and resumes the music. */
    public static final int PAUSE = GLFW_KEY_U;
    /** Goes just before the end of the loop, to hear it start again. */
    public static final int SEAM = GLFW_KEY_T;
    /** Cuts the loop, or makes it again. */
    public static final int LOOP = GLFW_KEY_O;

    private static final float VOLUME = 0.5f;
    private static final float FADE = 0.3f;
    // Heard before the end of the loop, in seconds
    private static final float BEFORE_SEAM = 2;

    private static final Color4f BAR = new Color4f(0.35f, 0.38f, 0.42f, 1f);
    private static final Color4f LOOPED = new Color4f(0.35f, 0.6f, 0.75f, 1f);
    private static final Color4f CURSOR = new Color4f(0.95f, 0.8f, 0.2f, 1f);

    private static final float MARGIN = 12;
    private static final float FONT_SIZE = 16;
    private static final float BAR_Y = 84;
    private static final float BAR_HEIGHT = 28;
    private static final float CURSOR_WIDTH = 4;

    private final Scene scene;
    private final float[] rect;
    private final String name;

    // Null before the first start
    private ISound music;

    private RectangleRenderer bar;
    private RectangleRenderer looped;
    private RectangleRenderer cursor;
    // The points of the loop drawn, in seconds
    private float shownStart;
    private float shownEnd;

    private Text state;
    private String shownState;
    private Text loopText;
    private String shownLoop;

    // rect = {left, top, width, height} in virtual pixels; name = the name of the music
    public StreamZone(Scene scene, float[] rect, String name) {
        this.scene = scene;
        this.rect = rect.clone();
        this.name = name;
    }

    public void launch() {
        state = text(12);
        shownState = null;
        loopText = text(44);
        shownLoop = null;

        bar = rectangle(BAR);
        place(bar, left(), barWidth());
        looped = rectangle(LOOPED);
        shownStart = -1;
        shownEnd = -1;
        cursor = rectangle(CURSOR);
        music = null;
    }

    private Text text(float dy) {
        Text text = new Text();
        text.setFontSize(FONT_SIZE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(left(), rect[1] + dy)).setColor(new Color4f(1f)).setText(" ");
        text.setReferenceCamera(scene.screenCamera2D());
        return text;
    }

    private RectangleRenderer rectangle(Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer("colorShape2D");
        rectangle.setColorMode(color);
        rectangle.setReferenceCamera(scene.camera2D());
        return rectangle;
    }

    private void place(RectangleRenderer rectangle, float x, float width) {
        rectangle.setSizePix(width, BAR_HEIGHT);
        rectangle.setPosition(new Vector2f(x, rect[1] + BAR_Y));
    }

    private float left() {
        return rect[0] + MARGIN;
    }

    private float barWidth() {
        return rect[2] - 2 * MARGIN;
    }

    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        SoundData data = scene.engine().resources().getResource(SoundData.class, name);

        if (keyboard.keyPressed(MUSIC)) {
            if (isStarted())
                music.stop(FADE);
            else
                start(0);
        }
        if (isStarted()) {
            if (keyboard.keyPressed(PAUSE)) {
                if (music.state() == ESoundState.PAUSED)
                    music.play();
                else
                    music.pause();
            }
            if (keyboard.keyPressed(SEAM))
                music.seek(Math.max(0, data.loopEnd() - BEFORE_SEAM));
            if (keyboard.keyPressed(LOOP))
                music.setLoop(!music.isLooping());
        }
        // Without a duration: its file is not read
        if (data.duration() > 0) {
            if (scene.context().getInputManager().inputPressed(ActionId.LEFT_CLICK))
                click(data.duration());
            showBar(data);
        }
        showTexts(data);
    }

    private boolean isStarted() {
        return music != null && music.state() != ESoundState.ENDED;
    }

    private void start(float seconds) {
        music = scene.engine().sound().play(new SoundSettings(name).node("music").volume(VOLUME).loop()
                .startAt(seconds));
    }

    private void click(float duration) {
        Vector2f mouse = scene.screenCamera2D().transformPosition(scene.context().getMouseManager().pos());
        float x = mouse.x - left();
        float y = mouse.y - rect[1] - BAR_Y;
        if (x < 0 || x > barWidth() || y < 0 || y > BAR_HEIGHT)
            return;
        float seconds = x / barWidth() * duration;
        if (isStarted())
            music.seek(seconds);
        else
            start(seconds);
    }

    private void showBar(SoundData data) {
        float scale = barWidth() / data.duration();
        if (data.loopStart() != shownStart || data.loopEnd() != shownEnd) {
            shownStart = data.loopStart();
            shownEnd = data.loopEnd();
            place(looped, left() + shownStart * scale, (shownEnd - shownStart) * scale);
        }
        float played = isStarted() ? music.playedSeconds() : 0;
        place(cursor, left() + played * scale - CURSOR_WIDTH / 2, CURSOR_WIDTH);
    }

    // Each text set again only when it changes
    private void showTexts(SoundData data) {
        String line = "Music: off";
        if (isStarted())
            line = String.format(Locale.ROOT, "Music: %s, %.1f / %.1f s",
                    music.state() == ESoundState.PAUSED ? "paused" : "playing", music.playedSeconds(), data.duration());
        if (!line.equals(shownState)) {
            shownState = line;
            state.setText(line);
        }
        String loop = String.format(Locale.ROOT, "Loop: %.1f to %.1f s%s%s", data.loopStart(), data.loopEnd(),
                isStarted() && !music.isLooping() ? ", cut" : "", data.isStreamed() ? ", streamed" : "");
        if (!loop.equals(shownLoop)) {
            shownLoop = loop;
            loopText.setText(loop);
        }
    }

    public void display() {
        bar.display();
        // Placed once the file is read
        if (shownEnd > 0) {
            looped.display();
            cursor.display();
        }
        state.display();
        loopText.display();
    }

    /** The music stops with the scene. */
    public void unload() {
        if (state == null)
            return;
        music = null;
        bar.unload();
        looped.unload();
        cursor.unload();
        state.unload();
        loopText.unload();
        state = null;
    }
}
