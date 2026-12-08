package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;

/**
 * Arcade physics sandbox: a room of tiles of 16 pixels (16 pixels per unit) that the mouse edits, a fast player
 * (15 tiles per second, 4 pixels per tick), a stone that bounces, picked up and dropped, a knockback. The camera
 * shows units of the game (zoom of 2 x 16 pixels per unit) until the camera converts units itself.
 */
public class ArcadePhysics2D extends Scene {
    private static final int PIXELS_PER_UNIT = 16;
    private static final float ZOOM = 2f * PIXELS_PER_UNIT;
    private static final int COLUMNS = 40;
    private static final int ROWS = 22;

    private static final float RUN_SPEED = 15f;
    private static final float JUMP_SPEED = 26f;
    private static final float GRAVITY = 60f;
    // Duration of a knockback, during which the player does not steer
    private static final int KNOCKBACK_TICKS = 15;
    // Part of its horizontal speed the stone keeps at each tick on the ground (a friction of the game)
    private static final float STONE_GROUND_DAMPING = 0.85f;

    private static final Color4f SOLID = new Color4f(0.35f, 0.35f, 0.42f, 1f);
    private static final Color4f ONE_WAY = new Color4f(0.85f, 0.7f, 0.3f, 1f);
    private static final Color4f PLAYER = new Color4f(0.25f, 0.65f, 1f, 1f);
    private static final Color4f STONE = new Color4f(0.75f, 0.45f, 0.9f, 1f);
    private static final Color4f CURSOR = new Color4f(1f, 1f, 1f, 0.25f);

    private ArcadeWorld2D world;
    private ArrayArcadeGrid grid;
    private ArcadeBody player;
    private ArcadeBody stone;
    private boolean carrying;
    private int facing = 1;
    private int knockbackTicks;

    private RectangleRenderer rectangle;
    private Text help;
    private final Vector2f mouse = new Vector2f();

    @Override
    public void launch(String[] args) {
        setClearColor(0.08f, 0.08f, 0.1f);
        context().getMouseManager().setCursor(true);
        // Not DemoCamera.free: the player uses the arrows; the camera shows the whole room in units of the game
        Camera2D hud = camera2D().copy();
        camera2D().setZoomReference(EDirection.LeftUp);
        camera2D().setZoomLevel(ZOOM);
        camera2D().setPos(new Vector2f(0, 0));

        grid = new ArrayArcadeGrid(COLUMNS, ROWS, PIXELS_PER_UNIT).setOutside(EArcadeCell.SOLID);
        buildRoom();

        world = new ArcadeWorld2D("ArcadePhysics2D").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY)
                .setGrid(grid);
        player = world.createActor(4, 17, 0.75f, 1.5f).setName("player");
        stone = world.createActor(10, 10, 0.75f, 0.75f).setName("stone").setRestitution(0.5f, 4);

