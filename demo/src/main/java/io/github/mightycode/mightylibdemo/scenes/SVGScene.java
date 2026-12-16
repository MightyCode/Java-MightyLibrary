package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The SVG files of the demo drawn as vectors (SVGRenderer): the coin at four sizes, hearts tinted by their
 * currentColor, buttons faded, a turning gear, a dashed outline whose cross keeps its width in pixels
 * (non-scaling-stroke), mirrored and stretched files, a row of linear and radial gradients (spread methods, focus,
 * transforms, transparent stop, stroke, group opacity) computed per pixel, clip paths and semi-transparent strokes
 * crossing themselves (blended once, also under the opacity of the renderer). Every file is one draw of the 2D batch;
 * the geometry of each file is built on the workers at the level of detail of its size on screen (a new level at each
 * zoom by 2, the nearest one drawn while it builds): the level of the largest coin is shown at the top left.
 */
public class SVGScene extends Scene {
    private static final Color4f[] TINTS = {null, new Color4f(0.9f, 0.15f, 0.2f, 1f),
            new Color4f(0.2f, 0.5f, 1f, 1f), new Color4f(0.3f, 0.85f, 0.35f, 1f), new Color4f(1f, 1f, 1f, 1f)};
    private static final float GEAR_SPEED = 0.6f;

    private final List<SVGRenderer> files = new ArrayList<>();
    private SVGRenderer largestCoin;
    private SVGRenderer gear;
    private float gearAngle;
    private Text info;
    private int shownAsked = Integer.MIN_VALUE, shownDrawn = Integer.MIN_VALUE;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"svg"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);

        Camera2D hudCamera = screenCamera2D();
        DemoCamera.free(this);
        setClearColor(0.1f, 0.11f, 0.14f, 1f);

        // The coin at four sizes: a level of detail each
        float x = 30;
        for (int i = 0; i < 4; ++i) {
            float size = 32 << i;
            SVGRenderer coin = file("coin", x, 60);
            coin.setSize(size, size);
            x += size + 20;
            largestCoin = coin;
        }

        // Hearts tinted by their currentColor (the first one keeps the color of the file)
        for (int i = 0; i < TINTS.length; ++i)
            file("heart", 30 + i * 80, 350).setSize(64, 64).setCurrentColor(TINTS[i]);

        // Buttons faded by the opacity of the renderer
        float[] opacities = {1f, 0.6f, 0.3f};
        for (int i = 0; i < opacities.length; ++i)
            file("button", 30 + i * 140, 440).setOpacity(opacities[i]);

        // A turning gear, mirrored and stretched files
        gear = file("gear", 560, 400);
        gear.setSize(96, 96).setReferenceDirection(EDirection.None);
        file("coin", 640, 352).setSize(-64, 64);
        file("heart", 720, 352).setSize(110, 50);

        // A dashed outline (user units) whose cross and ring keep their width in pixels: compare when zooming
        file("outline", 30, 520);
        file("outline", 160, 520).setSize(300, 180);

        // Linear and radial gradients: pad, reflect, repeat, focus, turned, transparent, on a stroke, in a faded group
        file("gradients", 480, 470);

        // Clip paths (turned, on a heart, nested, evenodd, objectBoundingBox, on a gradient stroke and a non-scaling
        // stroke) and semi-transparent strokes crossing themselves, blended once; the same file and a coin faded by
        // the opacity of the renderer
        file("clips", 620, 60);
        file("clips", 1040, 60).setSize(200, 130).setOpacity(0.5f);
        file("coin", 1040, 210).setSize(96, 96).setOpacity(0.5f);

        // The geometries asked at once: the first frame draws them
        files.forEach(SVGRenderer::prepare);

        info = new Text();
        info.setReferenceCamera(hudCamera);
        info.setFontSize(18).setReference(EDirection.LeftUp).setColor(new Color4f(1, 1, 1, 1))
                .setPosition(new Vector2f(10, 10));
        info.setText("");
    }

    private SVGRenderer file(String name, float x, float y) {
        SVGRenderer renderer = new SVGRenderer(name);
        renderer.setX(x);
        renderer.setY(y);
        files.add(renderer);
        return renderer;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());

        gearAngle = (gearAngle + GEAR_SPEED * GameTime.DeltaTime()) % (float) (2 * Math.PI);
        gear.setRotationZ(gearAngle);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (SVGRenderer file : files)
            file.display();

        // Shown when the level of the largest coin changes: asked by its size on screen, drawn once built
        if (largestCoin.getDetailLevel() != shownAsked || largestCoin.getDrawnDetailLevel() != shownDrawn) {
            shownAsked = largestCoin.getDetailLevel();
            shownDrawn = largestCoin.getDrawnDetailLevel();
            info.setText("Largest coin: level of detail " + shownAsked
                    + (shownDrawn == shownAsked ? "" : " (level " + shownDrawn + " drawn while it builds)"));
        }
        info.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        for (SVGRenderer file : files)
            file.unload();
        files.clear();
        if (info != null)
            info.unload();
    }
}
