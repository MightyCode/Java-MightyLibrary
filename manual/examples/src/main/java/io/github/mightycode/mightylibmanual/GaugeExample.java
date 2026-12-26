package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EGaugeFill;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scheduling.Cooldown;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * The gauges of a head-up display: a life bar whose loss is shown late (H hurts), an icon that recharges around its
 * center and an animated one whose shadow goes away (SPACE uses the power). The pictures are those of the knight.
 */
public class GaugeExample extends Scene {
    public static final int MAX_LIFE = 8;
    /** Seconds the power takes to recharge, and the lost life to go away. */
    public static final float RECHARGE = 2, LATE = 0.5f;

    private static final Color4f RED = new Color4f(0.85f, 0.2f, 0.2f, 1);
    private static final Color4f YELLOW = new Color4f(0.95f, 0.85f, 0.4f, 1);
    private static final Color4f WHITE = new Color4f(1, 1, 1, 1);
    private static final Color4f GREY = new Color4f(0.3f, 0.3f, 0.3f, 1);
    private static final Color4f SHADOW = new Color4f(0, 0, 0, 0.6f);
    private static final Color4f NONE = new Color4f(0, 0, 0, 0);

    /** The settings of the game: add {@code setStartScene(GaugeExample::new)} in your main class. */
    public static EngineConfig config() {
        return KnightAnimations.config();
    }

    private int life = MAX_LIFE;
    private GaugeRenderer lifeBar;
    private GaugeRenderer lostBar;
    private final FloatTweening lost = new FloatTweening();
    private Cooldown power;
    private GaugeRenderer powerIcon;
    private Animation2DRenderer clip;
    private GaugeRenderer clipShadow;

    @Override
    public void launch(String[] args) {
        setClearColor(0.15f, 0.2f, 0.3f, 1f);

        // Under the life bar, which covers what is left of the life
        // @start region=lost
        lostBar = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        lostBar.setPosition(16, 16).setSizePix(200, 16).setColors(YELLOW, SHADOW).setValue(1);
        lost.setTweeningValues(ETweeningType.Quadratic, ETweeningBehaviour.In).initTwoValue(LATE, 1f, 1f);
        addDisplayable(lostBar);
        // @end

        // @start region=life
        lifeBar = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        lifeBar.setPosition(16, 16).setSizePix(200, 16);
        // The filled part, then the rest: here nothing, what is under it shows
        lifeBar.setColors(RED, NONE).setValue(1);
        addDisplayable(lifeBar);
        // @end

        power = new Cooldown(RECHARGE);
        // @start region=icon
        powerIcon = new GaugeRenderer(EngineResources.TEXTURE_2D);
        powerIcon.setMainTextureChannel("knight");
        // The first of the 10 pictures of a row: left, right, top, bottom
        powerIcon.setTextureRegion(new Vector4f(0, 1 / 10f, 0, 1));
        powerIcon.setPosition(16, 48).setSize(96, 96);
        powerIcon.setFill(EGaugeFill.CLOCKWISE).setColors(WHITE, GREY);
        addDisplayable(powerIcon);
        // @end

        // @start region=clip
        clip = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        clip.setMainTextureChannel("knight");
        clip.init(new Animator(resources().getResource(AnimationSetData.class, "knight")));
        clip.setScale(new Vector2f(6));
        clip.setPosition(new Vector2f(176, 144));
        addDisplayable(clip);

        // Over it: a shadow that goes away from the top while the power recharges
        clipShadow = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        clipShadow.setPosition(128, 48).setSize(96, 96);
        clipShadow.setFill(EGaugeFill.TOP_TO_BOTTOM).setColors(NONE, SHADOW);
        addDisplayable(clipShadow);
        // @end
    }

    // @start region=hurt
    /** Takes life: the bar is at its new value at once, what was lost leaves in half a second. */
    public void hurt(int damage) {
        life = Math.max(0, life - damage);
        lifeBar.setValue(life / (float) MAX_LIFE);
        lost.initTwoValue(LATE, lostBar.getValue(), lifeBar.getValue());
    }
    // @end

    /** Uses the power when it is ready. */
    public void usePower() {
        power.tryUse();
    }

    @Override
    public void update() {
        super.update();
        if (context().getKeyboardManager().keyPressed(GLFW_KEY_H))
            hurt(1);
        if (context().getKeyboardManager().keyPressed(GLFW_KEY_SPACE))
            usePower();
        clip.update();

        // @start region=late
        lost.update(GameTime.DeltaTime());
        lostBar.setValue(lost.value());
        // @end
        // @start region=progress
        powerIcon.setValue(power.progress());
        clipShadow.setValue(power.progress());
        // @end
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }

    // For the test

    public GaugeRenderer lifeBar() {
        return lifeBar;
    }

    public GaugeRenderer lostBar() {
        return lostBar;
    }

    public GaugeRenderer powerIcon() {
        return powerIcon;
    }

    public GaugeRenderer clipShadow() {
        return clipShadow;
    }
}
