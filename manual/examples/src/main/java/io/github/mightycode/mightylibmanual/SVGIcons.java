package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ISVGAnimationListener;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * The example of the guide SVG drawings: one SVG file (assets/icons/svg/gem.svg) drawn as a large icon tinted by
 * currentColor, a row of small still icons in texture, an icon changed by the handles of its elements. The sparkle of
 * the file turns by itself; SPACE begins the pulse of the gem of the large icon (the animation "flash"), P pauses or
 * plays its animations.
 */
public class SVGIcons extends Scene {
    /** The action that begins the pulse of the gem, the animation "flash" of the file (SPACE). */
    public static final InputAction FLASH = InputAction.of("icons:flash");
    /** The action that pauses or plays the animations of the large icon (P). */
    public static final InputAction PAUSE = InputAction.of("icons:pause");

    /** The settings of the game: a unit of the world is 16 pixels, its files in its jar, its keys. */
    public static EngineConfig config() {
        return new EngineConfig().setPixelsPerUnit(16).addPlugin(new IconsPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/icons/), the loader of the SVG files, the keys
    private static final class IconsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "icons";
        }

        @Override
        public void register(EngineRegistry registry) {
            // The SVG files are read by an optional loader
            registry.resources().add(new SVGDataLoader()).classpath();
            registry.inputs().action(FLASH, new InputSimple(GLFW_KEY_SPACE, EInputType.Keyboard));
            registry.inputs().action(PAUSE, new InputSimple(GLFW_KEY_P, EInputType.Keyboard));
        }
    }
    // @end

    private SVGRenderer large, changed;
    private final List<SVGRenderer> row = new ArrayList<>();
    private int flashes;

    // The SVG file loaded before the launch (assets/icons/batchs/icons.batch)
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"icons"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.12f, 0.13f, 0.18f);

        // @start region=draw
        // 6 units wide, centered on (8, 6); the badge drawn in the color given here
        large = new SVGRenderer("gem");
        large.setSize(6, 6).setReferenceDirection(EDirection.None).setCurrentColor(new Color4f(0.85f, 0.3f, 0.45f, 1f));
        large.setX(8);
        large.setY(6);
        // @end

        // @start region=texture
        // Many small icons that never change: drawn through one image of the file, shared by all of them
        for (int i = 0; i < 6; ++i) {
            SVGRenderer icon = new SVGRenderer("gem");
            icon.setSize(1.5f, 1.5f).setDrawMode(ESVGDrawMode.TEXTURE);
            // The pose of the file: its sparkle does not turn, the image is never made again
            icon.animation().setAutoplay(false);
            icon.setX(14 + i * 2);
            icon.setY(2);
            row.add(icon);
        }
        // @end

        // @start region=element
        // The elements of this renderer only, by their id in the file: no sparkle, a green gem
        changed = new SVGRenderer("gem");
        changed.setSize(4, 4);
        changed.setX(14);
        changed.setY(5);
        changed.element("sparkle").setVisible(false);
        changed.element("gem").setFillColor(new Color4f(0.45f, 0.9f, 0.5f, 1f));
        // @end

        // @start region=animation
        // The play of the animations of the file: twice faster, told when the flash begins
        large.animation().setSpeed(2f);
        large.animation().setListener(new ISVGAnimationListener() {
            @Override
            public void onBegin(SVGAnimation animation) {
                if ("flash".equals(animation.id()))
                    ++flashes;
            }
        });
        // @end

        addDisplayable(large);
        for (SVGRenderer icon : row)
            addDisplayable(icon);
        addDisplayable(changed);
    }

    // @start region=update
    @Override
    public void update() {
        super.update();
        // begin="indefinite" in the file: the game begins it
        if (context().getInputManager().inputPressed(FLASH))
            large.animation().begin("flash");
        if (context().getInputManager().inputPressed(PAUSE)) {
            if (large.animation().isPaused())
                large.animation().play();
            else
                large.animation().pause();
        }
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }

    /** The large icon, tinted, its animations twice faster. */
    public SVGRenderer large() {
        return large;
    }

    /** The small icons drawn in texture. */
    public List<SVGRenderer> row() {
        return row;
    }

    /** The icon changed by its handles: no sparkle, a green gem. */
    public SVGRenderer changed() {
        return changed;
    }

    /** The pulses begun since the launch, as told by the listener. */
    public int flashes() {
        return flashes;
    }
}
