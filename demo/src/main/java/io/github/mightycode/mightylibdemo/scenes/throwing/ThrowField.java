package io.github.mightycode.mightylibdemo.scenes.throwing;

import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RepeatedImageRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * What Throw2D shows of its level, for a camera that does not move: clouds that the wind of the turn drives, slower the
 * farther they are, and a ground that goes by under the projectile once it has crossed two thirds of the screen, with
 * the dust of the impact on it. It reads the level and changes nothing of it. In units, from the top left corner of the
 * screen. The time of the game.
 */
public final class ThrowField {
    public static final int PPU = 32;
    public static final float WIDTH = 40, HEIGHT = 22.5f;

    // Of the thrower on the screen, on the flat ground
    private static final float THROWER_X = 4, GROUND_Y = 19;
    // The place of the projectile on the screen from which the ground goes by
    private static final float FOLLOWED_X = WIDTH * 2 / 3;
    private static final float GAUGE_WIDTH = 4, GAUGE_HEIGHT = 0.5f;

    // From the farthest one: its top, its pace for the wind, its scale, its opacity. The image is 32 pixels high.
    // Light enough for the texts to be read over them
    private static final float[][] CLOUDS = {{4.5f, 0.2f, 2, 0.12f}, {7, 0.45f, 3, 0.16f}, {10.5f, 0.8f, 4, 0.2f}};
    private static final int CLOUDS_HEIGHT = 32;

    private static final Color4f GRASS = new Color4f(0.3f, 0.55f, 0.25f, 1f);
    private static final Color4f DUST = new Color4f(0.62f, 0.5f, 0.38f, 0.9f);
    private static final Color4f SHADE = new Color4f(0, 0, 0, 0.6f);
    private static final Color4f[] COLORS = {ColorList.Orange(), ColorList.Cyan(), ColorList.Magenta(),
            ColorList.Yellow()};

    private final GameTime time;
    private final Scroll2D[] winds = new Scroll2D[CLOUDS.length];
    private final RepeatedImageRenderer[] clouds = new RepeatedImageRenderer[CLOUDS.length];
    // Its offset goes to the left, from 0 under the thrower
    private final ParticleFrame2D onGround = new ParticleFrame2D();
    private final Scroll2D ground;
    private final RepeatedImageRenderer earth;
    private final RectangleRenderer rectangle;
    // The strength of the throw being charged
    private final GaugeRenderer strength;

    private final Particles2D particles = new Particles2D("throw");
    private final ParticleOptions dustOptions = new ParticleOptions().frame(onGround);
    private final ParticleEffectData dust = new ParticleEffectData("throwDust", ParticleEffect.of(
            ParticleEmitter.builder().burst(18).lifetime(0.3f, 0.7f).speed(2, 6)
                    .direction((float) -Math.PI * 0.9f, (float) -Math.PI * 0.1f).gravity(0, 12).size(0.15f, 0.4f)
                    .color(DUST).space(EParticleSpace.FRAME).build()));

    private EThrowPhase phase = EThrowPhase.MENU;
    // The projectile at the last tick and at the one before: a frame is drawn between them
    private float x, height, previousX, previousHeight;

