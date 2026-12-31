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
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapWorldPreloader;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.transition.ScreenFade2D;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoSaves;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesCamera;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesInput;
import io.github.mightycode.mightylibdemo.scenes.entities.EntitiesLevel;
import io.github.mightycode.mightylibdemo.scenes.entities.EntityKind;
import io.github.mightycode.mightylibdemo.scenes.entities.FrontCover;
import org.joml.Vector2f;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * The entities of the engine (EntityWorld) in rooms made with Tiled, in a window of 480 x 270 virtual pixels scaled by
 * a whole factor, tiles of 16 pixels (16 pixels per unit): a lever opens a door, a pressure plate (a box on it) opens a
 * gate through the bus of signals, a box is carried above the head (attached to the player), a walker is made again at
 * each entry, a gem taken is not made again, the exits lead to the next room and back; the rooms are drawn by slices:
 * in A and B a sky (an image layer, repeated) and hills (tinted tiles) in parallax, a wall in front of the player that
 * fades when the player is behind it, in C crates (a Tiled template) on half tiles and quarters, the grass of the
 * layer Front over them and the player.
 * What the rooms remember and the gems are in the save of the player, slot java-platformer (saves show). The sample
 * game in Java, next to LuaPlatformer2D in Lua. The camera of that window is registered in its view as {@code follow}. Everything that moves
 * is drawn between two ticks (the bodies, the entities, the camera); a slow motion at 0.25 and the switch of the
 * interpolation compare it with the state of the tick. The rooms are placed in a world of Tiled
 * (tiled/entitiesWorld.world): only the current room and its neighbours are loaded (a MapWorldPreloader), and an exit
 * fades the screen to black, changes the room once it is covered and its map loaded, then fades back.
 */
public class JavaPlatformer2D extends Scene {
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;
    static final String WORLD = "entitiesWorld";
    static final String SLOT = "java-platformer";
    private static final float FADE_SECONDS = 0.25f;
    // Holds the room an exit leads to during the fade: it may not be a neighbour of the current one in the world
    static final String NEXT_ROOM_OWNER = "JavaPlatformer2D/next";

