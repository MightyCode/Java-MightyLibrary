package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRouteMover;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.DebugInfoCamera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.scenes.physicscrates.CratesCamera;
import io.github.mightycode.mightylibdemo.scenes.physicscrates.CratesInput;
import io.github.mightycode.mightylibdemo.scenes.physicscrates.CratesLevel;
import io.github.mightycode.mightylibdemo.scenes.physicscrates.CratesScript;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_V;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;

/**
 * The acceptance of the basic 2D physics, the display at the pixel and the follow camera, in a window of 480 x 270
 * virtual pixels scaled by a whole factor (INTEGER), the world in tiles of 16 pixels (16 pixels per unit). At the
 * start, a script replays the scenario checked by CratesLevelTest (stacks carried by platforms, a stack pushed, the
 * top crate pushed alone from a step, a one-way platform, a knockback, a crate carried, a press that crushes); R
 * replays it, a key of the player takes the hand: the level is then a sandbox. The display at the pixel is set in
 * that window: M the scale mode (integer / fit), N the rounding of the camera (auto / off), B the color of the
 * borders; the cursor is shown in units. The camera of that window is registered in its view as {@code follow}
 * (command {@code camera follow} once {@code window "Physics crates"} targets it).
 */
public class PhysicsCrates2D extends Scene {
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;

