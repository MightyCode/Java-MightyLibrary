package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.utils.math.MightyMath;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Animated sprites (Animation2DRenderer) of one animation set: six slimes of growing scales, one in two flipped, and a
 * last one turned back and forth by a FloatTweening.
 */
public final class AnimationsZone {
    private static final int SLIMES = 6;
    // The scale of the first slime, one more for each next one
    private static final int FIRST_SCALE = 2;
    private static final float TURNING_SCALE = 6;
    // The size of a frame of the slime, in pixels of its texture; its origin (the position) is the middle of its bottom
    private static final float FRAME_WIDTH = 28;
    private static final float FRAME_HEIGHT = 30;
    private static final float GAP = 20;

    private final DemoZoneArea area;

    private final List<Animation2DRenderer> slimes = new ArrayList<>();
    private Animation2DRenderer turning;
    private FloatTweening rotation;

    // rect = {left, top, width, height} in units of the world
    public AnimationsZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** slime = the animation set of the slimes. */
    public void launch(AnimationSetData slime) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Animated sprites");

        // The slimes stand on one line; the turning one turns around its center, at the same height as theirs
        float bottom = area.y() + 285;
        float centerY = bottom - FRAME_HEIGHT * (FIRST_SCALE + SLIMES - 1) / 2f;
        float x = area.x() + DemoZoneArea.MARGIN;
        for (int i = 0; i < SLIMES; ++i) {
            float scale = FIRST_SCALE + i;
            Animation2DRenderer animation = slimeOf(slime, scale);
            animation.setHorizontalFlip(i % 2 != 0);
            animation.setPosition(new Vector2f(x + FRAME_WIDTH * scale / 2f, bottom));
            slimes.add(animation);
            x += FRAME_WIDTH * scale + GAP;
        }

        turning = slimeOf(slime, TURNING_SCALE);
        turning.setPosition(new Vector2f(area.x() + area.width() - DemoZoneArea.MARGIN - 130,
                centerY + FRAME_HEIGHT * TURNING_SCALE / 2f));
        rotation = new FloatTweening();
        rotation.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .initTwoValue(2, 0f, MightyMath.PI_FLOAT * 2f);

        area.text(DemoZoneArea.MARGIN, area.height() - 40, 20).setText("Six slimes of one animation set, scales "
                + FIRST_SCALE + " to " + (FIRST_SCALE + SLIMES - 1) + ", one in two flipped; the last one turned "
                + "by an interpolation");
    }

    // Turning around its center
    private static Animation2DRenderer slimeOf(AnimationSetData slime, float scale) {
        Animation2DRenderer animation = new Animation2DRenderer("texture2D");
        animation.setMainTextureChannel("slime");
        animation.init(new Animator(slime));
        animation.setShiftRotation(EDirection.None);
        animation.setScale(new Vector2f(scale));
        return animation;
    }

    public void update() {
        for (Animation2DRenderer slime : slimes)
            slime.update();
        rotation.update();
        turning.setRotationZ(rotation.value());
        turning.update();
    }

    public void display() {
        area.display();
        for (Animation2DRenderer slime : slimes)
            slime.display();
        turning.display();
    }

    public void unload() {
        area.unload();
        for (Animation2DRenderer slime : slimes)
            slime.unload();
        slimes.clear();
        if (turning != null)
            turning.unload();
    }
}
