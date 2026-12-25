package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ShakeEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import io.github.mightycode.mightylibdemo.scenes.effects.EffectsStage;
import io.github.mightycode.mightylibdemo.scenes.effects.TiltShiftEffect2D;
import org.joml.Vector2f;

import java.util.Locale;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Every 2D effect together, as a game mixes them, played alone and the same at each launch: knights that flash when
 * hit, emitters read from files or built in Java, marks left on a ground that scrolls, lights, and a chain of full
 * screen effects that fades between two moods, one of its effects written by the demo with work surfaces. The numbers
 * of knights and of particles go up to the scale of a game, their cost written over the picture.
 * Check: python tools/scenario.py "scene Effects2D" wait-loaded "?effects" "input key E" sleep:2 "?effects" "?stats"
 */
public class Effects2D extends Scene {
    private static final int MOOD = GLFW_KEY_E;
    private static final int CHAIN = GLFW_KEY_C;
    private static final int MORE_TARGETS = GLFW_KEY_T;
    private static final int MORE_PARTICLES = GLFW_KEY_P;

    private static final float WIDTH = 1280;
    // Seconds: a mood kept, the fade to the other one, between two explosions
    private static final float MOOD_SECONDS = 8f;
    private static final float FADE_SECONDS = 2f;
    private static final float EXPLOSION_PERIOD = 3f;
    private static final long SEED = 5;

    // The first counts, changed while playing; the keys go to the larger ones, never written in the tweaks
    private static final IntTweak TARGETS = Tweaks.intValue("demo:effects.targets", 24).range(0, 5000)
            .describe("Knights of the scene Effects2D, hit one after the other");
    private static final IntTweak PARTICLES = Tweaks.intValue("demo:effects.particles", 600)
            .range(3, 50000).describe("Particles of the turning emitters of the scene Effects2D, about");
    private static final int[] MORE_TARGET_COUNTS = {200, 1000};
    private static final int[] MORE_PARTICLE_COUNTS = {5000, 20000};