    private Text caption;
    // The rooms of the world held from init (the first one before the launch), released by release
    private MapWorldPreloader rooms;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"entities"};
    }

    private DemoHelp demoHelp;

    @Override
    public void init(String[] args) {
        // The first room is wanted now: the loading waits for it, its neighbours come after
        rooms = new MapWorldPreloader(resources(), WORLD, "JavaPlatformer2D");
        rooms.setCurrent(EntitiesLevel.FIRST_ROOM);
    }

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("In the window of the game: the arrows or " + demoHelp.key(GLFW_KEY_W) + " "
                                + demoHelp.key(GLFW_KEY_A) + " " + demoHelp.key(GLFW_KEY_D) + " run and jump, "
                                + demoHelp.key(GLFW_KEY_SPACE) + " jumps",
                        demoHelp.key(GLFW_KEY_E) + " pulls a lever or picks up and drops a box",
                        "A box on the plate opens the gate; the exits at the right and the left lead to the "
                                + "next room and back (A, B, C), through a fade; the next room is already loaded",
                        demoHelp.key(GLFW_KEY_R) + " makes the room new again, " + demoHelp.key(GLFW_KEY_T)
                                + " reads its map again (edited in Tiled): the room as it was, on the new map",
                        demoHelp.key(GLFW_KEY_G) + " draws the entities, the bodies and the camera",
                        demoHelp.key(GLFW_KEY_L) + " slow motion (0.25) or back, " + demoHelp.key(GLFW_KEY_I)
                                + " draws between two ticks or not (the tweak mightylib:render.interpolation)",
                        demoHelp.key(GLFW_KEY_H) + " scrolls by virtual pixels or by pixels of the window "
                                + "(the surface of the scene as fine as the window)")
                .commands("window \"Java platformer\"",
                        "window surface window",
                        "tweak set mightylib:render.interpolation false",
                        "time scale 0.25",
                        "camera follow",
                        "entities list",
                        "entities info",
                        "entities state",
                        "entities signal",
                        "entities draw",
                        "map info entitiesRoomA",
                        "map world " + WORLD + " entitiesRoomA",
                        "resources TileMap entitiesRoomC",
                        "reload TileMap entitiesRoomC");

        setClearColor(0.1f, 0.12f, 0.16f);
        caption = new Text();
        caption.setReferenceCamera(screenCamera2D());
        caption.setFontSize(24).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20))
                .setText("Java platformer: see the window \"Java platformer\" (480 x 270, 16 pixels per unit)");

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
        caption.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        // The slow motion is the time of the game of the engine: back to its speed for the next scene
        engine().time().game().setScale(1f);
        if (caption != null)
            caption.unload();
        // A change of room left during its fade
        resources().releaseAll(NEXT_ROOM_OWNER);
    }

    @Override
    public void release() {
        if (rooms != null)
            rooms.close();
    }

    // The window of 480 x 270 virtual pixels: the room, its entities, the camera that follows the player
    static final class EntitiesView extends WindowView {
        private static final int PPU = EntitiesLevel.PIXELS_PER_UNIT;

        private final JavaPlatformer2D scene;
        private final EntitiesInput input = new EntitiesInput();
        private final ScreenFade2D fade = new ScreenFade2D();
        // The change of room the fade waits for: run once the screen is covered and the room loaded
        private Runnable pendingEnter;
        private String pendingRoom;
        private final Vector2f position = new Vector2f();

        private EntitiesLevel level;
        private EntitiesCamera camera;
        private SlicedTileMapRenderer slices;
        private final FrontCover cover = new FrontCover();
        private RectangleRenderer rectangle;
        private Text status;
        private String statusShown = "";
        private TileMapInstance shownTiles;
        private boolean drawing;
        // A jump pressed during a tick without step (slow motion) waits for the next step
        private boolean jumpWaiting;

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
                    name -> scene.resources().getResource(TileMap.class, name),
                    DemoSaves.play(scene.engine().saves(), SLOT), () -> DemoSaves.write(scene.engine().saves()));
            level.setPainter(this::paint);
            fade.holdWhile(() -> pendingEnter != null);
            level.setTransition((room, enter) -> {
                pendingRoom = room;
                pendingEnter = enter;
                scene.resources().reference(TileMap.class, room, NEXT_ROOM_OWNER);
                fade.play(FADE_SECONDS, FADE_SECONDS, null);
            });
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
            if (keyboard.keyPressed(GLFW_KEY_L)) {
                float scale = scene.engine().time().game().scale();
                scene.engine().time().game().setScale(scale < 1f ? 1f : 0.25f);
            }
            if (keyboard.keyPressed(GLFW_KEY_I)) {
                Tweak<?> interpolation = Tweaks.find("mightylib:render.interpolation");
                if (interpolation instanceof BoolTweak)
                    ((BoolTweak) interpolation).set(!((BoolTweak) interpolation).get());
            }
            WindowInfo info = window().getWindow().getInfo();
            if (keyboard.keyPressed(GLFW_KEY_H))
                window().setSurfaceResolution(info.getSurfaceResolution() == ESurfaceResolution.VIRTUAL
                        ? ESurfaceResolution.WINDOW : ESurfaceResolution.VIRTUAL);

            jumpWaiting |= inputs.inputPressed(ActionId.MOVE_UP_2D) || keyboard.keyPressed(GLFW_KEY_SPACE);
            input.clear()
                    .setLeft(inputs.getState(ActionId.MOVE_LEFT_2D))
                    .setRight(inputs.getState(ActionId.MOVE_RIGHT_2D))
                    .setJump(jumpWaiting)
                    .setInteract(keyboard.getKeyState(GLFW_KEY_E));
            // The steps the time of the game grants: one per tick, one out of four in slow motion; none while a
            // change of room plays (the room stands still under the fade)
            int steps = level.physics().stepsDue();
            for (int i = 0; i < steps && !level.isChangingRoom(); ++i) {
                level.tick(input);
                input.setJump(false);
                jumpWaiting = false;
            }
            changeRoom();
            camera.update();

            String text = level.room() + "   gems: " + level.gems() + "\nsurface "
                    + info.getSurfaceResolution().name().toLowerCase(Locale.ROOT) + " x" + info.getSurfaceScale();
            if (!text.equals(statusShown)) {
                statusShown = text;
                status.setText(text);
            }
        }

        // The fade in real time; the room changes once the screen is covered and its map loaded (held from the
        // exit, preloaded or not), then the preloader follows the room the level is in
        private void changeRoom() {
            fade.update();
            String entered = null;
            if (pendingEnter != null && fade.state() == ScreenFade2D.EState.COVERED
                    && scene.rooms.isReady(pendingRoom)) {
                Runnable enter = pendingEnter;
                entered = pendingRoom;
                pendingEnter = null;
                pendingRoom = null;
                // The camera follows the new room in camera.update (bounds, snapped to the player)
                enter.run();
            }
            if (!level.room().equals(scene.rooms.current()))
                scene.rooms.setCurrent(level.room());
            // Held by the preloader now
            if (entered != null)
                scene.resources().release(TileMap.class, entered, NEXT_ROOM_OWNER);
            scene.rooms.update();
        }

        @Override
        public void postUpdate() {
            // The camera follows here, after the tick of the level
            super.postUpdate();
            if (shownTiles != level.tiles()) {
                shownTiles = level.tiles();
                slices.setTileMap(shownTiles);
            }
            slices.update();
            cover.update(shownTiles, level.player(), slices, GameTime.DeltaTime());
        }

        // In the units of the world; the sizes of the shapes in pixels
        private void paint(Entity entity, EntityKind kind) {
            rectangle.setColorMode(kind.color());
            // Where the frame shows it, between two ticks, on the pixels of the view
            rectangle.setPosition(camera2D().snapToPixel(entity.drawPosition(position)));
            rectangle.setSizePix(entity.width() * PPU, entity.height() * PPU);
            rectangle.display();
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            // Drawn at each frame: the boxes stay on what is drawn between two ticks
            level.world().debugDraw(debugDraw());
            level.physics().debugDraw(debugDraw());
            camera.follow().debugDraw(debugDraw());
            level.world().draw(slices);
            status.display();
            fade.draw();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            // The follow component (an updatable) is unloaded by super.unload()
            super.unload();
            if (level != null) {
                DemoSaves.write(scene.engine().saves());
                scene.engine().saves().close();
                level.unload();
            }
            if (slices == null)
                return;
            slices.unload();
            rectangle.unload();
            status.unload();
            fade.release();
        }
    }
}
