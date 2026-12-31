package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRayHit;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRouteMover;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeZone;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.arcade.IArcadeZoneListener;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

/**
 * The example of the pages about the display at the pixel, the arcade physics and the follow camera: a player runs
 * and jumps in a room of tiles of 16 pixels larger than the screen, pushes a crate, rides a moving platform; the camera
 * follows the player, bounded to the room.
 */
public class Platformer extends Scene {
    // @start region=display
    /** A tile of the world is 16 pixels: positions, sizes and speeds count in tiles. */
    public static final int PIXELS_PER_UNIT = 16;

    /** The settings of the game: add {@code setStartScene(Platformer::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig()
                .setWindowSize(960, 540)
                // The game is drawn in 480 x 270 pixels, then scaled by a whole factor
                .setVirtualSize(480, 270)
                .setScaleMode(EScaleMode.INTEGER)
                .setPixelsPerUnit(PIXELS_PER_UNIT)
                .addPlugin(new Controls());
    }
    // @end

    // @start region=controls
    static final InputAction LEFT = InputAction.of("platformer:left");
    static final InputAction RIGHT = InputAction.of("platformer:right");
    static final InputAction JUMP = InputAction.of("platformer:jump");

    // The actions of the game and their keys
    private static final class Controls implements IPlugin {
        @Override
        public String namespace() {
            return "platformer";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .action(LEFT, new InputSimple(GLFW_KEY_LEFT, EInputType.Keyboard))
                    .action(RIGHT, new InputSimple(GLFW_KEY_RIGHT, EInputType.Keyboard))
                    .action(JUMP, new InputOr(new InputSimple(GLFW_KEY_UP, EInputType.Keyboard),
                            new InputSimple(GLFW_KEY_SPACE, EInputType.Keyboard)));
        }
    }
    // @end

    static final int COLUMNS = 64, ROWS = 17;
    // Tiles per second
    static final float RUN_SPEED = 15f, JUMP_SPEED = 26f;

    private static final Color4f SOLID = new Color4f(0.35f, 0.35f, 0.42f, 1f);
    private static final Color4f ONE_WAY = new Color4f(0.85f, 0.7f, 0.3f, 1f);
    private static final Color4f BODY = new Color4f(0.65f, 0.42f, 0.2f, 1f);
    private static final Color4f PLAYER = new Color4f(0.25f, 0.65f, 1f, 1f);

    private ArcadeWorld2D world;
    private ArcadeBody player;
    private ArcadeBody platform;
    private RectangleRenderer rectangle;

    // @start region=world
    /** The room, 64 x 17 tiles: a floor, walls, a step, a one-way platform; a gravity of 60 tiles per second². */
    static ArcadeWorld2D createWorld() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(COLUMNS, ROWS, PIXELS_PER_UNIT)
                .setOutside(EArcadeCell.SOLID)
                .fill(0, ROWS - 1, COLUMNS, 1, EArcadeCell.SOLID)
                .fill(0, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(COLUMNS - 1, 0, 1, ROWS, EArcadeCell.SOLID)
                .fill(44, ROWS - 2, 4, 1, EArcadeCell.SOLID)
                .fill(28, 11, 6, 1, EArcadeCell.ONE_WAY);
        // The unit of the project is the default; given here so that a test without engine has it too
        return new ArcadeWorld2D("platformer")
                .setPixelsPerUnit(PIXELS_PER_UNIT)
                .setGravity(0, 60)
                .setGrid(grid);
    }
    // @end

    // @start region=player
    /** A player of 12 x 24 pixels standing on the floor. */
    static ArcadeBody createPlayer(ArcadeWorld2D world) {
        return world.createActor(3, ROWS - 2.5f, 0.75f, 1.5f).setName("player");
    }

    // The run and the jump read from the actions, before the step of the world
    private void controlPlayer() {
        IInputManager inputs = context().getInputManager();
        float run = inputs.getValue(RIGHT) - inputs.getValue(LEFT);
        player.setVelocityX(run * RUN_SPEED);
        if (inputs.inputPressed(JUMP) && player.isOnGround())
            player.setVelocityY(-JUMP_SPEED);
    }
    // @end

    // @start region=query
    /** Whether a door from (x, y), 1 x 3 tiles, can close: no actor nor crate stands in it. */
    static boolean doorCanClose(ArcadeWorld2D world, float x, float y, List<ArcadeBody> found) {
        // found: a list of the game, cleared and filled again (nothing allocated at each tick)
        return world.bodiesIn(x, y, 1, 3, CollisionCategories.ALL_BITS, null, found) == 0;
    }

    /** Puts a crate carried down at (x, y) if no solid tile nor other body is in its way. */
    static boolean putDown(ArcadeWorld2D world, ArcadeBody crate, float x, float y, List<ArcadeBody> found) {
        // Out of the world while carried: placed first, then asked where it is
        crate.setPosition(x, y);
        if (!world.fits(crate) || world.bodiesOverlapping(crate, CollisionCategories.ALL_BITS, found) > 0)
            return false;
        world.add(crate);
        return true;
    }
    // @end

