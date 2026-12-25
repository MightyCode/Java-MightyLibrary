package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.SpriteFlash;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;

/**
 * The flashes of the sprites, four side by side started again by FLASH: a knight entity flashed white by its
 * FlashComponent, a knight that blinks red and one whose white fades, each by a SpriteFlash applied to its renderer,
 * and a textured rectangle.
 */
public final class FlashZone {
    /** Starts the four flashes again. */
    public static final int FLASH = GLFW_KEY_F;

    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f RED = new Color4f(1f, 0f, 0f, 1f);
    // Seconds
    private static final float HIT = 0.15f;
    private static final float BLINK = 0.2f;
    private static final float BLINKS = 1f;
    private static final float FADE = 0.5f;

    private static final float SCALE = 10;
    private static final int COLUMNS = 4;
    private static final float PICTURE_SIDE = 220;

    private final DemoZoneArea area;

    private EntityWorld world;
    private FlashComponent hit;
    private Animation2DRenderer blinking;
    private Animation2DRenderer fading;
    private RectangleRenderer picture;
    private final SpriteFlash blinkingFlash = new SpriteFlash();
    private final SpriteFlash fadingFlash = new SpriteFlash()
            .setCurve(ETweeningType.Linear, ETweeningBehaviour.In);
    private final SpriteFlash pictureFlash = new SpriteFlash();

    // rect = {left, top, width, height} in units of the world
    public FlashZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** knightSet = the animation set of the knight, its texture channel "knight" and the channel "tileset" loaded. */
    public void launch(AnimationSetData knightSet) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Flashes");
        area.text(DemoZoneArea.MARGIN, 52, 18).setText("The sprites turn to a color, their dark parts too, their "
                + "transparent parts kept");
        title(0, "FlashComponent of an entity: white, " + HIT + " s");
        title(1, "SpriteFlash: red blinks of " + BLINK + " s, during " + BLINKS + " s");
        title(2, "SpriteFlash with a curve: white, fades in " + FADE + " s");
        title(3, "A textured rectangle: white, " + HIT + " s");

        float bottom = area.y() + area.height() - 40;
        world = new EntityWorld("flash");
        Entity knight = new Entity("flashedKnight").setPosition(columnCenter(0), bottom);
        knight.add(new AnimationComponent(knightOf(knightSet)));
        hit = knight.add(new FlashComponent());
        world.add(knight);

        blinking = knightOf(knightSet);
        blinking.setPosition(new Vector2f(columnCenter(1), bottom));
        fading = knightOf(knightSet);
        fading.setPosition(new Vector2f(columnCenter(2), bottom));

        picture = new RectangleRenderer(EngineResources.TEXTURE_2D);
        picture.setMainTextureChannel("tileset");
        picture.setSizePix(PICTURE_SIDE, PICTURE_SIDE);
        picture.setPosition(new Vector2f(columnCenter(3) - PICTURE_SIDE / 2, bottom - PICTURE_SIDE));
    }

    private void title(int column, String text) {
        area.text(DemoZoneArea.MARGIN + column * columnWidth(), 100, 18).setMaxWidth(columnWidth() - 20)
                .setText(text);
    }

    private float columnWidth() {
        return (area.width() - 2 * DemoZoneArea.MARGIN) / COLUMNS;
    }

    private float columnCenter(int column) {
        return area.x() + DemoZoneArea.MARGIN + (column + 0.5f) * columnWidth();
    }

    private static Animation2DRenderer knightOf(AnimationSetData set) {
        Animation2DRenderer knight = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        knight.setMainTextureChannel("knight");
        knight.init(new Animator(set));
        knight.setScale(new Vector2f(SCALE));
        return knight;
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(FLASH)) {
            hit.play(WHITE, HIT);
            blinkingFlash.blink(RED, BLINK, BLINKS);
            fadingFlash.play(WHITE, FADE);
            pictureFlash.play(WHITE, HIT);
        } else {
            float seconds = GameTime.DeltaTime();
            world.update();
            blinkingFlash.update(seconds);
            fadingFlash.update(seconds);
            pictureFlash.update(seconds);
        }
        blinkingFlash.applyTo(blinking);
        fadingFlash.applyTo(fading);
        pictureFlash.applyTo(picture);

        blinking.update();
        fading.update();
    }

    public void display() {
        area.display();
        world.draw();
        blinking.display();
        fading.display();
        picture.display();
    }

    // Also for a zone not launched yet: the launch of an earlier zone failed
    public void unload() {
        area.unload();
        if (world != null) {
            world.clear();
            world.unregister();
            world = null;
        }
        if (blinking != null)
            blinking.unload();
        if (fading != null)
            fading.unload();
        if (picture != null)
            picture.unload();
    }

    // Read by the tests: the flash of the entity, the blinks, the fade, the rectangle
    public List<SpriteFlash> flashes() {
        return List.of(hit.flash(), blinkingFlash, fadingFlash, pictureFlash);
    }
}
