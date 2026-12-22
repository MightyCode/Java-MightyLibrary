package io.github.mightycode.mightylibdemo.scenes.sound;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.sounds.ESoundState;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_V;

/**
 * The sounds of a description (sounds/*.sound): a walker whose steps are drawn among four files with their volume and
 * their pitch, to compare with the same file each time; twenty hits launched in one tick, one heard (minInterval); a row
 * of looping beacons, the three loudest heard from the listener of the zone positional (maxVoices). The world camera of
 * the scene does not move: a unit is a pixel of the interface.
 */
public final class VariantsZone {
    /** The steps of the walker: drawn from their description, the same file each time, none. */
    public static final int STEPS = GLFW_KEY_V;
    /** Launches the hits. */
    public static final int HITS = GLFW_KEY_H;
    /** Lights the row of beacons, or stops it. */
    public static final int BEACONS = GLFW_KEY_G;

    private static final String[] STEP_SOUNDS = {"footstep", "footstep1", null};
    private static final String[] STEP_NAMES = {"drawn among 4 files", "the same file", "none"};
    private static final float STEP_VOLUME = 0.3f;
    // Units between two steps, and units per second
    private static final float STEP = 30;
    private static final float SPEED = 75;

    private static final int HITS_LAUNCHED = 20;
    private static final float HIT_VOLUME = 0.3f;

    private static final int BEACON_COUNT = 6;
    private static final float BEACON_VOLUME = 0.4f;
    private static final float BEACON_FADE = 0.3f;
    private static final Color4f HEARD = new Color4f(0.95f, 0.8f, 0.2f, 1f);
    private static final Color4f SILENT = new Color4f(0.35f, 0.38f, 0.42f, 1f);

    private static final float MARGIN = 12;
    private static final float FONT_SIZE = 16;
    private static final float WALK_Y = 86;
    private static final float BEACON_Y = 118;
    private static final float SQUARE = 14;

    private final Scene scene;
    private final float[] rect;
    private final List<ISound> beacons = new ArrayList<>();
    private final List<RectangleRenderer> beaconSquares = new ArrayList<>();
    private final boolean[] shownHeard = new boolean[BEACON_COUNT];

    private RectangleRenderer walker;
    private float walked;
    private float direction;
    private float sinceStep;
    private int steps;
    // The last step played, null before the first one
    private ISound step;

    private Text stepText;
    private String shownStep;
    private Text limitText;
    private String shownLimit;

    // rect = {left, top, width, height} in virtual pixels
    public VariantsZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.rect = rect.clone();
    }

    public void launch() {
        stepText = text(8);
        shownStep = null;
        limitText = text(36);
        shownLimit = null;

        walker = square(new Color4f(1f));
        walked = 0;
        direction = 1;
        sinceStep = 0;
        steps = 0;
        step = null;
        for (int i = 0; i < BEACON_COUNT; ++i) {
            RectangleRenderer square = square(SILENT);
            center(square, beaconX(i), rect[1] + BEACON_Y);
            beaconSquares.add(square);
            shownHeard[i] = false;
        }
    }

    private Text text(float dy) {
        Text text = new Text();
        text.setFontSize(FONT_SIZE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(rect[0] + MARGIN, rect[1] + dy)).setColor(new Color4f(1f)).setText(" ");
        text.setReferenceCamera(scene.screenCamera2D());
        return text;
    }

    private RectangleRenderer square(Color4f color) {
        RectangleRenderer square = new RectangleRenderer("colorShape2D");
        square.setColorMode(color);
        square.setReferenceCamera(scene.camera2D());
        square.setSizePix(SQUARE, SQUARE);
        return square;
    }

    private static void center(RectangleRenderer square, float x, float y) {
        square.setPosition(new Vector2f(x - SQUARE / 2, y - SQUARE / 2));
    }

    private float beaconX(int index) {
        return rect[0] + MARGIN + SQUARE / 2 + index * walkWidth() / (BEACON_COUNT - 1);
    }

    private float walkWidth() {
        return rect[2] - 2 * MARGIN - SQUARE;
    }

    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        ISoundService sounds = scene.engine().sound();

        if (keyboard.keyPressed(STEPS))
            steps = (steps + 1) % STEP_SOUNDS.length;
        if (keyboard.keyPressed(HITS)) {
            SoundData hit = scene.engine().resources().getResource(SoundData.class, "hit");
            for (int i = 0; i < HITS_LAUNCHED; ++i)
                sounds.playOnce(hit, null, HIT_VOLUME);
        }
        if (keyboard.keyPressed(BEACONS))
            switchBeacons(sounds);

        walk(sounds);
        show(sounds);
    }

    // Each at its pitch, to tell which ones are heard
    private void switchBeacons(ISoundService sounds) {
        if (!beacons.isEmpty()) {
            for (ISound beacon : beacons)
                beacon.stop(BEACON_FADE);
            beacons.clear();
            return;
        }
        for (int i = 0; i < BEACON_COUNT; ++i)
            beacons.add(sounds.play(new SoundSettings("beacon").volume(BEACON_VOLUME).loop().pitch(0.7f + 0.2f * i)
                    .position(beaconX(i), rect[1] + BEACON_Y)));
    }

    // Back and forth, a step at each STEP units; still while the time of the game is paused
    private void walk(ISoundService sounds) {
        float moved = SPEED * GameTime.DeltaTime();
        walked += direction * moved;
        if (walked < 0 || walked > walkWidth()) {
            walked = Math.max(0, Math.min(walkWidth(), walked));
            direction = -direction;
        }
        center(walker, rect[0] + MARGIN + SQUARE / 2 + walked, rect[1] + WALK_Y);

        sinceStep += moved;
        if (sinceStep < STEP)
            return;
        sinceStep -= STEP;
        if (STEP_SOUNDS[steps] != null)
            step = sounds.play(new SoundSettings(STEP_SOUNDS[steps]).volume(STEP_VOLUME));
    }

    // The texts and the colors set again only when they change
    private void show(ISoundService sounds) {
        // Drawn when the step starts, at the end of its tick
        if (step == null || step.state() != ESoundState.WAITING) {
            String played = step == null || STEP_SOUNDS[steps] == null ? ""
                    : ", " + (step.variant() == null ? step.name() : step.variant());
            String line = "Steps: " + STEP_NAMES[steps] + played;
            if (!line.equals(shownStep)) {
                shownStep = line;
                stepText.setText(line);
            }
        }

        int heard = 0;
        for (int i = 0; i < BEACON_COUNT; ++i) {
            boolean isHeard = i < beacons.size() && beacons.get(i).state() == ESoundState.PLAYING
                    && !beacons.get(i).isVirtual();
            if (isHeard)
                ++heard;
            if (isHeard != shownHeard[i]) {
                shownHeard[i] = isHeard;
                beaconSquares.get(i).setColorMode(isHeard ? HEARD : SILENT);
            }
        }
        String line = "Limited: " + sounds.getLimitedSounds() + "  beacons heard: " + heard + " / " + beacons.size();
        if (!line.equals(shownLimit)) {
            shownLimit = line;
            limitText.setText(line);
        }
    }

    public void display() {
        walker.display();
        for (RectangleRenderer square : beaconSquares)
            square.display();
        stepText.display();
        limitText.display();
    }

    /** The beacons stop with the scene. */
    public void unload() {
        if (stepText == null)
            return;
        beacons.clear();
        step = null;
        walker.unload();
        for (RectangleRenderer square : beaconSquares)
            square.unload();
        beaconSquares.clear();
        stepText.unload();
        limitText.unload();
        stepText = null;
    }
}
