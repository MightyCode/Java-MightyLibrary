package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * A room with two ambiances made by full screen effects, faded from one to the other, a flash, an effect written by
 * the game (assets/ambiance of the jar), and an interface the effects do not touch.
 */
public class AmbianceRoom extends Scene {
    /** The settings of the game: its shader and its color lookup table in its jar. */
    public static EngineConfig config() {
        return new EngineConfig().setVirtualSize(320, 180).addPlugin(new AmbiancePlugin());
    }

    private static final class AmbiancePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "ambiance";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    // @start region=effect
    /** The air trembles with the heat: rows of the image sway, as a wave that rises. */
    public static final class HeatHaze extends ScreenEffect2D {
        public static final String NAME = "haze";
        public static final String AMPLITUDE = "amplitude";

        // The parameters: a name for the presets, the uniform of the shader, the first value and its bounds
        private final ScreenEffectParameter amplitude = number(AMPLITUDE, "hazeAmplitude", 0f, 0f, 8f);
        private final ScreenEffectParameter phase = number("phase", "hazePhase", 0f, 0f, 6.2832f);

        public HeatHaze() {
            super(NAME, "heatHaze");
        }

        // At each tick, by the clock of the chain: never moved while drawing
        @Override
        protected void update(float seconds) {
            phase.setNumber((phase.getNumber() + 4f * seconds) % 6.2832f);
        }

        // Without sway there is nothing to draw: the effect is skipped
        @Override
        protected int passes() {
            return amplitude.getNumber() > 0f ? 1 : 0;
        }
    }
    // @end

    // @start region=launch
    private ScreenEffects2D effects;
    private final VignetteEffect2D vignette = new VignetteEffect2D();
    private final ColorVeilEffect2D veil = new ColorVeilEffect2D();
    private RectangleRenderer lifeBar;

    @Override
    public void launch(String[] args) {
        setClearColor(0.35f, 0.4f, 0.45f);

        // Applied in this order: the heat moves the image, the table grades it, the vignette and the veil cover it
        effects = enableScreenEffects2D();
        effects.add(new HeatHaze()).add(new ColorGradingEffect2D()).add(vignette).add(veil);
        effects.transitionTo(CALM, 0);

        createWorld();
    }
    // @end

    private void createWorld() {
        RectangleRenderer wall = rectangle(new Color4f(0.7f, 0.65f, 0.5f, 1f), 200, 100);
        wall.setPosition(new Vector2f(60, 40));
        addDisplayable(wall);
        lifeBar = rectangle(new Color4f(0.2f, 0.9f, 0.3f, 1f), 80, 8);
        lifeBar.setReferenceCamera(screenCamera2D());
        lifeBar.setPosition(new Vector2f(8, 8));
    }

    // @start region=presets
    // A value per parameter, both found by their names: what a preset does not name keeps its value
    private static final ScreenEffectPreset CALM = new ScreenEffectPreset("calm")
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, EngineResources.NEUTRAL_LUT)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 1f)
            .set(HeatHaze.NAME, HeatHaze.AMPLITUDE, 0f);
    private static final ScreenEffectPreset DANGER = new ScreenEffectPreset("danger")
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, "ember")
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 0.5f)
            .set(HeatHaze.NAME, HeatHaze.AMPLITUDE, 2f);

    /** The ambiance changes: from the current values to those of the preset, in two seconds. */
    public void setDanger(boolean danger) {
        effects.transitionTo(danger ? DANGER : CALM, 2);
    }

    /** Lightning: the image turns white, and comes back in a quarter of a second. */
    public void lightning() {
        veil.flash(new Color4f(1f, 1f, 1f, 1f), 0.25f);
    }
    // @end

    // @start region=update
    private float time;

    @Override
    public void update() {
        super.update();
        // A value changed at each tick: the vignette beats, whatever the preset
        time += GameTime.DeltaTime();
        vignette.setIntensity(0.85f + 0.15f * (float) Math.sin(time * 6f));
    }
    // @end

    // @start region=display
    @Override
    public void display() {
        setVirtualScene();
        clear();
        // The world, then the effects over it
        super.display();
        effects.apply();
        // The interface, drawn over the result: always sharp and in its own colors
        lifeBar.display();
        setAndDisplayRealScene();
    }
    // @end

    private static RectangleRenderer rectangle(Color4f color, float width, float height) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        return rectangle;
    }

    @Override
    public void unload() {
        super.unload();
        lifeBar.unload();
    }
}
