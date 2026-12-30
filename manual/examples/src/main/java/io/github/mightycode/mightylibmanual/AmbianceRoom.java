package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorGradingEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectParameter;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectRoute;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectSurface;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData;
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

    // @start region=routed
    /** Soft focus, as in a dream: the image blurred at a quarter of its size, mixed over the sharp one. */
    public static final class Dream extends ScreenEffect2D {
        public static final String NAME = "dream";
        public static final String AMOUNT = "amount";

        private final ScreenEffectParameter amount = number(AMOUNT, "dreamAmount", 0f, 0f, 1f);
        // Work surfaces of the effect: the engine makes them, sizes them with the view and frees them
        private final ScreenEffectSurface small = surface(0.25f);
        private final ScreenEffectSurface soft = surface(0.25f);

        public Dream() {
            super(NAME, "dream");
        }

        @Override
        protected int passes() {
            return amount.getNumber() > 0f ? 3 : 0;
        }

        // Where each pass reads and writes: it reads what the one before it wrote, unless told otherwise, and the
        // last one writes the image of the chain
        @Override
        protected void route(int pass, ScreenEffectRoute route) {
            if (pass == 0)
                route.write(small);
            else if (pass == 1)
                route.write(soft);
            else
                route.readInput().addImage("dreamSoft", 1, soft);
        }

        // A blur mixes light
        @Override
        protected boolean linear() {
            return true;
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

        // Applied in this order: the heat moves the image, its bright colors glow, the table grades it, the vignette
        // and the veil cover it
        effects = enableScreenEffects2D();
        effects.add(new HeatHaze()).add(new BloomEffect2D()).add(new Dream()).add(new ColorGradingEffect2D())
                .add(vignette).add(veil);
        effects.transitionTo(CALM, 0);

        createWorld();
    }
    // @end

    private void createWorld() {
        RectangleRenderer wall = rectangle(new Color4f(0.7f, 0.65f, 0.5f, 1f), 200, 100);
        wall.setPosition(new Vector2f(60, 40));
        addDisplayable(wall);
        RectangleRenderer lamp = rectangle(new Color4f(1f, 1f, 0.8f, 1f), 10, 10);
        lamp.setPosition(new Vector2f(180, 60));
        // @start region=glow
        // A small lamp, its halo as strong as the one of a large one
        lamp.setGlow(3f);
        // @end
        addDisplayable(lamp);
        lifeBar = rectangle(new Color4f(0.2f, 0.9f, 0.3f, 1f), 80, 8);
        lifeBar.setReferenceCamera(screenCamera2D());
        lifeBar.setPosition(new Vector2f(8, 8));
    }

    // @start region=presets
    // A value per parameter, both found by their names: what a preset does not name keeps its value
    private static final ScreenEffectPreset CALM = new ScreenEffectPreset("calm")
            .setTexture(ColorGradingEffect2D.NAME, ColorGradingEffect2D.LUT, EngineResources.NEUTRAL_LUT)
            .set(VignetteEffect2D.NAME, VignetteEffect2D.RADIUS, 1f)
            .set(BloomEffect2D.NAME, BloomEffect2D.STRENGTH, 0f)
            .set(Dream.NAME, Dream.AMOUNT, 0f)
            .set(HeatHaze.NAME, HeatHaze.AMPLITUDE, 0f);
    // @end

    // @start region=presetFile
    // The presets of this scene, loaded before its launch (assets/ambiance/batchs/ambiance.batch)
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"ambiance"};
    }

    /** The ambiance changes: from the current values to those of the preset, in two seconds. */
    public void setDanger(boolean danger) {
        if (danger)
            effects.transitionTo(resources().getResource(ScreenEffectPresetData.class, "danger"), 2);
        else
            effects.transitionTo(CALM, 2);
    }
    // @end

    /** Lightning: the image turns white, and comes back in a quarter of a second. */
    public void lightning() {
        veil.flash(new Color4f(1f, 1f, 1f, 1f), 0.25f);
    }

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