    // @start region=ray
    /** Shoots a laser to the right from (x, y), 12 tiles at most: throws back the actor it touches, gives its length. */
    static float shootLaser(ArcadeWorld2D world, ArcadeBody turret, float x, float y, ArcadeRayHit hit) {
        // hit: made once by the game, filled again by each ray (nothing allocated at each tick)
        if (!world.rayCast(x, y, x + 12, y, CollisionCategories.ALL_BITS, turret, hit))
            return 12;
        // No body: a tile stopped it; a kinematic solid: a door, a platform
        if (hit.body() != null && hit.body().role() == EArcadeRole.ACTOR)
            hit.body().setVelocity(4, -6);
        return hit.distance();
    }
    // @end

    // @start region=zone
    /** The exit of the room, 2 x 3 tiles on the floor against the right wall: the player that enters it leaves. */
    static ArcadeZone createExit(ArcadeWorld2D world, ArcadeBody player, Runnable leave) {
        return world.createZone(COLUMNS - 3, ROWS - 4f, 2, 3)
                .setName("exit")
                .setListener(new IArcadeZoneListener() {
                    @Override
                    public void onZoneEnter(ArcadeZone zone, ArcadeBody body) {
                        // A crate pushed into the exit enters it too: it is an actor
                        if (body == player)
                            leave.run();
                    }
                });
    }
    // @end

    // @start region=camera
    /** A camera that follows the player, smoothed, never out of the room. */
    static FollowCamera2DComponent followPlayer(Camera2D camera, ArcadeBody player) {
        return new FollowCamera2DComponent(camera)
                // The center of the player where it is drawn (its pixel), read at each tick without allocation
                .setTarget(out -> out.set((player.pixelX() + player.pixelWidth() * 0.5f) / PIXELS_PER_UNIT,
                        (player.pixelY() + player.pixelHeight() * 0.5f) / PIXELS_PER_UNIT))
                // A tile above the player: more of what is above is seen
                .setOffset(0, -1)
                // 90 % of the gap covered in 0.15 s
                .setSmoothing(0.15f)
                // The player moves freely in the middle 10 % x 20 % of the view
                .setDeadZone(0.1f, 0.2f)
                .setBounds(0, 0, COLUMNS, ROWS)
                // On the player at once, instead of sliding from where the camera was
                .snapToTarget();
    }
    // @end

    // @start region=runner-camera
    /** The same camera for a runner: it shows what comes, and a jump on the spot does not move it. */
    static FollowCamera2DComponent followRunner(Camera2D camera, ArcadeBody player) {
        return followPlayer(camera, player)
                // Where the player would be in 0.4 s at this speed, in width only
                .setLookahead(0.4f, 0)
                // In the air the height of the camera waits for the landing, in the middle 60 % of the view
                .setVerticalLock(player::isOnGround, 0.6f);
    }
    // @end

    @Override
    public void launch(String[] args) {
        // Its camera2D() already counts 16 pixels per unit, the value of the project
        setClearColor(0.08f, 0.08f, 0.1f);

        world = createWorld();
        player = createPlayer(world);

        // @start region=crate
        // Pushed by an actor that runs into it, a pixel at a time; what stands on it moves with it
        world.createActor(16, ROWS - 2f, 1, 1).setPushable(true).setName("crate");
        // @end

        // @start region=platform
        // A kinematic solid: the code moves it, it pushes and carries the actors
        platform = world.createKinematic(50, ROWS - 4f, 3, 0.5f).setName("platform");
        // @end

        // @start region=route
        // Its route: back and forth over 8 tiles, 2 seconds a way, ramping up and braking at both ends; moved before
        // each step of the world
        ArcadeRouteMover mover = new ArcadeRouteMover(platform, Route.of(50, ROWS - 4f, 58, ROWS - 4f))
                .setAnchor(0, 0);
        mover.follower().setSpeed(6).setAcceleration(9);
        mover.attach();
        mover.follower().start();
        // @end

        // @start region=follow
        // An updatable: it follows in postUpdate, after the update that stepped the world
        addUpdatable(followPlayer(camera2D(), player));
        // @end

        rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
    }

    // @start region=update
    @Override
    public void update() {
        super.update();
        controlPlayer();

        // A fixed duration, the same at each tick: the same inputs give the same game
        world.step();
    }
    // @end

    /** The player, for the tests. */
    ArcadeBody player() {
        return player;
    }

    // A rectangle in tiles, of its size in pixels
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

        for (int row = 0; row < ROWS; ++row) {
            for (int column = 0; column < COLUMNS; ++column) {
                EArcadeCell cell = world.grid().cell(column, row);
                if (cell == EArcadeCell.SOLID)
                    draw(column, row, 1, 1, SOLID);
                else if (cell == EArcadeCell.ONE_WAY)
                    draw(column, row, 1, 0.25f, ONE_WAY);
            }
        }

        // Each body at its pixel: the rest below a pixel is not drawn
        List<ArcadeBody> bodies = world.bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            draw((float) body.pixelX() / PIXELS_PER_UNIT, (float) body.pixelY() / PIXELS_PER_UNIT,
                    body.width(), body.height(), body == player ? PLAYER : BODY);
        }

        setAndDisplayRealScene();
    }

    // @start region=unload
    @Override
    public void unload() {
        // The follow camera, an updatable, is released by super.unload()
        super.unload();
        // Out of the list of the command physics
        if (world != null)
            world.unregister();
        if (rectangle != null)
            rectangle.unload();
    }
    // @end
}