    private static final ScreenEffectPreset DUSK = new ScreenEffectPreset("dusk")
            .set(BloomEffect2D.NAME, BloomEffect2D.THRESHOLD, 0.85f)
            .set(BloomEffect2D.NAME, BloomEffect2D.STRENGTH, 0.8f)
            .set(BloomEffect2D.NAME, BloomEffect2D.SPREAD, 3f)
            .setColor(BloomEffect2D.NAME, BloomEffect2D.TINT, new Color4f(1f, 1f, 1f, 1f))
            .set(TiltShiftEffect2D.NAME, TiltShiftEffect2D.BAND, 0.3f)
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, "demoCold")
            .set(ColorGradingEffect2D.NAME, ScreenEffect2D.INTENSITY, 0.6f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 0.9f)
            .setColor(VignetteEffect2D.NAME, VignetteEffect2D.COLOR, new Color4f(0f, 0f, 0.05f, 0.6f));
    private static final ScreenEffectPreset ALARM = new ScreenEffectPreset("alarm")
            .set(BloomEffect2D.NAME, BloomEffect2D.THRESHOLD, 0.6f)
            .set(BloomEffect2D.NAME, BloomEffect2D.STRENGTH, 1.6f)
            .set(BloomEffect2D.NAME, BloomEffect2D.SPREAD, 5f)
            .setColor(BloomEffect2D.NAME, BloomEffect2D.TINT, new Color4f(1f, 0.6f, 0.4f, 1f))
            .set(TiltShiftEffect2D.NAME, TiltShiftEffect2D.BAND, 0.15f)
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, "demoEmber")
            .set(ColorGradingEffect2D.NAME, ScreenEffect2D.INTENSITY, 1f)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 0.7f)
            .setColor(VignetteEffect2D.NAME, VignetteEffect2D.COLOR, new Color4f(0.15f, 0f, 0f, 0.8f));

    private io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D effects;
    private final ShakeEffect2D shake = new ShakeEffect2D();
    private final ColorVeilEffect2D veil = new ColorVeilEffect2D();
    private final Random random = new Random(SEED);
    private boolean alarm;
    private float untilMood = MOOD_SECONDS;
    private float untilExplosion = EXPLOSION_PERIOD;

    private EffectsStage stage;
    // The count of the tweak (0) or a larger one
    private int targetStep;
    private int particleStep;

    private TextPlate plate;
    private Text status;
    private float statusTimer;
    private DemoHelp demoHelp;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"particles", "anim", "knight", "screeneffects"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.08f, 0.09f, 0.16f, 1f);
        DemoCamera.free(this);
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(MOOD) + " fades to the other mood now",
                        demoHelp.key(CHAIN) + " turns the full screen effects off, or on",
                        demoHelp.key(MORE_TARGETS) + " puts more knights: 24, 200, 1000",
                        demoHelp.key(MORE_PARTICLES) + " emits more particles: 600, 5000, 20000")
                .commands("effects", "effects preset alarm 3", "stats", "particles",
                        "tweak set demo:effects.targets 400", "tweak list screen_effects");

        // The light first (shake moves the image), the look of the picture last
        effects = enableScreenEffects2D();
        effects.setCurve(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut);
        effects.add(shake).add(new BloomEffect2D()).add(new TiltShiftEffect2D()).add(new ColorGradingEffect2D())
                .add(new VignetteEffect2D().setSoftness(0.8f)).add(veil);
        effects.transitionTo(DUSK, 0f);

        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.8f, 0.8f, 0.9f, 1f));
        stage = new EffectsStage(engine().time().game(), lighting, WIDTH, SEED);
        stage.launch(resources().getResource(AnimationSetData.class, "knight"), this::effect);
        resize();

        plate = new TextPlate(screenCamera2D());
        status = new Text();
        status.setReferenceCamera(screenCamera2D());
        status.setFontSize(16).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(WIDTH / 2, 20));
    }

    private ParticleEffectData effect(String name) {
        return resources().getResource(ParticleEffectData.class, name);
    }

    // Nothing is made again while the counts stay the same
    private void resize() {
        stage.resize(targetStep == 0 ? TARGETS.get() : MORE_TARGET_COUNTS[targetStep - 1],
                particleStep == 0 ? PARTICLES.get() : MORE_PARTICLE_COUNTS[particleStep - 1]);
    }

    // Half a second, from 7 pixels to none
    private Shaking2D shaking() {
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(0.5f, new Vector2f(7f, 7f), new Vector2f());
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
        if (keyboard.keyPressed(CHAIN))
            effects.setEnabled(!effects.isEnabled());
        if (keyboard.keyPressed(MORE_TARGETS))
            targetStep = (targetStep + 1) % (MORE_TARGET_COUNTS.length + 1);
        if (keyboard.keyPressed(MORE_PARTICLES))
            particleStep = (particleStep + 1) % (MORE_PARTICLE_COUNTS.length + 1);
        resize();

        IClock clock = engine().time().game();
        float seconds = clock.delta();
        untilMood -= seconds;
        if (keyboard.keyPressed(MOOD) || untilMood <= 0) {
            untilMood = MOOD_SECONDS;
            alarm = !alarm;
            effects.transitionTo(alarm ? ALARM : DUSK, FADE_SECONDS);
        }
        untilExplosion -= seconds;
        if (untilExplosion <= 0) {
            untilExplosion += EXPLOSION_PERIOD;
            stage.explode();
            shake.play(shaking());
            veil.flash(new Color4f(1f, 0.95f, 0.8f, 0.35f), 0.3f);
        }
        stage.update(seconds);

        statusTimer -= GameTime.DeltaTime();
        if (statusTimer <= 0) {
            statusTimer = 0.5f;
            status.setText(String.format(Locale.ROOT, "%s%s   passes %d   surfaces %d   effects %.3f ms CPU, %.3f ms "
                            + "GPU   knights %d   particles %d", effects.isEnabled() ? effects.preset().name()
                            : "effects off", effects.isTransitioning() ? " (fading)" : "", effects.lastPasses(),
                    effects.surfaceCount(), effects.lastMillis(), Math.max(0.0, effects.lastGpuMillis()),
                    stage.targetCount(), stage.aliveCount()));
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        stage.display();

        // The interface is out of the effects
        effects.apply();
        plate.display(status);
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (stage != null)
            stage.unload();
        if (plate != null)
            plate.unload();
        if (status != null)
            status.unload();
    }
}
