package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RepeatedImageRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Scroll2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import org.joml.Vector2f;
import org.joml.Vector4f;

/**
 * A ground that starts to scroll under the player, made of the left half of a small atlas (assets/ground/textures),
 * and a mist over it whose texture repeats by itself.
 */
public class ScrollingGround extends Scene {
    /** The speed the ground reaches, in units per second, and the seconds it takes to reach it. */
    public static final float SPEED = 120, START = 2;

    /** The settings of the game: add {@code setStartScene(ScrollingGround::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new GroundPlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/ground/)
    private static final class GroundPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "ground";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    private RepeatedImageRenderer ground;
    private Scroll2D scroll;
    private RectangleRenderer mist;
    private final Vector4f mistPart = new Vector4f();

    @Override
    public void launch(String[] args) {
        // @start region=scroll
        scroll = new Scroll2D().setSpeed(0, SPEED);
        addUpdatable(scroll);
        // @end
        // It starts still
        scroll.setSpeed(0, 0);

        // @start region=ground
        ground = new RepeatedImageRenderer(EngineResources.TEXTURE_2D);
        ground.setMainTextureChannel("floors");
        // The left half of the picture: left, right, top, bottom
        ground.setTextureRegion(new Vector4f(0, 0.5f, 0, 1));
        // The rectangle in units, each pixel of the picture drawn as 4 units
        ground.setPosition(240, 0).setSize(800, 720).setImageScale(4);
        ground.setScroll(scroll);
        addDisplayable(ground);
        // @end

        mist = new RectangleRenderer(EngineResources.TEXTURE_2D);
        mist.setMainTextureChannel("mist");
        mist.setSizePix(800, 720);
        mist.setPosition(new Vector2f(240, 0));
        addDisplayable(mist);
    }

    // @start region=start
    @Override
    public void update() {
        super.update();
        // Faster at each tick, up to its speed
        float faster = scroll.speedY() + SPEED / START * GameTime.DeltaTime();
        scroll.setSpeed(0, Math.min(SPEED, faster));
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // @start region=wrap
        // 2.5 times the texture across, moved up to a whole texture: it repeats beyond 0..1
        float moved = (float) (scroll.y() / 320 % 1);
        mist.setTexturePosition(mistPart.set(0, 2.5f, -moved, 2.25f - moved));
        // @end
        super.display();
        setAndDisplayRealScene();
    }

    /** The scroll of the ground, for the test. */
    public Scroll2D scroll() {
        return scroll;
    }

    /** The ground, for the test. */
    public RepeatedImageRenderer ground() {
        return ground;
    }
}