    /** The textures of the batch "throw" are loaded; time = that of the engine. */
    public ThrowField(GameTime time) {
        this.time = time;
        for (int i = 0; i < CLOUDS.length; ++i) {
            float scale = CLOUDS[i][2];
            winds[i] = new Scroll2D();
            clouds[i] = repeated("throwClouds").setImageScale(scale).setScroll(winds[i])
                    .setTint(new Color4f(1, 1, 1, CLOUDS[i][3])).setPosition(0, CLOUDS[i][0])
                    .setSize(WIDTH, CLOUDS_HEIGHT * scale / PPU);
        }
        ground = new Scroll2D().drive(onGround);
        earth = repeated("throwEarth").setImageScale(2).setScroll(ground).setPosition(0, GROUND_Y)
                .setSize(WIDTH, HEIGHT - GROUND_Y);
        rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        strength = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D).setSize(GAUGE_WIDTH, GAUGE_HEIGHT)
                .setReferenceDirection(EDirection.Up);
    }

    private static RepeatedImageRenderer repeated(String texture) {
        RepeatedImageRenderer renderer = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
        renderer.setMainTextureChannel(texture);
        return renderer;
    }

    /** After the tick of the level: the speeds are those of this tick, then what they move, the dust at the end. */
    public void update(ThrowLevel level) {
        EThrowPhase before = phase;
        phase = level.phase();
        boolean landed = phase == EThrowPhase.LANDED && before != EThrowPhase.LANDED;
        if (phase != EThrowPhase.FLIGHT && phase != EThrowPhase.LANDED && ground.x() != 0)
            ground.setOffset(0, 0);

        for (int i = 0; i < winds.length; ++i) {
            winds[i].setSpeed(level.wind() * CLOUDS[i][1], 0);
            winds[i].update();
        }
        boolean goesBy = phase == EThrowPhase.FLIGHT && screenX(level.x()) >= FOLLOWED_X;
        ground.setSpeed(goesBy ? -Math.max(0, level.speedX()) : 0, 0);
        ground.update();

        previousX = x;
        previousHeight = height;
        x = level.x();
        height = level.height();
        if (phase != EThrowPhase.FLIGHT && !landed) {
            previousX = x;
            previousHeight = height;
        }
        if (landed && !level.isPassed())
            particles.burst(dust, screenX(x), GROUND_Y - height, dustOptions);
        particles.update();
    }

    /** Where this distance from the thrower is on the screen now. */
    public float screenX(float x) {
        return THROWER_X + x + (float) ground.x();
    }

    public void display(ThrowLevel level) {
        for (RepeatedImageRenderer layer : clouds)
            layer.display();
        showGround(level);
        if (phase != EThrowPhase.MENU && phase != EThrowPhase.RESULT)
            showThrow(level);
        particles.display();
    }

    private void showGround(ThrowLevel level) {
        earth.display();
        // From the step under the left side of the screen
        float width = ThrowLevel.BUMP_WIDTH;
        int first = (int) Math.floor((-THROWER_X - ground.x()) / width);
        for (int step = first; screenX(step * width) < WIDTH; ++step) {
            float bump = level.ground((step + 0.5f) * width);
            fill(screenX(step * width), GROUND_Y - bump, width, bump + 0.25f, GRASS);
        }
    }

    private void showThrow(ThrowLevel level) {
        Color4f color = COLORS[level.player()];
        fill(screenX(-0.4f), GROUND_Y - 1.5f, 0.8f, 1.5f, color);
        if (level.isCharging()) {
            strength.setPosition(screenX(0), GROUND_Y - 3.5f).setColors(color, SHADE).setValue(level.strength());
            strength.display();
        }
        float side = level.isHeavy() ? 0.8f : 0.5f;
        float part = time.isInterpolating() ? time.tickFraction() : 1;
        fill(screenX(previousX + (x - previousX) * part) - side / 2,
                GROUND_Y - (previousHeight + (height - previousHeight) * part) - side, side, side, color);
    }

    /** Darkens the screen under a menu. */
    public void shade() {
        fill(0, 0, WIDTH, HEIGHT, SHADE);
    }

    private void fill(float left, float top, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(left, top));
        rectangle.setSizePix(width * PPU, height * PPU);
        rectangle.display();
    }

    public void unload() {
        for (int i = 0; i < clouds.length; ++i) {
            clouds[i].unload();
            winds[i].unload();
        }
        particles.unload();
        earth.unload();
        ground.unload();
        rectangle.unload();
        strength.unload();
    }

    // Read by the tests

    /** What drives a layer of clouds, from the farthest one. */
    public Scroll2D cloudScroll(int layer) {
        return winds[layer];
    }

    public Scroll2D groundScroll() {
        return ground;
    }

    public ParticleFrame2D dustFrame() {
        return onGround;
    }

    /** The gauge over the thrower, as it was last drawn. */
    public GaugeRenderer strengthGauge() {
        return strength;
    }

    public int dustCount() {
        return particles.aliveCount();
    }
}
