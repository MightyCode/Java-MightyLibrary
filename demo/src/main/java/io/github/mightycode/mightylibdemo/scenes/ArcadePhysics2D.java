package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_K;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * Arcade physics sandbox: a room of tiles of 16 pixels (16 pixels per unit) that the mouse edits, a fast player
 * (15 tiles per second, 4 pixels per tick), a stone that bounces, picked up and dropped, a knockback, crates pushed
 * and stacked, platforms moving horizontally and vertically, a press that crushes against a wall, a moving grating the
 * player grabs. The camera counts in units of the game (16 pixels per unit), zoomed twice.
 */
public class ArcadePhysics2D extends Scene {
    private static final int PIXELS_PER_UNIT = 16;
    private static final float ZOOM = 2f;
    private static final int COLUMNS = 40;
    private static final int ROWS = 22;

    // Tuned while the game runs: command tweak (debug mode), tweak list demo:arcade
    private static final FloatTweak RUN_SPEED = Tweaks.floatValue("demo:arcade.run_speed", 15f).range(0f, 60f)
            .step(0.5f).describe("Run speed of the player, tiles per second");
    private static final FloatTweak JUMP_SPEED = Tweaks.floatValue("demo:arcade.jump_speed", 26f).range(0f, 80f)
            .step(0.5f).describe("Speed at the start of a jump, tiles per second");
    private static final FloatTweak CLIMB_SPEED = Tweaks.floatValue("demo:arcade.climb_speed", 6f).range(0f, 30f)
            .step(0.5f).describe("Speed on the grating, tiles per second");
    // The gravity of the world, tweakable as arcadephysics2d.gravity (the world's own value)
    private static final float GRAVITY = 60f;
    private static final IntTweak KNOCKBACK_TICKS = Tweaks.intValue("demo:arcade.knockback_ticks", 15).range(0, 120)
            .describe("Duration of a knockback, in ticks, during which the player does not steer");
    private static final FloatTweak STONE_GROUND_DAMPING = Tweaks.floatValue("demo:arcade.stone_ground_damping", 0.85f)
            .range(0f, 1f).step(0.01f)
            .describe("Part of its horizontal speed the stone keeps at each tick on the ground (a friction)");
    private static final float PLAYER_START_X = 6;
    private static final float PLAYER_START_Y = 19.5f;

    private static final Color4f SOLID = new Color4f(0.35f, 0.35f, 0.42f, 1f);
    private static final Color4f ONE_WAY = new Color4f(0.85f, 0.7f, 0.3f, 1f);
    private static final Color4f PLAYER = new Color4f(0.25f, 0.65f, 1f, 1f);
    private static final Color4f STONE = new Color4f(0.75f, 0.45f, 0.9f, 1f);
    private static final Color4f CRATE = new Color4f(0.65f, 0.42f, 0.2f, 1f);
    private static final Color4f PLATFORM = new Color4f(0.3f, 0.75f, 0.45f, 1f);
    private static final Color4f GRATING = new Color4f(0.6f, 0.8f, 0.85f, 0.35f);
    private static final Color4f CURSOR = new Color4f(1f, 1f, 1f, 0.25f);

    // A kinematic solid that goes back and forth by an offset, smoothly, in a period
    private static final class Mover {
        final ArcadeBody body;
        final float x;
        final float y;
        final float dx;
        final float dy;
        final float period;

        Mover(ArcadeBody body, float dx, float dy, float period) {
            this.body = body;
            this.x = body.x();
            this.y = body.y();
            this.dx = dx;
            this.dy = dy;
            this.period = period;
        }

        void moveAt(float time) {
            float phase = 0.5f - 0.5f * (float) Math.cos(2 * Math.PI * time / period);
            body.moveTo(x + dx * phase, y + dy * phase);
        }
    }

    private ArcadeWorld2D world;
    private ArrayArcadeGrid grid;
    private ArcadeBody player;
    private ArcadeBody stone;
    private ArcadeBody grating;
    private final List<Mover> movers = new ArrayList<>();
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
        Camera2D hud = screenCamera2D();
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        camera2D().setZoomReference(EDirection.LeftUp);
        camera2D().setZoomLevel(ZOOM);
        camera2D().setPos(new Vector2f(0, 0));

        grid = new ArrayArcadeGrid(COLUMNS, ROWS, PIXELS_PER_UNIT).setOutside(EArcadeCell.SOLID);
        buildRoom();