    private Text caption;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);
        String move = demoHelp.key(GLFW_KEY_W) + " " + demoHelp.key(GLFW_KEY_A) + " " + demoHelp.key(GLFW_KEY_S) + " "
                + demoHelp.key(GLFW_KEY_D);
        demoHelp.keys(demoHelp.key(GLFW_KEY_R) + " replays the scenario, a key of the player takes the hand: "
                                + "then a sandbox",
                        "In the window of the game: the arrows or " + move + " run and jump, "
                                + demoHelp.key(GLFW_KEY_SPACE) + " jumps, Down drops through",
                        demoHelp.key(GLFW_KEY_E) + " picks up and drops, " + demoHelp.key(GLFW_KEY_K)
                                + " knockback, " + demoHelp.key(GLFW_KEY_F) + " grabs the grating",
                        "Click a solid tile, right click a one-way tile, Shift to empty",
                        demoHelp.key(GLFW_KEY_C) + " and " + demoHelp.key(GLFW_KEY_P)
                                + " add a crate and a platform at the mouse",
                        "Tab changes the target of the camera (the last: the room of routes), "
                                + demoHelp.key(GLFW_KEY_X) + " shakes it",
                        demoHelp.key(GLFW_KEY_L) + " starts again the platform of the route done once",
                        demoHelp.key(GLFW_KEY_M) + " integer / fit scale, " + demoHelp.key(GLFW_KEY_N)
                                + " rounding of the camera auto / off, " + demoHelp.key(GLFW_KEY_B) + " border color",
                        demoHelp.key(GLFW_KEY_H) + " scrolls by virtual pixels or by pixels of the window "
                                + "(the surface of the scene as fine as the window, in integer scale)",
                        demoHelp.key(GLFW_KEY_G) + " draws the follow and the physics",
                        demoHelp.key(GLFW_KEY_V) + " a query box of 3 x 2 units at the mouse: bodies found lit, "
                                + "outline green when free in the grid, red otherwise")
                .commands("physics",
                        "physics query 2 2 3 2",
                        "window \"Physics crates\"",
                        "camera follow",
                        "window scale fit",
                        "window surface window",
                        "tweak list demo:crates",
                        "tweak list follow_camera");

        setClearColor(0.1f, 0.12f, 0.16f);
        caption = new Text();
        caption.setReferenceCamera(screenCamera2D());
        caption.setFontSize(24).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20))
                .setText("Physics crates: see the window \"Physics crates\" (480 x 270, 16 pixels per unit)\n"
                        + "Resize it, or make it fullscreen (command window mode borderless <window>)");

        openWindow(new WindowConfig("Physics crates")
                .setDisplay(new DisplaySettings().setResizable(true))
                .setSize(1440, 810)
                .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
                .setScaleMode(EScaleMode.INTEGER), new CratesView(this));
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
        if (caption != null)
            caption.unload();
    }

    // The window of 480 x 270 virtual pixels: the level, its camera that follows a target
    static final class CratesView extends WindowView {
        private static final int PPU = CratesLevel.PIXELS_PER_UNIT;

        private static final Color4f SOLID = new Color4f(0.35f, 0.35f, 0.42f, 1f);
        private static final Color4f ONE_WAY = new Color4f(0.85f, 0.7f, 0.3f, 1f);
        private static final Color4f PLAYER = new Color4f(0.25f, 0.65f, 1f, 1f);
        private static final Color4f STONE = new Color4f(0.75f, 0.45f, 0.9f, 1f);
        private static final Color4f CRATE = new Color4f(0.65f, 0.42f, 0.2f, 1f);
        private static final Color4f PLATFORM = new Color4f(0.3f, 0.75f, 0.45f, 1f);
        private static final Color4f GRATING = new Color4f(0.6f, 0.8f, 0.85f, 0.35f);
        private static final Color4f TARGET = new Color4f(1f, 0.9f, 0.3f, 1f);
        private static final Color4f CURSOR = new Color4f(1f, 1f, 1f, 0.25f);
        private static final Color4f FOUND = new Color4f(1f, 1f, 1f, 0.45f);
        private static final Color4f FREE = new Color4f(0.3f, 1f, 0.4f, 1f);
        private static final Color4f BLOCKED = new Color4f(1f, 0.3f, 0.3f, 1f);
        private static final Color4f ROUTE = new Color4f(0.5f, 0.85f, 1f, 0.6f);
        // The routes are drawn as dots of one pixel, this far apart, in units
        private static final float ROUTE_DOT_SPACING = 0.25f;
        // The query box (V), in units, centered on the mouse
        private static final float QUERY_WIDTH = 3;
        private static final float QUERY_HEIGHT = 2;

        private static final Color4f[] BORDERS = {
                new Color4f(0f, 0f, 0f, 1f), new Color4f(0.12f, 0.16f, 0.3f, 1f), new Color4f(0.5f, 0.1f, 0.4f, 1f)
        };

        private final PhysicsCrates2D scene;
        private final CratesScript script = CratesLevel.script();
        private final CratesInput input = new CratesInput();
        private final Vector2f mouse = new Vector2f();
        private final Vector2f followed = new Vector2f();

        private CratesLevel level;
        private CratesCamera crateCamera;
        private boolean replaying;

        private final Random shakeRandom = new Random(1);
        private DebugInfoCamera2D info;
        private boolean drawing;
        // V: the query box under the mouse, the bodies it finds and whether it is free in the grid
        private boolean querying;
        private final List<ArcadeBody> queried = new ArrayList<>();
        private boolean queryFits;
        private final Vector2f drawPosition = new Vector2f();

        private RectangleRenderer rectangle;
        private Text status;
        private String statusShown = "";
        private int border;

        CratesView(PhysicsCrates2D scene) {
            this.scene = scene;
        }

        @Override
        protected void launch(String[] args) {
            setClearColor(0.08f, 0.08f, 0.1f);
            window().getMouseManager().setCursor(true);
            // Not DemoCamera.free: the camera follows its target, the player uses the arrows
            Camera2D camera = camera2D();
            camera.setPixelsPerUnit(PPU);
            // Its main camera, renamed: the command camera sees it in this window
            registerCamera(camera, "follow");

            level = new CratesLevel("PhysicsCrates", GameTime.FixedDeltaTime());
            crateCamera = new CratesCamera(level, camera);
            // The follow component (an updatable) follows in postUpdate, after the tick of the level
            addUpdatable(crateCamera.follow());
            replaying = true;

            info = new DebugInfoCamera2D(screenCamera2D()).init(camera, new Vector2f(4, 16))
                    .addInfo("position").addInfo("pixelsnap").addInfo("follow").setPrecision(2);
            info.text().setFontSize(8).setColor(ColorList.White());

            rectangle = new RectangleRenderer("colorShape2D");
            status = new Text();
            status.setReferenceCamera(screenCamera2D());
            status.setFontSize(10).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                    .setColor(ColorList.White()).setPosition(new Vector2f(4, 4));
            showStatus();
        }

        // A new level, the script replayed from its start
        private void replay() {
            level.unload();
            level = new CratesLevel("PhysicsCrates", GameTime.FixedDeltaTime());
            level.world().setDebugDrawEnabled(drawing);
            crateCamera.setLevel(level);
            replaying = true;
        }

        private void showStatus() {
            String text;
            if (replaying) {
                int phase = script.phaseIndex(level.world().stepCount());
                text = "Replay " + (phase + 1) + "/" + script.phaseCount() + ": " + script.phaseName(phase)
                        + "   (arrows: take the hand)";
            } else {
                text = "Sandbox   " + window().getKeyboardManager().keyLabel(GLFW_KEY_R) + ": replay";
            }
            text += "\nTarget: " + crateCamera.targetName() + " (Tab)\n" + displayLine();
            // Written again only when it changes
            if (!text.equals(statusShown)) {
                statusShown = text;
                status.setText(text);
            }
        }

        // The display at the pixel: scale mode and factor, surface and its pixels per virtual pixel, rounding of the
        // camera and its step, cursor in units or in the borders
        private String displayLine() {
            WindowInfo info = window().getWindow().getInfo();
            Camera2D camera = camera2D();
            MouseManager mouseManager = window().getMouseManager();
            String step = camera.isPixelSnapped()
                    ? String.format(Locale.ROOT, "1/%.0f unit", camera.getSurfacePixelsPerUnitX()) : "off";
            return String.format(Locale.ROOT, "%s x%.2f   surface %s x%d   snap %s (%s)\ncursor %.2f, %.2f units%s",
                    info.getScaleMode().name().toLowerCase(Locale.ROOT), info.getScaleFactor(),
                    info.getSurfaceResolution().name().toLowerCase(Locale.ROOT), info.getSurfaceScale(),
                    camera.getPixelSnap().name().toLowerCase(Locale.ROOT), step,
                    mouse.x, mouse.y, mouseManager.isInView() ? "" : " (borders)");
        }

        // M, H, N and B: the scale mode of the window, its surface, the rounding of its camera, the color of its borders
        private void setDisplay(KeyboardManager keyboard) {
            WindowContext window = window();
            if (keyboard.keyPressed(GLFW_KEY_M))
                window.setScaleMode(window.getWindow().getInfo().getScaleMode() == EScaleMode.INTEGER
                        ? EScaleMode.FIT : EScaleMode.INTEGER);
            if (keyboard.keyPressed(GLFW_KEY_H))
                window.setSurfaceResolution(
                        window.getWindow().getInfo().getSurfaceResolution() == ESurfaceResolution.VIRTUAL
                                ? ESurfaceResolution.WINDOW : ESurfaceResolution.VIRTUAL);
            Camera2D camera = camera2D();
            if (keyboard.keyPressed(GLFW_KEY_N))
                camera.setPixelSnap(camera.getPixelSnap() == EPixelSnap.AUTO ? EPixelSnap.OFF : EPixelSnap.AUTO);
            if (keyboard.keyPressed(GLFW_KEY_B)) {
                border = (border + 1) % BORDERS.length;
                window.setBorderColor(BORDERS[border]);
            }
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
                replay();
            if (keyboard.keyPressed(GLFW_KEY_TAB))
                crateCamera.nextTarget();
            if (keyboard.keyPressed(GLFW_KEY_X))
                crateCamera.follow().shake().shake(shake());
            if (keyboard.keyPressed(GLFW_KEY_L))
                level.relaunchOnce();
            setDisplay(keyboard);
            if (keyboard.keyPressed(GLFW_KEY_G)) {
                drawing = !drawing;
                crateCamera.follow().setDebugDrawEnabled(drawing);
                level.world().setDebugDrawEnabled(drawing);
            }
            if (keyboard.keyPressed(GLFW_KEY_V))
                querying = !querying;

            // The keys of the player, then the script while it replays and no key is used
            readPlayer(inputs, keyboard);
            boolean edited = editRoom(inputs, keyboard);
            if (input.any() || edited)
                replaying = false;
            // One tick of the level per step the clock of its world grants: none in a pause of the game, one tick
            // out of two at half speed, two per tick at double speed: a key pressed counts at the next step only
            int steps = level.world().stepsDue();
            for (int i = 0; i < steps; ++i) {
                if (replaying && !script.write(level.world().stepCount(), input))
                    replaying = false;
                level.tick(input);
                input.releasePresses();
            }
            // A key of the pause is not played when the game goes on
            if (level.world().clock().isPaused())
                input.releasePresses();
            crateCamera.update();
            query();
            showStatus();
        }

        // The bodies of the query box under the mouse, after the ticks: those of the level drawn
        private void query() {
            queried.clear();
            if (!querying)
                return;
            float x = mouse.x - QUERY_WIDTH / 2;
            float y = mouse.y - QUERY_HEIGHT / 2;
            queryFits = level.world().fits(x, y, QUERY_WIDTH, QUERY_HEIGHT);
            level.world().bodiesIn(x, y, QUERY_WIDTH, QUERY_HEIGHT, CollisionCategories.ALL_BITS, null, queried);
        }

        private void readPlayer(IInputManager inputs, KeyboardManager keyboard) {
            input.setLeft(inputs.getState(ActionId.MOVE_LEFT_2D))
                    .setRight(inputs.getState(ActionId.MOVE_RIGHT_2D))
                    .setUp(inputs.getState(ActionId.MOVE_UP_2D))
                    .setDown(inputs.getState(ActionId.MOVE_DOWN_2D))
                    .setJump(inputs.inputPressed(ActionId.MOVE_UP_2D) || keyboard.keyPressed(GLFW_KEY_SPACE))
                    .setDropThrough(inputs.inputPressed(ActionId.MOVE_DOWN_2D))
                    .setCarry(keyboard.keyPressed(GLFW_KEY_E))
                    .setKnockback(keyboard.keyPressed(GLFW_KEY_K))
                    .setGrab(keyboard.keyPressed(GLFW_KEY_F));
        }

        // The mouse edits the room; true when something changed
        private boolean editRoom(IInputManager inputs, KeyboardManager keyboard) {
            mouse.set(camera2D().transformPosition(window().getMouseManager().pos()));
            int column = (int) Math.floor(mouse.x);
            int row = (int) Math.floor(mouse.y);
            if (!level.isEditable(column, row))
                return false;

            boolean edited = false;
            if (keyboard.keyPressed(GLFW_KEY_C)) {
                level.addCrate(column, row);
                edited = true;
            }
            if (keyboard.keyPressed(GLFW_KEY_P)) {
                level.addPlatform(column, row);
                edited = true;
            }

            boolean shift = inputs.getState(ActionId.SHIFT);
            if (inputs.getState(ActionId.LEFT_CLICK)) {
                level.setCell(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.SOLID);
                edited = true;
            } else if (inputs.getState(ActionId.RIGHT_CLICK)) {
                level.setCell(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.ONE_WAY);
                edited = true;
            }
            return edited;
        }

        // From a quarter of a unit to nothing in half a second
        private Shaking2D shake() {
            Vector2fTweening decay = new Vector2fTweening();
            decay.setTweeningOption(ETweeningOption.Direct)
                    .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                    .initTwoValue(0.5f, new Vector2f(0.25f, 0.25f), new Vector2f(0, 0));
            return new Shaking2D(decay, shakeRandom);
        }

        @Override
        public void postUpdate() {
            // The camera follows here, after the tick of the level
            super.postUpdate();
            if (drawing)
                info.postUpdate();
        }

        // In units: the size in pixels of the game
        private void draw(float x, float y, float width, float height, Color4f color) {
            rectangle.setColorMode(color);
            rectangle.setPosition(drawPosition.set(x, y));
            rectangle.setSizePix(width * PPU, height * PPU);
            rectangle.display();
        }

        // A body at its pixel position (the remainder below one pixel is not drawn)
        private void draw(ArcadeBody body, Color4f color) {
            draw((float) body.pixelX() / PPU, (float) body.pixelY() / PPU, body.width(), body.height(), color);
        }

        private Color4f colorOf(ArcadeBody body) {
            if (body == level.player())
                return PLAYER;
            if (body == level.stone())
                return STONE;
            if (body.role() == EArcadeRole.KINEMATIC)
                return body.categories() != 0 ? PLATFORM : GRATING;
            return CRATE;
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            // Drawn at each frame: the boxes stay on what is drawn between two ticks
            level.world().debugDraw(debugDraw());
            crateCamera.follow().debugDraw(debugDraw());

            // The tiles in the view only
            Camera2D camera = camera2D();
            int firstColumn = Math.max(0, (int) Math.floor(camera.getCamPosRef().x) - 1);
            int firstRow = Math.max(0, (int) Math.floor(camera.getCamPosRef().y) - 1);
            int lastColumn = Math.min(CratesLevel.COLUMNS - 1, firstColumn + (int) camera.getViewWidth() + 2);
            int lastRow = Math.min(CratesLevel.ROWS - 1, firstRow + (int) camera.getViewHeight() + 2);
            for (int row = firstRow; row <= lastRow; ++row) {
                for (int column = firstColumn; column <= lastColumn; ++column) {
                    EArcadeCell kind = level.grid().cell(column, row);
                    if (kind == EArcadeCell.SOLID)
                        draw(column, row, 1, 1, SOLID);
                    else if (kind == EArcadeCell.ONE_WAY)
                        draw(column, row, 1, 0.25f, ONE_WAY);
                }
            }
            if (!replaying)
                draw((float) Math.floor(mouse.x), (float) Math.floor(mouse.y), 1, 1, CURSOR);
            List<ArcadeRouteMover> routes = level.routes();
            for (int i = 0; i < routes.size(); ++i)
                drawRoute(routes.get(i).follower().route());

            // The point followed, to color its body
            crateCamera.follow().getAim(followed);
            List<ArcadeBody> bodies = level.world().bodies();
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody body = bodies.get(i);
                if (body != level.player())
                    draw(body, isFollowed(body) ? TARGET : colorOf(body));
            }
            draw(level.player(), PLAYER);
            ArcadeBody carried = level.carried();
            if (carried != null)
                draw(carried, isFollowed(carried) ? TARGET : colorOf(carried));
            if (querying)
                drawQuery();

            status.display();
            if (drawing)
                info.display();

            setAndDisplayRealScene();
        }

        // The bodies found lit, the outline of the box (one pixel wide) green when it fits, red otherwise
        private void drawQuery() {
            for (int i = 0; i < queried.size(); ++i)
                draw(queried.get(i), FOUND);
            float x = mouse.x - QUERY_WIDTH / 2;
            float y = mouse.y - QUERY_HEIGHT / 2;
            float line = 1f / PPU;
            Color4f color = queryFits ? FREE : BLOCKED;
            draw(x, y, QUERY_WIDTH, line, color);
            draw(x, y + QUERY_HEIGHT - line, QUERY_WIDTH, line, color);
            draw(x, y, line, QUERY_HEIGHT, color);
            draw(x + QUERY_WIDTH - line, y, line, QUERY_HEIGHT, color);
        }

        // The polyline followed, as dots along it (the fine cut of a smooth route)
        private void drawRoute(Route route) {
            float dot = 1f / PPU;
            float left = 0;
            for (int i = 1; i < route.vertexCount(); ++i) {
                float x = route.vertexX(i - 1);
                float y = route.vertexY(i - 1);
                float dx = route.vertexX(i) - x;
                float dy = route.vertexY(i) - y;
                float length = (float) Math.hypot(dx, dy);
                int dots = left < length ? (int) Math.ceil((length - left) / ROUTE_DOT_SPACING) : 0;
                for (int k = 0; k < dots; ++k) {
                    float at = left + k * ROUTE_DOT_SPACING;
                    draw(x + dx * at / length - dot / 2, y + dy * at / length - dot / 2, dot, dot, ROUTE);
                }
                left += dots * ROUTE_DOT_SPACING - length;
            }
        }

        // The body under the point aimed by the camera (its center, a unit above)
        private boolean isFollowed(ArcadeBody body) {
            float x = followed.x;
            float y = followed.y - CratesCamera.OFFSET_Y;
            return body != level.player() && x > body.x() && x < body.x() + body.width()
                    && y > body.y() && y < body.y() + body.height();
        }

        @Override
        public void unload() {
            // The follow component (an updatable) is unloaded by super.unload()
            super.unload();
            if (level != null)
                level.unload();
            if (rectangle == null)
                return;
            rectangle.unload();
            status.unload();
            info.unload();
        }
    }
}
