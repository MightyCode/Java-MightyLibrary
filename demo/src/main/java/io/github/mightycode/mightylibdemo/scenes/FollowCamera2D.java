package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.DebugInfoCamera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.ICameraTarget2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;

/**
 * A camera that follows a target (FollowCamera2DComponent) in a window of 480 x 270 virtual pixels scaled by a whole
 * factor (INTEGER), the world in tiles of 16 pixels (16 pixels per unit): a room larger than the screen, the camera
 * bounded to it, smoothed (0.15 s) with a small dead zone, its gap rounded to the pixel. Targets: a fast player
 * (15 tiles per second), a crate on a platform moving horizontally, one on a platform moving vertically, a crate that
 * falls and bounces. A small room on the right, smaller than the view, keeps the camera on its center. In that window:
 * arrows / WASD move the player, Tab changes the target, X shakes the camera, G draws the follow and the physics.
 * The camera of that window is registered in the scene as {@code follow} (command {@code camera follow}).
 */
public class FollowCamera2D extends Scene {
    static final int VIRTUAL_WIDTH = 480, VIRTUAL_HEIGHT = 270;

    private Text help;
    private FollowView view;

    @Override
    public void launch(String[] args) {
        setClearColor(0.1f, 0.12f, 0.16f);
        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(28).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setPosition(new Vector2f(20, 20))
                .setText("Follow camera: see the window \"Follow camera\" (480 x 270, 16 pixels per unit, integer)\n"
                        + "In it: arrows / WASD run and jump   Tab: next target   X: shake   G: follow and physics drawing\n"
                        + "Commands: camera follow, tweak list follow_camera\n"
                        + "ESC: menu");

        openWindow(new WindowConfig("Follow camera")
                .setDisplay(new DisplaySettings().setResizable(true))
                .setSize(1440, 810)
                .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT)
                .setScaleMode(EScaleMode.INTEGER), view = new FollowView(this));
    }

    // The menu is made here: a scene belongs to the window of the view that creates it, and the window of the
    // follow view closes with this scene
    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE) || view.menuWanted)
            sceneManager().setNewScene(new MenuScene(), new String[]{});
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        help.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (help != null)
            help.unload();
    }

    // The window of 480 x 270 virtual pixels: the world, its camera that follows a target
    static final class FollowView extends WindowView {
        private static final int PIXELS_PER_UNIT = 16;
        private static final int COLUMNS = 98, ROWS = 34;
        // The big room, then the small one on its right (both with their walls), in units
        private static final float[] BIG_ROOM = {0, 0, 80, 34};
        private static final float[] SMALL_ROOM = {80, 22, 98, 34};
        private static final float RUN_SPEED = 15f, JUMP_SPEED = 26f, GRAVITY = 60f;
        // A bounce of the falling crate every this many seconds
        private static final float DROP_PERIOD = 4f;

        private static final Color4f SOLID = new Color4f(0.35f, 0.35f, 0.42f, 1f);
        private static final Color4f ONE_WAY = new Color4f(0.85f, 0.7f, 0.3f, 1f);
        private static final Color4f PLAYER = new Color4f(0.25f, 0.65f, 1f, 1f);
        private static final Color4f CRATE = new Color4f(0.65f, 0.42f, 0.2f, 1f);
        private static final Color4f PLATFORM = new Color4f(0.3f, 0.75f, 0.45f, 1f);
        private static final Color4f TARGET = new Color4f(1f, 0.9f, 0.3f, 1f);

        private final FollowCamera2D scene;

        private ArcadeWorld2D world;
        private ArrayArcadeGrid grid;
        private ArcadeBody player;
        private ArcadeBody falling;
        private final List<ArcadeBody> movers = new ArrayList<>();
        private final List<Vector2f> moverStarts = new ArrayList<>();
        private final List<Vector2f> moverMoves = new ArrayList<>();
        private final List<Float> moverPeriods = new ArrayList<>();

        private final List<ArcadeBody> targets = new ArrayList<>();
        private final List<ICameraTarget2D> targetPoints = new ArrayList<>();
        private int target;
        private boolean inSmallRoom;

        private FollowCamera2DComponent follow;
        private final Random shakeRandom = new Random(1);
        private DebugInfoCamera2D info;
        private boolean drawing;
        // Escape pressed in this window: read by the scene, which makes the menu
        private boolean menuWanted;

        private RectangleRenderer rectangle;
        private Text targetText;

        FollowView(FollowCamera2D scene) {
            this.scene = scene;
        }

        @Override
        protected void launch(String[] args) {
            setClearColor(0.08f, 0.08f, 0.1f);
            // Not DemoCamera.free: the camera follows its target, the player uses the arrows
            Camera2D camera = camera2D();
            camera.setPixelsPerUnit(PIXELS_PER_UNIT);
            scene.registerCamera(camera, "follow");

            grid = new ArrayArcadeGrid(COLUMNS, ROWS, PIXELS_PER_UNIT).setOutside(EArcadeCell.SOLID);
            buildRooms();
            world = new ArcadeWorld2D("FollowCamera2D").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY)
                    .setGrid(grid);

            player = target(world.createActor(4, 30, 0.75f, 1.5f).setName("player"));
            mover(world.createKinematic(10, 28, 3, 0.5f).setName("horizontal"), 14, 0, 6);
            target(crate(11, 27));
            mover(world.createKinematic(34, 31, 3, 0.5f).setName("vertical"), 0, -22, 7);
            target(crate(35, 30));
            falling = target(crate(58, 3).setRestitution(0.6f, 4).setName("falling"));

            follow = new FollowCamera2DComponent(camera).setSmoothing(0.15f).setDeadZone(0.1f, 0.2f)
                    .setOffset(0, -1).setTarget(targetPoints.get(0));
            setRoom(false);
            addUpdatable(follow);

            info = new DebugInfoCamera2D(screenCamera2D()).init(camera, new Vector2f(4, 16))
                    .addInfo("position").addInfo("follow").setPrecision(2);
            info.text().setFontSize(8).setColor(ColorList.White());

            rectangle = new RectangleRenderer("colorShape2D");
            targetText = new Text();
            targetText.setReferenceCamera(screenCamera2D());
            targetText.setFontSize(10).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                    .setColor(ColorList.White()).setPosition(new Vector2f(4, 4));
            showTarget();
        }

        // All solid, then the inside of the two rooms, a door between them, platforms and one-way platforms
        private void buildRooms() {
            grid.clear().fill(0, 0, COLUMNS, ROWS, EArcadeCell.SOLID)
                    .fill(1, 1, 78, 32, EArcadeCell.EMPTY)
                    .fill(81, 23, 16, 10, EArcadeCell.EMPTY)
                    .fill(79, 30, 2, 3, EArcadeCell.EMPTY)
                    .fill(6, 24, 5, 1, EArcadeCell.ONE_WAY)
                    .fill(20, 20, 6, 1, EArcadeCell.ONE_WAY)
                    .fill(26, 26, 4, 1, EArcadeCell.SOLID)
                    .fill(40, 16, 8, 1, EArcadeCell.ONE_WAY)
                    .fill(50, 22, 6, 1, EArcadeCell.SOLID)
                    .fill(62, 12, 6, 1, EArcadeCell.ONE_WAY)
                    .fill(70, 27, 5, 1, EArcadeCell.ONE_WAY)
                    .fill(88, 30, 3, 1, EArcadeCell.SOLID);
        }

        private ArcadeBody crate(float x, float y) {
            return world.createActor(x, y, 1, 1).setPushable(true).setName("crate");
        }

        // A kinematic solid that goes back and forth by an offset, smoothly, in a period
        private void mover(ArcadeBody body, float dx, float dy, float period) {
            movers.add(body);
            moverStarts.add(new Vector2f(body.x(), body.y()));
            moverMoves.add(new Vector2f(dx, dy));
            moverPeriods.add(period);
        }

        // The center of the body at its pixel position (the one drawn), read without allocation
        private ArcadeBody target(ArcadeBody body) {
            targets.add(body);
            targetPoints.add(out -> out.set((float) body.pixelX() / PIXELS_PER_UNIT + body.width() / 2,
                    (float) body.pixelY() / PIXELS_PER_UNIT + body.height() / 2));
            return body;
        }

        // The bounds of the room of the target; a change of room jumps into it
        private void setRoom(boolean small) {
            inSmallRoom = small;
            float[] room = small ? SMALL_ROOM : BIG_ROOM;
            follow.setBounds(room[0], room[1], room[2], room[3]).snapToTarget();
        }

        private void showTarget() {
            targetText.setText("Target: " + targets.get(target).name() + " (Tab)   X: shake   G: drawing");
        }

        @Override
        public void update() {
            super.update();
            IInputManager input = window().getInputManager();
            KeyboardManager keyboard = window().getKeyboardManager();
            // The scene goes back to the menu at its next update
            if (input.inputPressed(ActionId.ESCAPE)) {
                menuWanted = true;
                return;
            }

            if (keyboard.keyPressed(GLFW_KEY_TAB)) {
                target = (target + 1) % targets.size();
                follow.setTarget(targetPoints.get(target));
                showTarget();
            }
            if (keyboard.keyPressed(GLFW_KEY_X))
                follow.setShake(shake());
            if (keyboard.keyPressed(GLFW_KEY_G)) {
                drawing = !drawing;
                follow.setDebugDrawEnabled(drawing);
                world.setDebugDrawEnabled(drawing);
            }

            int run = 0;
            if (input.getState(ActionId.MOVE_LEFT_2D))
                run -= 1;
            if (input.getState(ActionId.MOVE_RIGHT_2D))
                run += 1;
            player.setVelocityX(run * RUN_SPEED);
            if (input.inputPressed(ActionId.MOVE_UP_2D) && player.isOnGround())
                player.setVelocityY(-JUMP_SPEED);
            if (input.inputPressed(ActionId.MOVE_DOWN_2D))
                player.dropThrough();

            // The time of the paths is the one of the physics
            float time = (world.stepCount() + 1) * GameTime.FixedDeltaTime();
            for (int i = 0; i < movers.size(); ++i) {
                float phase = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * time / moverPeriods.get(i));
                Vector2f start = moverStarts.get(i), move = moverMoves.get(i);
                movers.get(i).moveTo(start.x + move.x * phase, start.y + move.y * phase);
            }
            // The falling crate starts again from the ceiling at each period
            if (world.stepCount() % Math.round(DROP_PERIOD / GameTime.FixedDeltaTime()) == 0)
                falling.setPosition(58, 3).setVelocity(0, 0);

            world.step();

            // The room of the target: the bounds of the camera
            ArcadeBody followed = targets.get(target);
            boolean small = followed.x() + followed.width() / 2 > SMALL_ROOM[0];
            if (small != inSmallRoom)
                setRoom(small);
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
            // The camera follows here, after the step of the world
            super.postUpdate();
            world.debugDraw(debugDraw());
            follow.debugDraw(debugDraw());
            if (drawing)
                info.postUpdate();
        }

        // In units: the size in pixels of the game
        private void draw(float x, float y, float width, float height, Color4f color) {
            rectangle.setColorMode(color);
            rectangle.setPosition(new Vector2f(x, y));
            rectangle.setSizePix(width * PIXELS_PER_UNIT, height * PIXELS_PER_UNIT);
            rectangle.display();
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();

            // The tiles in the view only
            Camera2D camera = camera2D();
            int firstColumn = Math.max(0, (int) Math.floor(camera.getCamPosRef().x) - 1);
            int firstRow = Math.max(0, (int) Math.floor(camera.getCamPosRef().y) - 1);
            int lastColumn = Math.min(COLUMNS - 1, firstColumn + (int) camera.getViewWidth() + 2);
            int lastRow = Math.min(ROWS - 1, firstRow + (int) camera.getViewHeight() + 2);
            for (int row = firstRow; row <= lastRow; ++row) {
                for (int column = firstColumn; column <= lastColumn; ++column) {
                    EArcadeCell kind = grid.cell(column, row);
                    if (kind == EArcadeCell.SOLID)
                        draw(column, row, 1, 1, SOLID);
                    else if (kind == EArcadeCell.ONE_WAY)
                        draw(column, row, 1, 0.25f, ONE_WAY);
                }
            }

            List<ArcadeBody> bodies = world.bodies();
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody body = bodies.get(i);
                Color4f color = body == targets.get(target) ? TARGET
                        : body == player ? PLAYER : body.role() == EArcadeRole.KINEMATIC ? PLATFORM : CRATE;
                draw((float) body.pixelX() / PIXELS_PER_UNIT, (float) body.pixelY() / PIXELS_PER_UNIT,
                        body.width(), body.height(), color);
            }

            targetText.display();
            if (drawing)
                info.display();

            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            // The follow component (an updatable) is unloaded by super.unload()
            super.unload();
            scene.unregisterCamera(camera2D());
            if (world != null)
                world.unregister();
            if (rectangle == null)
                return;
            rectangle.unload();
            targetText.unload();
            info.unload();
        }
    }
}