        rectangle = new RectangleRenderer("colorShape2D");
        help = new Text();
        help.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(new Color4f(1, 1, 1, 0.9f))
                .setPosition(new Vector2f(10, 8))
                .setText("Arrows / WASD: run, jump, down = drop through    K: knockback    E: pick up / drop the stone\n"
                        + "Click: solid tile, right click: one-way tile, Shift+click: empty    G: physics drawing    "
                        + "Escape: menu");
        help.setReferenceCamera(hud);
    }

    // Walls, floor, a few platforms and one-way platforms
    private void buildRoom() {
        grid.clear()
                .fill(0, 0, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, ROWS - 1, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(COLUMNS - 1, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(8, 16, 6, 1, EArcadeCell.ONE_WAY)
                .fill(16, 12, 6, 1, EArcadeCell.ONE_WAY)
                .fill(24, 16, 5, 1, EArcadeCell.SOLID)
                .fill(30, 9, 1, 12, EArcadeCell.SOLID)
                .fill(33, 14, 5, 1, EArcadeCell.ONE_WAY);
    }

    @Override
    public void update() {
        super.update();

        IInputManager input = context().getInputManager();
        if (input.inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        KeyboardManager keyboard = context().getKeyboardManager();
        editRoom(input);
        controlPlayer(input, keyboard);

        if (keyboard.keyPressed(GLFW_KEY_G))
            world.setDebugDrawEnabled(!world.isDebugDrawEnabled());

        world.step();
        world.debugDraw(debugDraw());
    }

    private void controlPlayer(IInputManager input, KeyboardManager keyboard) {
        int run = 0;
        if (input.getState(ActionId.MOVE_LEFT_2D))
            run -= 1;
        if (input.getState(ActionId.MOVE_RIGHT_2D))
            run += 1;
        if (knockbackTicks > 0) {
            --knockbackTicks;
        } else {
            if (run != 0)
                facing = run;
            player.setVelocityX(run * RUN_SPEED);
        }

        if (input.inputPressed(ActionId.MOVE_UP_2D) && player.isOnGround())
            player.setVelocityY(-JUMP_SPEED);
        if (input.inputPressed(ActionId.MOVE_DOWN_2D))
            player.dropThrough();

        // A knockback away from where the player faces, without steering for a moment
        if (keyboard.keyPressed(GLFW_KEY_K)) {
            player.setVelocityX(0).impulse(-facing * 20, -12);
            knockbackTicks = KNOCKBACK_TICKS;
        }

        if (!carrying && stone.isOnGround()) {
            float speed = stone.velocityX() * STONE_GROUND_DAMPING;
            stone.setVelocityX(Math.abs(speed) < 0.05f ? 0 : speed);
        }

        if (keyboard.keyPressed(GLFW_KEY_E)) {
            if (carrying) {
                // Dropped above the player, thrown forward with its speed
                stone.setPosition(player.x(), player.y() - stone.height())
                        .setVelocity(player.velocityX() + facing * 6, player.velocityY() - 6);
                world.add(stone);
                carrying = false;
            } else if (near(player, stone)) {
                world.remove(stone);
                carrying = true;
            }
        }
    }

    // Within one unit of each other
    private static boolean near(ArcadeBody a, ArcadeBody b) {
        return a.x() - 1 < b.x() + b.width() && b.x() - 1 < a.x() + a.width()
                && a.y() - 1 < b.y() + b.height() && b.y() - 1 < a.y() + a.height();
    }

    private void editRoom(IInputManager input) {
        mouse.set(camera2D().transformPosition(context().getMouseManager().pos()));
        int column = (int) Math.floor(mouse.x);
        int row = (int) Math.floor(mouse.y);
        if (column < 1 || row < 1 || column >= COLUMNS - 1 || row >= ROWS - 1)
            return;

        boolean shift = input.getState(ActionId.SHIFT);
        if (input.getState(ActionId.LEFT_CLICK))
            grid.set(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.SOLID);
        else if (input.getState(ActionId.RIGHT_CLICK))
            grid.set(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.ONE_WAY);
    }

    private void draw(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(width, height);
        rectangle.display();
    }

    // A body at its pixel position (the remainder below one pixel is not drawn)
    private void draw(ArcadeBody body, Color4f color) {
        draw((float) body.pixelX() / PIXELS_PER_UNIT, (float) body.pixelY() / PIXELS_PER_UNIT,
                body.width(), body.height(), color);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (int row = 0; row < ROWS; ++row) {
            for (int column = 0; column < COLUMNS; ++column) {
                EArcadeCell kind = grid.cell(column, row);
                if (kind == EArcadeCell.SOLID)
                    draw(column, row, 1, 1, SOLID);
                else if (kind == EArcadeCell.ONE_WAY)
                    draw(column, row, 1, 0.25f, ONE_WAY);
            }
        }

        draw((float) Math.floor(mouse.x), (float) Math.floor(mouse.y), 1, 1, CURSOR);
        draw(player, PLAYER);
        if (carrying)
            draw(player.pixelX() / (float) PIXELS_PER_UNIT, player.pixelY() / (float) PIXELS_PER_UNIT
                    - stone.height(), stone.width(), stone.height(), STONE);
        else
            draw(stone, STONE);

        help.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (rectangle == null)
            return;

        rectangle.unload();
        help.unload();
    }
}
