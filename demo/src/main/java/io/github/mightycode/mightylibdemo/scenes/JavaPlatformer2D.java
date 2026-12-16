package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesCamera;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesInput;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesLevel;
import io.github.mightycode.mightylibdemo.scenes.entities.EntityKind;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * The entities of the engine (EntityWorld) in rooms made with Tiled, in a window of 480 x 270 virtual pixels scaled by
 * a whole factor, tiles of 16 pixels (16 pixels per unit): a lever opens a door, a pressure plate (a box on it) opens a
 * gate through the bus of signals, a box is carried above the head (attached to the player), a walker is made again at
 * each entry, a gem taken is not made again, the exits lead to the next room and back; the room C is drawn by slices,
 * its crates (a Tiled template) on half tiles and quarters, the grass of its layer Front over them and the player.
 * What the rooms remember is
 * written in the data of the player (entities.json). The sample game in Java, next to LuaPlatformer2D in Lua. The
 * camera of that window is registered in its view as {@code follow}.
 */
public class JavaPlatformer2D extends Scene {
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;

    private Text help;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"entities"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("In the window of the game: the arrows or " + demoHelp.key(GLFW_KEY_W) + " "
                                + demoHelp.key(GLFW_KEY_A) + " " + demoHelp.key(GLFW_KEY_D) + " run and jump, "
                                + demoHelp.key(GLFW_KEY_SPACE) + " jumps",
                        demoHelp.key(GLFW_KEY_E) + " pulls a lever or picks up and drops a box",
                        "A box on the plate opens the gate; the exits at the right and the left lead to the "
                                + "next room and back (A, B, C)",
                        demoHelp.key(GLFW_KEY_R) + " makes the room new again, " + demoHelp.key(GLFW_KEY_T)
                                + " reads its map again (edited in Tiled): the room as it was, on the new map",
                        demoHelp.key(GLFW_KEY_G) + " draws the entities, the bodies and the camera")
                .commands("window \"Java platformer\"",
                        "camera follow",
                        "entities list",
                        "entities info",
                        "entities state",
                        "entities signal",
                        "entities draw",
                        "map info entitiesRoomC",
                        "reload TileMap entitiesRoomC");

        setClearColor(0.1f, 0.12f, 0.16f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(24).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20))
                .setText("Java platformer: see the window \"Java platformer\" (480 x 270, 16 pixels per unit)\n"
                        + "F1: keys and commands   ESC: menu");

        openWindow(new WindowConfig("Java platformer")
                .setDisplay(new DisplaySettings().setResizable(true))
                .setSize(1440, 810)
                .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
                .setScaleMode(EScaleMode.INTEGER), new EntitiesView(this));
    }

    @Override
    public void update() {
        super.update();
        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            backToMenu();
    }

    void backToMenu() {
        DemoScenes.OpenMenu(sceneManager());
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
        if (help != null)
            help.unload();
    }

    // The window of 480 x 270 virtual pixels: the room, its entities, the camera that follows the player
    static final class EntitiesView extends WindowView {
        private static final int PPU = EntitiesLevel.PIXELS_PER_UNIT;

        private final JavaPlatformer2D scene;
        private final EntitiesInput input = new EntitiesInput();
        private final Vector2f position = new Vector2f();

        private EntitiesLevel level;
        private EntitiesCamera camera;
        private SlicedTileMapRenderer slices;
        private RectangleRenderer rectangle;
        private Text status;
        private String statusShown = "";
        private TileMap shownMap;
        private boolean drawing;

        EntitiesView(JavaPlatformer2D scene) {
            this.scene = scene;
        }

        @Override
        protected void launch(String[] args) {
            setClearColor(0.08f, 0.08f, 0.1f);
            // Not DemoCamera.free: the camera follows the player, who uses the arrows
            Camera2D camera2D = camera2D();
            camera2D.setPixelsPerUnit(PPU);
            // Its main camera, renamed: the command camera sees it in this window
            registerCamera(camera2D, "follow");

            level = new EntitiesLevel("entities", GameTime.FixedDeltaTime(),
                    name -> scene.resources().getResource(TileMap.class, name), scene.engine().playerData());
            level.setPainter(this::paint);
            camera = new EntitiesCamera(level, camera2D);
            // The follow component (an updatable) follows in postUpdate, after the tick of the level
            addUpdatable(camera.follow());

            slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
            rectangle = new RectangleRenderer("colorShape2D");
            status = new Text();
            status.setReferenceCamera(screenCamera2D());
            status.setFontSize(10).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                    .setColor(ColorList.White()).setPosition(new Vector2f(4, 4));
        }

        @Override
        public void update() {
            super.update();
            IInputManager inputs = window().getInputManager();
            KeyboardManager keyboard = window().getKeyboardManager();
            if (inputs.inputPressed(ActionId.ESCAPE)) {
                scene.backToMenu();
                return;
            }
            if (keyboard.keyPressed(GLFW_KEY_R))
                level.resetRoom();
            // The level makes the room again at the tick after the reading (the command reload does the same)
            if (keyboard.keyPressed(GLFW_KEY_T))
                scene.resources().reload(level.map());
            if (keyboard.keyPressed(GLFW_KEY_G)) {
                drawing = !drawing;
                level.world().setDebugDrawEnabled(drawing);
                level.physics().setDebugDrawEnabled(drawing);
                camera.follow().setDebugDrawEnabled(drawing);
            }

            input.clear()
                    .setLeft(inputs.getState(ActionId.MOVE_LEFT_2D))
                    .setRight(inputs.getState(ActionId.MOVE_RIGHT_2D))
                    .setJump(inputs.inputPressed(ActionId.MOVE_UP_2D) || keyboard.keyPressed(GLFW_KEY_SPACE))
                    .setInteract(keyboard.getKeyState(GLFW_KEY_E));
            level.tick(input);
            camera.update();

            String text = level.room() + "   gems: " + level.gems();
            if (!text.equals(statusShown)) {
                statusShown = text;
                status.setText(text);
            }
        }

        @Override
        public void postUpdate() {
            // The camera follows here, after the tick of the level
            super.postUpdate();
            level.world().debugDraw(debugDraw());
            level.physics().debugDraw(debugDraw());
            camera.follow().debugDraw(debugDraw());
            if (shownMap != level.map()) {
                shownMap = level.map();
                slices.setTileMap(shownMap);
            }
            slices.update();
        }

        // In the units of the world; the sizes of the shapes in pixels
        private void paint(Entity entity, EntityKind kind) {
            rectangle.setColorMode(kind.color());
            rectangle.setPosition(position.set(entity.x(), entity.y()));
            rectangle.setSizePix(entity.width() * PPU, entity.height() * PPU);
            rectangle.display();
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            level.world().draw(slices);
            status.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            // The follow component (an updatable) is unloaded by super.unload()
            super.unload();
            if (level != null) {
                level.save();
                level.unload();
            }
            if (slices == null)
                return;
            slices.unload();
            rectangle.unload();
            status.unload();
        }
    }
}
