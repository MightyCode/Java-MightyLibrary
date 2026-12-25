package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.particles.EParticleSpace;
import io.github.mightycode.mightylib.graphics.particles.EWhenFull;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RepeatedImageRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector4f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * What scrolls, side by side, on one clock that PAUSE stops: a ground repeated from a region of the tileset with the
 * prints of a walker left on it, another region that goes slantwise in a turned rectangle, and water whose texture
 * repeats by itself ("wrap" of textures.json), moved by its texture coordinates.
 */
public final class ScrollingZone {
    /** Pauses the clock of the zone, or lets it go on. */
    public static final int PAUSE = GLFW_KEY_P;

    // The floors of the tileset, in pixels: the ground (64 x 32), the stone (32 x 32)
    private static final float TILESET_WIDTH = 448, TILESET_HEIGHT = 576;
    private static final Vector4f GROUND = new Vector4f(192 / TILESET_WIDTH, 256 / TILESET_WIDTH,
            448 / TILESET_HEIGHT, 480 / TILESET_HEIGHT);
    private static final Vector4f STONE = new Vector4f(128 / TILESET_WIDTH, 160 / TILESET_WIDTH,
            448 / TILESET_HEIGHT, 480 / TILESET_HEIGHT);
    private static final float IMAGE_SCALE = 2;

    private static final float TOP = 140, HEIGHT = 270;
    private static final float GROUND_WIDTH = 880;
    private static final float STONE_SIDE = 190;
    private static final float WATER_WIDTH = 440;
    // The water shows a square of its texture this large, in units of the world
    private static final float WATER_IMAGE = 256;

    // Units per second
    private static final float SPEED = 90;
    // Seconds between two prints, their size and the most of them: the oldest goes before the border of the ground
    private static final float PRINT_EVERY = 0.3f;
    private static final float PRINT_SIZE = 14;
    private static final int PRINTS = 15;

    private final DemoZoneArea area;

    private Clock clock;
    private Scroll2D scroll;
    private Scroll2D slant;
    private RepeatedImageRenderer ground;
    private RepeatedImageRenderer stone;
    private RectangleRenderer water;
    private RectangleRenderer walker;
    private final Vector4f waterPosition = new Vector4f();

    private final ParticleFrame2D marks = new ParticleFrame2D();
    private final ParticleOptions onGround = new ParticleOptions().frame(marks);
    private Particles2D particles;
    private ParticleEffectData print;
    private float untilPrint;
    private boolean left;

    // rect = {left, top, width, height} in units of the world
    public ScrollingZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** time = that of the engine; the texture channels "tileset" and "waterRepeated" loaded. */
    public void launch(GameTime time) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Scrolling");
        area.text(DemoZoneArea.MARGIN, 52, 18).setText("Images repeated and cut to their rectangle; the prints stay "
                + "on the same pixel of the ground");
        float stoneX = DemoZoneArea.MARGIN + GROUND_WIDTH + 40;
        float waterX = area.width() - DemoZoneArea.MARGIN - WATER_WIDTH;
        title(DemoZoneArea.MARGIN, GROUND_WIDTH, "RepeatedImageRenderer and Scroll2D: a region of an atlas, "
                + (int) SPEED + " units per second");
        title(stoneX, waterX - stoneX - 20, "Another region, slantwise, in a turned rectangle");
        title(waterX, WATER_WIDTH, "\"wrap\": \"repeat\" of a linear texture, moved by setTexturePosition");

        clock = time.game().child();
        scroll = new Scroll2D().setSpeed(-SPEED, 0).setClock(clock).drive(marks);
        slant = new Scroll2D().setSpeed(SPEED / 3, SPEED / 3).setClock(clock);

        float top = area.y() + TOP;
        ground = repeated(GROUND).setScroll(scroll).setSize(GROUND_WIDTH, HEIGHT)
                .setPosition(area.x() + DemoZoneArea.MARGIN, top);
        stone = repeated(STONE).setScroll(slant).setSize(STONE_SIDE, STONE_SIDE)
                .setReferenceDirection(EDirection.None)
                .setPosition(area.x() + (stoneX + waterX) / 2, top + HEIGHT / 2);
        stone.setRotationZ((float) Math.PI / 6);

        water = new RectangleRenderer(EngineResources.TEXTURE_2D);
        water.setMainTextureChannel("waterRepeated");
        water.setSizePix(WATER_WIDTH, HEIGHT);
        water.setPosition(new Vector2f(area.x() + waterX, top));

        walker = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        walker.setColorMode(new Color4f(0.75f, 0.2f, 0.15f, 1f));
        walker.setSizePix(28, 44);
        walker.setReferenceDirection(EDirection.Down);
        walker.setPosition(new Vector2f(walkerX(), walkerY()));

        print = new ParticleEffectData("scrollingPrint", ParticleEffect.of(ParticleEmitter.builder().burst(1)
                .infiniteLifetime().size(PRINT_SIZE).color(new Color4f(0.16f, 0.13f, 0.08f, 0.7f))
                .space(EParticleSpace.FRAME).capacity(PRINTS).whenFull(EWhenFull.REPLACE_OLDEST).build()));
        particles = new Particles2D("scrolling").setClock(clock);
        placeWater();
    }

    private void title(float x, float width, String text) {
        area.text(x, 92, 18).setMaxWidth(width).setText(text);
    }

    private static RepeatedImageRenderer repeated(Vector4f region) {
        RepeatedImageRenderer renderer = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
        renderer.setMainTextureChannel("tileset");
        return renderer.setTextureRegion(region).setImageScale(IMAGE_SCALE);
    }

    private float walkerX() {
        return area.x() + DemoZoneArea.MARGIN + GROUND_WIDTH / 2;
    }

    private float walkerY() {
        return area.y() + TOP + HEIGHT / 2;
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(PAUSE)) {
            if (clock.isPaused())
                clock.resume();
            else
                clock.pause();
        }

        // Before the particles: they read the frame it drives
        scroll.update();
        slant.update();

        untilPrint -= clock.delta();
        if (untilPrint <= 0) {
            untilPrint += PRINT_EVERY;
            left = !left;
            particles.burst(print, walkerX(), walkerY() + (left ? -8 : 8), onGround);
        }
        particles.update();
    }

    // The part of the texture shown, beyond 0..1: the texture repeats
    private void placeWater() {
        float moved = (float) (scroll.x() / WATER_IMAGE % 1);
        waterPosition.set(-moved, -moved + WATER_WIDTH / WATER_IMAGE, 0, HEIGHT / WATER_IMAGE);
        water.setTexturePosition(waterPosition);
    }

    public void display() {
        area.display();
        ground.display();
        // On the ground, under the walker
        particles.display();
        walker.display();
        stone.display();
        placeWater();
        water.display();
    }

    // Also for a zone not launched yet: the launch of an earlier zone failed
    public void unload() {
        area.unload();
        if (particles != null) {
            particles.unload();
            particles = null;
        }
        if (scroll != null)
            scroll.unload();
        if (ground != null)
            ground.unload();
        if (stone != null)
            stone.unload();
        if (water != null)
            water.unload();
        if (walker != null)
            walker.unload();
    }

    // Read by the tests
    public Scroll2D scroll() {
        return scroll;
    }

    public ParticleFrame2D marks() {
        return marks;
    }

    public int printCount() {
        return particles.aliveCount();
    }
}
