package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.debug.DebugLifetimes;
import io.github.mightycode.mightylib.graphics.debug.EDebugSpace;
import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera2DComponent;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Pixel-perfect display: a window of 1280 x 720 (resizable) shows a virtual scene of 480 x 270 scaled by a whole
 * factor (INTEGER), the world in tiles of 16 pixels (16 pixels per unit). A slime and the camera move slowly, below
 * the pixel: the camera is rounded to the virtual pixel. The cursor is shown in units; the debug rectangle around the
 * slime is drawn at the resolution of the window. In that window: M fit / integer, P rounding auto / off, B color of
 * the borders; Z Q S D, right drag and wheel move the camera. ESC (here) goes back to the menu.
 */
public class PixelPerfect2D extends Scene {
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;
    static final float PIXELS_PER_UNIT = 16;

    private Text help;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"anim", "map-assets"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("In the window of the game: M fit / integer",
                        "P rounding auto / off",
                        "B border color");

        setClearColor(0.1f, 0.12f, 0.16f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(28).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20))
                .setText("Pixel perfect: see the window \"Pixel perfect\" (480 x 270, 16 pixels per unit)\n"
                        + "In it: M fit / integer   P rounding auto / off   B borders   ZQSD, right drag, wheel: camera\n"
                        + "Resize it, or make it fullscreen (command window mode borderless <window>)\n"
                        + "ESC: menu");

        openWindow(new WindowConfig("Pixel perfect")
                .setDisplay(new DisplaySettings().setResizable(true))
                .setSize(1280, 720)
                .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
                .setScaleMode(EScaleMode.INTEGER), new PixelView());
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[]{});
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        help.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        help.unload();
    }

    // The window of 480 x 270 virtual pixels, in tiles of 16
    static final class PixelView extends WindowView {
        private static final int MAP_WIDTH = 40, MAP_HEIGHT = 24;
        // Units per second: less than a virtual pixel per frame
        private static final float SLIME_SPEED = 0.4f, CAMERA_SPEED = 0.25f;
        private static final Color4f[] BORDERS = {
                new Color4f(0f, 0f, 0f, 1f), new Color4f(0.12f, 0.16f, 0.3f, 1f), new Color4f(0.5f, 0.1f, 0.4f, 1f)
        };

        private TileMap map;
        private LayersTileMapRenderer mapRenderer;
        private Animation2DRenderer slime;
        private final Vector2f slimePosition = new Vector2f(4, 8);
        private FreeCamera2DComponent freeCamera;
        private Text info;
        private int border;

        @Override
        protected void launch(String[] args) {
            setClearColor(0.25f, 0.5f, 0.75f);
            camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
            freeCamera = DemoCamera.free(this);

            map = new TileMap(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "pixelPerfectMap", "none");
            map.addTileset(engine().resources().getResource(TileSet.class, "waveCollapseTest"), 0);
            TileLayer layer = new TileLayer(new Vector2i(MAP_WIDTH, MAP_HEIGHT));
            for (int y = 0; y < MAP_HEIGHT; ++y) {
                for (int x = 0; x < MAP_WIDTH; ++x) {
                    boolean edge = x == 0 || y == 0 || x == MAP_WIDTH - 1 || y == MAP_HEIGHT - 1;
                    layer.setTileType(x, y, edge ? 5 : ((x / 2 + y / 2) % 2 == 0 ? 0 : 1));
                }
            }
            map.setInformation(new Vector2i(MAP_WIDTH, MAP_HEIGHT), new TileLayer[]{layer}, null, null);
            map.setPreloaded();
            engine().resources().addPreLoadedResource(map);
            mapRenderer = new LayersTileMapRenderer("texture2D", false);
            mapRenderer.setTileMap(map);

            Animator animator = new Animator(engine().resources().getResource(AnimationSetData.class, "slime"));
            slime = new Animation2DRenderer("texture2D");
            slime.setMainTextureChannel("slime");
            slime.init(animator);
            slime.setPosition(slimePosition);

            info = new Text();
            info.setReferenceCamera(screenCamera2D());
            info.setFontSize(10).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                    .setColor(ColorList.White()).setPosition(new Vector2f(4, 4));
        }

        @Override
        public void update() {
            super.update();
            WindowContext window = window();
            KeyboardManager keyboard = window.getKeyboardManager();
            Camera2D camera = camera2D();

            if (keyboard.keyPressed(GLFW_KEY_M))
                window.setScaleMode(window.getWindow().getInfo().getScaleMode() == EScaleMode.INTEGER
                        ? EScaleMode.FIT : EScaleMode.INTEGER);
            if (keyboard.keyPressed(GLFW_KEY_P))
                camera.setPixelSnap(camera.getPixelSnap() == EPixelSnap.AUTO ? EPixelSnap.OFF : EPixelSnap.AUTO);
            if (keyboard.keyPressed(GLFW_KEY_B)) {
                border = (border + 1) % BORDERS.length;
                window.setBorderColor(BORDERS[border]);
            }

            // Below the pixel at each tick: the drawing is rounded, the position is not
            float delta = GameTime.DeltaTime();
            slimePosition.x += SLIME_SPEED * delta;
            if (slimePosition.x > MAP_WIDTH - 4)
                slimePosition.x = 2;
            slime.setPosition(slimePosition);
            slime.update();
            // Until the player moves the camera
            if (!freeCamera.isInteracting())
                camera.moveX(CAMERA_SPEED * delta);
            mapRenderer.update();

            // The frame of the slime (28 x 30 pixels, its origin at the bottom center), in units
            float width = 28 / PIXELS_PER_UNIT, height = 30 / PIXELS_PER_UNIT;
            debugDraw().rect(EDebugSpace.WORLD, slimePosition.x - width / 2, slimePosition.y - height, width, height,
                    ColorList.Red(), 1, DebugLifetimes.oneFrame());

            MouseManager mouse = window.getMouseManager();
            Vector2f world = camera.transformPosition(new Vector2f(mouse.posX(), mouse.posY()));
            info.setText(String.format(Locale.ROOT, "%s x%.2f  snap %s  cursor %.2f, %.2f units%s",
                    window.getWindow().getInfo().getScaleMode().name().toLowerCase(Locale.ROOT),
                    window.getWindow().getInfo().getScaleFactor(),
                    camera.getPixelSnap().name().toLowerCase(Locale.ROOT) + (camera.isPixelSnapped() ? " (on)" : " (off)"),
                    world.x, world.y, mouse.isInView() ? "" : " (borders)"));
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            mapRenderer.display();
            slime.display();
            info.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            mapRenderer.unload();
            slime.unload();
            info.unload();
            engine().resources().deleteResource(map);
        }
    }
}
