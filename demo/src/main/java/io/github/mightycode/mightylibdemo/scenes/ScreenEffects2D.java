package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BlurEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.InvertEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ShakeEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Shape2DRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import org.joml.Vector2f;

import java.util.Locale;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The full screen effects over a small landscape: two presets (day and danger) faded from one to the other, each
 * effect turned on or off by its digit, a flash, a shake of the image, and an interface drawn over the result.
 * Check: python tools/scenario.py "scene ScreenEffects2D" wait-loaded "?effects" "input key E" sleep:2 "?effects"
 */
public class ScreenEffects2D extends Scene {
    private static final int FADE = GLFW_KEY_E;
    private static final int FLASH = GLFW_KEY_F;
    private static final int SHAKE = GLFW_KEY_X;
    private static final int INTERFACE = GLFW_KEY_I;
    private static final float FADE_SECONDS = 1.5f;

    private static final ScreenEffectPreset DAY = new ScreenEffectPreset("day")
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, "demoCold")
            .set(ColorGradingEffect2D.NAME, ScreenEffect2D.INTENSITY, 0.6f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 0.9f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.SOFTNESS, 0.8f)
            .setColor(VignetteEffect2D.NAME, VignetteEffect2D.COLOR, new Color4f(0f, 0f, 0.05f, 0.6f));
    private static final ScreenEffectPreset DANGER = new ScreenEffectPreset("danger")
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, "demoEmber")
            .set(ColorGradingEffect2D.NAME, ScreenEffect2D.INTENSITY, 1f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 0.35f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.SOFTNESS, 0.9f)
            .setColor(VignetteEffect2D.NAME, VignetteEffect2D.COLOR, new Color4f(0.15f, 0f, 0f, 1f));

    private io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D effects;
    private final ShakeEffect2D shake = new ShakeEffect2D();
    private final VignetteEffect2D vignette = new VignetteEffect2D();
    private final ColorVeilEffect2D veil = new ColorVeilEffect2D();
    private final Random random = new Random(7);
    private boolean danger;
    // The interface drawn after the effects (apply between both), or under them
    private boolean interfaceKept = true;
    private float time;

    private RectangleRenderer cart;
    private TextPlate plate;
    private Text status;
    private float statusTimer;
    private DemoHelp demoHelp;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"screeneffects"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.45f, 0.65f, 0.85f, 1f);
        DemoCamera.free(this);

        effects = enableScreenEffects2D();
        effects.setCurve(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut);
        effects.add(shake).add(new BlurEffect2D().setRadius(6f).setEnabled(false)).add(new ColorGradingEffect2D())
                .add(vignette).add(new InvertEffect2D().setEnabled(false)).add(veil);
        effects.transitionTo(DAY, 0f);

        createLandscape();
        plate = new TextPlate(screenCamera2D());
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(640, 20));

        demoHelp = DemoHelp.of(this);
        String[] keys = new String[effects.effects().size() + 5];
        keys[0] = "ESCAPE goes back to the menu";
        keys[1] = demoHelp.key(FADE) + " fades to the other preset";
        keys[2] = demoHelp.key(FLASH) + " plays a flash";
        keys[3] = demoHelp.key(SHAKE) + " shakes the image";
        keys[4] = demoHelp.key(INTERFACE) + " draws the interface over the effects, or under them";
        for (int i = 0; i < effects.effects().size(); ++i)
            keys[i + 5] = demoHelp.key(GLFW_KEY_1 + i) + " turns the effect " + effects.effects().get(i).name()
                    + " on or off";
        demoHelp.keys(keys).commands("effects", "effects intensity grading 0.5", "effects preset day 3", "stats",
                "tweak list screen_effects");
    }

    // Flat colors, a gradient of greys, small details and a texture: what each effect changes is seen
    private void createLandscape() {
        circle(1000, 160, 60, new Color4f(1f, 0.9f, 0.5f, 1f));
        rectangle(-400, 520, 2080, 400, new Color4f(0.3f, 0.55f, 0.25f, 1f));
        Color4f[] houses = {new Color4f(0.8f, 0.3f, 0.25f, 1f), new Color4f(0.9f, 0.75f, 0.4f, 1f),
                new Color4f(0.35f, 0.45f, 0.7f, 1f), new Color4f(0.75f, 0.75f, 0.75f, 1f)};
        for (int i = 0; i < houses.length; ++i) {
            float x = 80 + i * 200;
            rectangle(x, 340, 140, 180, houses[i]);
            for (int window = 0; window < 4; ++window)
                rectangle(x + 24 + 60 * (window % 2), 370 + 60 * (float) (window / 2), 32, 32,
                        new Color4f(1f, 0.95f, 0.7f, 1f));
        }
        for (int i = 0; i < 16; ++i)
            rectangle(80 + i * 48, 580, 48, 40, new Color4f(i / 15f, i / 15f, i / 15f, 1f));
        // Lines of a pixel, for the blur
        for (int i = 0; i < 30; ++i)
            rectangle(900 + i * 6, 580, 1, 40, new Color4f(1f, 1f, 1f, 1f));

        RectangleRenderer container = new RectangleRenderer(EngineResources.TEXTURE_2D);
        container.setMainTextureChannel("container");
        container.setSizePix(130, 130);
        place(container, 920, 390);
        cart = rectangle(1100, 480, 64, 40, new Color4f(0.85f, 0.2f, 0.6f, 1f));
    }

    private RectangleRenderer rectangle(float x, float y, float width, float height, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        place(rectangle, x, y);
        return rectangle;
    }

    private void circle(float x, float y, float radius, Color4f color) {
        CircleRenderer circle = new CircleRenderer(EngineResources.CIRCLE_2D);
        circle.setColorMode(color);
        circle.setSizePix(radius * 2, radius * 2);
        place(circle, x, y);
    }

    private void place(Shape2DRenderer shape, float x, float y) {
        shape.setPosition(new Vector2f(x, y));
        addDisplayable(shape);
    }

    // Half a second, from 12 pixels to none
    private Shaking2D shaking() {
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(0.5f, new Vector2f(12f, 12f), new Vector2f());
        return new Shaking2D(decay, random);
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }
        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(FADE)) {
            danger = !danger;
            effects.transitionTo(danger ? DANGER : DAY, FADE_SECONDS);
        }
        if (keyboard.keyPressed(FLASH))
            veil.flash(new Color4f(1f, 1f, 1f, 0.9f), 0.4f);
        if (keyboard.keyPressed(SHAKE))
            shake.play(shaking());
        if (keyboard.keyPressed(INTERFACE))
            interfaceKept = !interfaceKept;
        for (int i = 0; i < effects.effects().size(); ++i) {
            ScreenEffect2D effect = effects.effects().get(i);
            if (keyboard.keyPressed(GLFW_KEY_1 + i))
                effect.setEnabled(!effect.isEnabled());
        }

        // A value changed by the game at each tick, beside the preset: the vignette beats in danger
        time += GameTime.DeltaTime();
        float beat = (float) Math.pow(Math.max(0.0, Math.sin(time * 7.0)), 4.0);
        vignette.setIntensity(danger ? 0.8f + 0.2f * beat : 1f);
        cart.setPosition(new Vector2f(1100f + 40f * (float) Math.sin(time), 480f));

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.25f;
            status.setText(String.format(Locale.ROOT, "preset %s%s   passes %d   surfaces %d   %.3f ms GPU   "
                            + "interface %s the effects", effects.preset().name(),
                    effects.isTransitioning() ? " (fading)" : "", effects.lastPasses(), effects.surfaceCount(),
                    Math.max(0.0, effects.lastGpuMillis()), interfaceKept ? "over" : "under"));
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();

        // What is drawn after apply is out of the effects; without the call, they cover the whole surface
        if (interfaceKept)
            effects.apply();
        plate.display(status);
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (plate != null)
            plate.unload();
        if (status != null)
            status.unload();
    }
}
