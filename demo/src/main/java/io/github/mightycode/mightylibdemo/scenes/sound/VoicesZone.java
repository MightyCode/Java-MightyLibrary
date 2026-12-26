package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;

/**
 * More sounds than voices: looping chimes added beyond the budget of the engine (the last ones wait for a voice, their
 * time runs), a burst of short sounds, louder, that takes their voices and loses the ones in excess, the time of the
 * game paused with the sounds that follow it (the node "sfx"), and the pitch of the chimes changed while they play.
 */
public final class VoicesZone {
    /** Adds chimes. */
    public static final int CHIMES = GLFW_KEY_C;
    /** Launches a burst of short sounds. */
    public static final int BURST = GLFW_KEY_B;
    /** Pauses and resumes the time of the game. */
    public static final int PAUSE = GLFW_KEY_P;
    /** Stops the chimes. */
    public static final int STOP = GLFW_KEY_R;

    private static final String NODE = "sfx";
    private static final int CHIMES_ADDED = 8;
    // Low: dozens are heard together
    private static final float CHIME_VOLUME = 0.03f;
    // Between two chimes added together, in seconds: heard one by one
    private static final float CHIME_GAP = 0.12f;
    private static final int BURST_SOUNDS = 48;
    private static final float BURST_VOLUME = 0.05f;
    private static final float MIN_PITCH = 0.5f;
    private static final float MAX_PITCH = 2f;
    private static final float MARGIN = 12f;
    private static final float FONT_SIZE = 16;

    private final Scene scene;
    private final float[] rect;
    private final String shortSound;
    private final List<ISound> chimes = new ArrayList<>();

    private Text state;
    private String shownState;
    private Text pitchText;
    private String shownPitch;
    private SliderStyle sliderStyle;
    private Slider pitchSlider;

    // rect = {left, top, width, height} in virtual pixels; shortSound = the name of the sound of the bursts
    public VoicesZone(Scene scene, float[] rect, String shortSound) {
        this.scene = scene;
        this.rect = rect.clone();
        this.shortSound = shortSound;
    }

    public void launch() {
        state = text(12);
        shownState = null;
        pitchText = text(48);
        shownPitch = null;
        sliderStyle = new SliderStyle();
        pitchSlider = new Slider(scene.context(), sliderStyle, EOrientation.HORIZONTAL, MIN_PITCH, MAX_PITCH)
                .setPosition(rect[0] + MARGIN, rect[1] + 88).setSize(rect[2] - 2 * MARGIN, 36).setValue(1);
        scene.engine().sound().setNodeFollowsGameTime(NODE, true);
    }

    private Text text(float dy) {
        Text text = new Text();
        text.setFontSize(FONT_SIZE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(rect[0] + MARGIN, rect[1] + dy)).setColor(new Color4f(1f)).setText(" ");
        text.setReferenceCamera(scene.screenCamera2D());
        return text;
    }

    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        ISoundService sounds = scene.engine().sound();
        Clock game = scene.engine().time().game();

        if (keyboard.keyPressed(CHIMES)) {
            for (int i = 0; i < CHIMES_ADDED; ++i)
                chimes.add(sounds.play(new SoundSettings("chime").node(NODE).volume(CHIME_VOLUME).loop()
                        .pitch(pitch()).delay(i * CHIME_GAP)));
        }
        if (keyboard.keyPressed(BURST)) {
            SoundData sound = scene.engine().resources().getResource(SoundData.class, shortSound);
            for (int i = 0; i < BURST_SOUNDS; ++i)
                sounds.playOnce(sound, NODE, BURST_VOLUME);
        }
        if (keyboard.keyPressed(PAUSE)) {
            if (game.isPaused())
                game.resume();
            else
                game.pause();
        }
        if (keyboard.keyPressed(STOP)) {
            for (ISound chime : chimes)
                chime.stop();
            chimes.clear();
        }

        pitchSlider.update(scene.context().getInputManager(), ActionId.LEFT_CLICK);
        for (ISound chime : chimes)
            chime.setPitch(pitch());
        show(sounds, game.isPaused());
    }

    private float pitch() {
        return (float) pitchSlider.getCurrentValue();
    }

    // Each text set again only when it changes
    private void show(ISoundService sounds, boolean paused) {
        String line = "Voices: " + sounds.getUsedVoices() + " / " + sounds.getVoices() + "  virtual: "
                + sounds.getVirtualSounds() + "  dropped: " + sounds.getDroppedSounds();
        if (!line.equals(shownState)) {
            shownState = line;
            state.setText(line);
        }
        String pitch = "Chimes: " + chimes.size() + "  their pitch: " + Math.round(pitch() * 100) + " %"
                + (paused ? "  paused" : "");
        if (!pitch.equals(shownPitch)) {
            shownPitch = pitch;
            pitchText.setText(pitch);
        }
    }

    public void display() {
        state.display();
        pitchText.display();
        pitchSlider.display();
    }

    /** The chimes stop with the scene; the time of the game is the one of the engine, the next scene finds it running. */
    public void unload() {
        chimes.clear();
        if (state == null)
            return;
        scene.engine().time().game().resume();
        scene.engine().sound().setNodeFollowsGameTime(NODE, false);
        state.unload();
        pitchText.unload();
        pitchSlider.unload();
        sliderStyle.unload();
        state = null;
    }
}