        world = new ArcadeWorld2D("ArcadePhysics2D").setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY)
                .setGrid(grid);
        world.setListener(new IArcadeListener() {
            @Override
            public void onCrush(ArcadeBody body, ArcadeBody solid) {
                crushed(body);
            }
        });
        player = world.createActor(PLAYER_START_X, PLAYER_START_Y, 0.75f, 1.5f).setName("player");
        stone = world.createActor(10, 10, 0.75f, 0.75f).setName("stone").setRestitution(0.5f, 4);
        buildBodies();

        rectangle = new RectangleRenderer("colorShape2D");
        help = new Text();
        help.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(new Color4f(1, 1, 1, 0.9f))
                .setPosition(new Vector2f(10, 8))
                .setText("Arrows / WASD: run, jump, down = drop through    K: knockback    E: pick up / drop the stone"
                        + "    F: grab / let go of the grating\n"
                        + "Click: solid tile, right click: one-way tile, Shift+click: empty    C: crate, P: platform at "
                        + "the mouse    G: physics drawing    Escape: menu");
        help.setReferenceCamera(hud);
    }

    // Walls, floor, a step, a few platforms and one-way platforms
    private void buildRoom() {
        grid.clear()
                .fill(0, 0, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, ROWS - 1, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(COLUMNS - 1, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(8, 16, 6, 1, EArcadeCell.ONE_WAY)
                .fill(14, 20, 3, 1, EArcadeCell.SOLID)
                .fill(16, 12, 6, 1, EArcadeCell.ONE_WAY)
                .fill(24, 16, 5, 1, EArcadeCell.SOLID)
                .fill(30, 9, 1, 12, EArcadeCell.SOLID)
                .fill(33, 14, 5, 1, EArcadeCell.ONE_WAY);
    }

    private void buildBodies() {
        // A horizontal platform with two crates on it, a vertical one with two crates too
        movers.add(new Mover(world.createKinematic(1.5f, 17, 3, 0.5f).setName("horizontal"), 3, 0, 4));
        crate(2, 16);
        crate(2, 15);
        movers.add(new Mover(world.createKinematic(22, 19, 2, 0.5f).setName("vertical"), 0, -6, 5));
        crate(22.5f, 18);
        crate(22.5f, 17);

        // A stack of three on the floor, two crates next to the step (the top one pushed alone from the step)
        crate(11, 20);
        crate(11, 19);
        crate(11, 18);
        crate(17, 20);
        crate(17, 19);

        // A press that crushes against the right wall, a crate to crush
        movers.add(new Mover(world.createKinematic(31, 17, 1, 4).setName("press"), 7, 0, 4));
        crate(36, 20);

        // A grating that does not block, above the wall of the column 30: grab it from the solid platform
        grating = world.createKinematic(26, 7, 4, 3).setBlocksActors(false).setName("grating");
        movers.add(new Mover(grating, 6, 0, 6));
    }

    private ArcadeBody crate(float x, float y) {
        return world.createActor(x, y, 1, 1).setPushable(true).setName("crate");
    }

    // A crushed crate breaks; a crushed player starts again
    private void crushed(ArcadeBody body) {
        if (body == player) {
            player.detach().setGravityScale(1).setPosition(PLAYER_START_X, PLAYER_START_Y).setVelocity(0, 0);
        } else if (body != stone) {
            world.remove(body);
        }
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
        editRoom(input, keyboard);
        controlPlayer(input, keyboard);

        if (keyboard.keyPressed(GLFW_KEY_G))
            world.setDebugDrawEnabled(!world.isDebugDrawEnabled());

        // The time of the paths is the one of the physics: they stop with it (command physics pause)
        float time = (world.stepCount() + 1) * GameTime.FixedDeltaTime();
        for (Mover mover : movers)
            mover.moveAt(time);

        world.step();
        world.debugDraw(debugDraw());
    }

    private void controlPlayer(IInputManager input, KeyboardManager keyboard) {
        int run = 0;
        if (input.getState(ActionId.MOVE_LEFT_2D))
            run -= 1;
        if (input.getState(ActionId.MOVE_RIGHT_2D))
            run += 1;

        if (keyboard.keyPressed(GLFW_KEY_F)) {
            if (player.attachedTo() != null)
                letGo();
            else if (near(player, grating, 0))
                player.attachTo(grating).setGravityScale(0).setVelocity(0, 0);
        }

        if (player.attachedTo() != null) {
            // Climbs on the grating, carried by it; lets go once off it
            int climb = 0;
            if (input.getState(ActionId.MOVE_UP_2D))
                climb -= 1;
            if (input.getState(ActionId.MOVE_DOWN_2D))
                climb += 1;
            player.setVelocity(run * CLIMB_SPEED.get(), climb * CLIMB_SPEED.get());
            if (!near(player, grating, 0))
                letGo();
        } else {
            if (knockbackTicks > 0) {
                --knockbackTicks;
            } else {
                if (run != 0)
                    facing = run;
                player.setVelocityX(run * RUN_SPEED.get());
            }

            if (input.inputPressed(ActionId.MOVE_UP_2D) && player.isOnGround())
                player.setVelocityY(-JUMP_SPEED.get());
            if (input.inputPressed(ActionId.MOVE_DOWN_2D))
                player.dropThrough();
        }

        // A knockback away from where the player faces, without steering for a moment
        if (keyboard.keyPressed(GLFW_KEY_K)) {
            letGo();
            player.setVelocityX(0).impulse(-facing * 20, -12);
            knockbackTicks = KNOCKBACK_TICKS.get();
        }

        if (!carrying && stone.isOnGround()) {
            float speed = stone.velocityX() * STONE_GROUND_DAMPING.get();
            stone.setVelocityX(Math.abs(speed) < 0.05f ? 0 : speed);
        }

        if (keyboard.keyPressed(GLFW_KEY_E)) {
            if (carrying) {
                // Dropped above the player, thrown forward with its speed
                stone.setPosition(player.x(), player.y() - stone.height())
                        .setVelocity(player.velocityX() + facing * 6, player.velocityY() - 6);
                world.add(stone);
                carrying = false;
            } else if (near(player, stone, 1)) {
                world.remove(stone);
                carrying = true;
            }
        }
    }

    private void letGo() {
        if (player.attachedTo() != null)
            player.detach().setGravityScale(1);
    }

    // Within this distance of each other, in units
    private static boolean near(ArcadeBody a, ArcadeBody b, float distance) {
        return a.x() - distance < b.x() + b.width() && b.x() - distance < a.x() + a.width()
                && a.y() - distance < b.y() + b.height() && b.y() - distance < a.y() + a.height();
    }

    private void editRoom(IInputManager input, KeyboardManager keyboard) {
        mouse.set(camera2D().transformPosition(context().getMouseManager().pos()));
        int column = (int) Math.floor(mouse.x);
        int row = (int) Math.floor(mouse.y);
        if (column < 1 || row < 1 || column >= COLUMNS - 1 || row >= ROWS - 1)
            return;

        if (keyboard.keyPressed(GLFW_KEY_C))
            crate(column, row);
        if (keyboard.keyPressed(GLFW_KEY_P))
            movers.add(new Mover(world.createKinematic(column, row, 3, 0.5f).setName("platform"), 4, 0, 4));

        boolean shift = input.getState(ActionId.SHIFT);
        if (input.getState(ActionId.LEFT_CLICK))
            grid.set(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.SOLID);
        else if (input.getState(ActionId.RIGHT_CLICK))
            grid.set(column, row, shift ? EArcadeCell.EMPTY : EArcadeCell.ONE_WAY);
    }

    // In units: the size in pixels of the game
    private void draw(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(width * PIXELS_PER_UNIT, height * PIXELS_PER_UNIT);
        rectangle.display();
    }

    // A body at its pixel position (the remainder below one pixel is not drawn)
    private void draw(ArcadeBody body, Color4f color) {
        draw((float) body.pixelX() / PIXELS_PER_UNIT, (float) body.pixelY() / PIXELS_PER_UNIT,
                body.width(), body.height(), color);
    }

    private Color4f colorOf(ArcadeBody body) {
        if (body == player)
            return PLAYER;
        if (body == stone)
            return STONE;
        if (body.role() == EArcadeRole.KINEMATIC)
            return body.blocksActors() ? PLATFORM : GRATING;
        return CRATE;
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
        List<ArcadeBody> bodies = world.bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body != player)
                draw(body, colorOf(body));
        }
        draw(player, PLAYER);
        if (carrying)
            draw(player.pixelX() / (float) PIXELS_PER_UNIT, player.pixelY() / (float) PIXELS_PER_UNIT
                    - stone.height(), stone.width(), stone.height(), STONE);

        help.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        // Out of the list of the command physics: the world of the next visit gets the same name
        if (world != null)
            world.unregister();

        if (rectangle == null)
            return;

        rectangle.unload();
        help.unload();
    }
}
