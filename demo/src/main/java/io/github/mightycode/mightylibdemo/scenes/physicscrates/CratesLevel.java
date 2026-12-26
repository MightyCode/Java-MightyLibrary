package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRouteMover;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeListener;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.physics.route.ERouteShape;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.IntTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The level of the scene of the crates, without GL: tiles of 16 pixels (16 pixels per unit), a room larger than a
 * screen of 480 x 270, a small room smaller than it on its right. A fast player (15 tiles per second, 4 pixels per
 * tick) pushes stacks of crates, picks up a crate or the stone and carries it above the head, takes a knockback, drops
 * through the one-way tiles, grabs a moving grating. Three crates ride a horizontal platform, two a vertical one, a press
 * crushes a crate against a wall, a stone bounces in the small room. A room of routes, out of the way of the player,
 * shows platforms on routes, each with a crate: straight and smooth side by side on the same points, a loop, a pause
 * at a point, a route done once and started again on demand.
 * <p>
 * A tick ({@link #tick}): the commands of the player, the step of the world (the platforms on their routes before it,
 * by {@link ArcadeRouteMover}), then the body carried placed on the player. The camera follows after it
 * ({@link CratesCamera}).
 */
public final class CratesLevel {
    public static final int PIXELS_PER_UNIT = 16;
    public static final int COLUMNS = 108, ROWS = 24;
    // The big room and the small one (with their walls), in units: min x, min y, max x, max y; package-private as an
    // array is mutable (only the camera of the scene reads them)
    static final float[] BIG_ROOM = {0, 0, 60, 24};
    static final float[] SMALL_ROOM = {60, 12, 78, 24};
    static final float[] ROUTES_ROOM = {78, 6, 108, 24};

    // Tuned while the game runs: command tweak (debug mode), tweak list demo:crates
    static final FloatTweak RUN_SPEED = Tweaks.floatValue("demo:crates.run_speed", 15f).range(0f, 60f)
            .step(0.5f).describe("Run speed of the player, tiles per second");
    static final FloatTweak JUMP_SPEED = Tweaks.floatValue("demo:crates.jump_speed", 26f).range(0f, 80f)
            .step(0.5f).describe("Speed at the start of a jump, tiles per second");
    static final FloatTweak CLIMB_SPEED = Tweaks.floatValue("demo:crates.climb_speed", 6f).range(0f, 30f)
            .step(0.5f).describe("Speed on the grating, tiles per second");
    static final IntTweak KNOCKBACK_TICKS = Tweaks.intValue("demo:crates.knockback_ticks", 15).range(0, 120)
            .describe("Duration of a knockback, in ticks, during which the player does not steer");
    static final FloatTweak STONE_GROUND_DAMPING = Tweaks.floatValue("demo:crates.stone_ground_damping", 0.85f)
            .range(0f, 1f).step(0.01f)
            .describe("Part of its horizontal speed the stone keeps at each tick on the ground (a friction)");

    // The gravity of the world, tweakable as physicscrates.gravity (the world's own value)
    static final float GRAVITY = 60f;
    static final float KNOCKBACK_X = 20f, KNOCKBACK_Y = -12f;
    static final float PLAYER_START_X = 3, PLAYER_START_Y = 21.5f;
    static final float STONE_X = 68, STONE_Y = 14;
    // The stone falls again from its start every this many seconds, unless carried
    static final float STONE_PERIOD = 4f;

    private final float tickSeconds;
    private final ArcadeWorld2D world;
    private final ArrayArcadeGrid grid;
    // Every platform on a route, then those of the room of routes only
    final List<ArcadeRouteMover> movers = new ArrayList<>();
    private final List<ArcadeRouteMover> routes = new ArrayList<>();
    private final List<ArcadeBody> crushed = new ArrayList<>();

    final ArcadeBody player;
    final ArcadeBody stone;
    final ArcadeBody grating;
    // On the floor, from the left: a stack of two pushed, a crate beside the step with one on it, a crate to carry
    final ArcadeBody[] pushedStack = new ArcadeBody[2];
    final ArcadeBody stepBottom;
    final ArcadeBody stepTop;
    final ArcadeBody carryCrate;
    // Three crates on the horizontal platform, two on the vertical one (from the bottom)
    final ArcadeRouteMover horizontal;
    final ArcadeBody[] horizontalStack = new ArcadeBody[3];
    final ArcadeRouteMover vertical;
    final ArcadeBody[] verticalStack = new ArcadeBody[2];
    final ArcadeRouteMover press;
    // The room of routes: the platform of the route done once, started again by relaunchOnce
    final ArcadeRouteMover once;
    final ArcadeBody pressCrate;

    private ArcadeBody carried;
    private ArcadeBody lastCarried;
    private int facing = 1;
    private int knockbackTicks;

    /**
     * A new level, its world named {@code name} (command {@code physics}).
     * @param tickSeconds duration of a step of its world, the fixed tick of the engine in a scene
     */
    public CratesLevel(String name, float tickSeconds) {
        this.tickSeconds = tickSeconds;
        grid = new ArrayArcadeGrid(COLUMNS, ROWS, PIXELS_PER_UNIT).setOutside(EArcadeCell.SOLID);
        buildRooms();

        world = new ArcadeWorld2D(name).setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY).setGrid(grid);
        world.setListener(new IArcadeListener() {
            @Override
            public void onCrush(ArcadeBody body, ArcadeBody solid) {
                crushed(body);
            }
        });

        player = world.createActor(PLAYER_START_X, PLAYER_START_Y, 0.75f, 1.5f).setName("player");

        pushedStack[0] = crate(7, 22);
        pushedStack[1] = crate(7, 21);
        stepBottom = crate(23, 22);
        stepTop = crate(23, 21);
        carryCrate = crate(35, 22).setName("carried");

        horizontal = mover(world.createKinematic(4, 8, 3, 0.5f).setName("horizontal"), 8, 0, 6);
        for (int i = 0; i < horizontalStack.length; ++i)
            horizontalStack[i] = crate(5, 7 - i);
        vertical = mover(world.createKinematic(36, 14, 3, 0.5f).setName("vertical"), 0, -8, 7);
        for (int i = 0; i < verticalStack.length; ++i)
            verticalStack[i] = crate(37, 13 - i);

        // A press on a ledge that crushes a crate against the right wall
        press = mover(world.createKinematic(46, 7, 1, 3).setName("press"), 11.5f, 0, 4);
        pressCrate = crate(57, 9).setName("pressed");

        // A grating that does not block: grab it from the one-way platform
        grating = world.createKinematic(20, 3, 4, 3).setCategories(0).setName("grating");
        mover(grating, 8, 0, 6);

        stone = world.createActor(STONE_X, STONE_Y, 0.75f, 0.75f).setName("stone").setRestitution(0.6f, 4);

        once = buildRoutes();
    }

    // The room of routes: a platform of 2 x 0.5 units with a crate on it on each route, the middle of its top on it
    private ArcadeRouteMover buildRoutes() {
        float[] zigzag = {81, 9, 84, 12, 87, 9, 90, 12};
        Route.Builder linear = Route.builder();
        Route.Builder smooth = Route.builder().shape(ERouteShape.SMOOTH);
        for (int i = 0; i < zigzag.length; i += 2) {
            linear.point(zigzag[i], zigzag[i + 1]);
            // The same points, 13 units on the right
            smooth.point(zigzag[i] + 13, zigzag[i + 1]);
        }
        onRoute("route linear", linear.build(), 3, 6);
        onRoute("route smooth", smooth.build(), 3, 6);
        onRoute("route loop", Route.builder().point(81, 15).point(89, 15).point(89, 20).point(81, 20).closed(true)
                .build(), 3, 0);
        onRoute("route pause", Route.builder().point(92, 16).point(98, 16, 1.5f, Float.NaN).point(104, 16).build(),
                3, 6);
        ArcadeRouteMover mover = onRoute("route once", Route.of(92, 21, 104, 18), 4, 8);
        mover.follower().setMode(ERouteMode.ONCE);
        return mover;
    }

    private ArcadeRouteMover onRoute(String name, Route route, float speed, float acceleration) {
        ArcadeBody body = world.createKinematic(0, 0, 2, 0.5f).setName(name);
        ArcadeRouteMover mover = new ArcadeRouteMover(body, route).setAnchor(0.5f, 0);
        mover.follower().setSpeed(speed).setAcceleration(acceleration);
        mover.attach();
        mover.follower().start();
        movers.add(mover);
        routes.add(mover);
        crate(route.pointX(0) - 0.5f, route.pointY(0) - 1);
        return mover;
    }

    // All solid, then the inside of the two rooms, a door between them, a step, one-way platforms and ledges
    private void buildRooms() {
        grid.clear().fill(0, 0, COLUMNS, ROWS, EArcadeCell.SOLID)
                .fill(1, 1, 58, 22, EArcadeCell.EMPTY)
                .fill(61, 13, 16, 10, EArcadeCell.EMPTY)
                .fill(59, 20, 2, 3, EArcadeCell.EMPTY)
                // The step, the one-way platform above the floor, the ledge of the press
                .fill(20, 22, 3, 1, EArcadeCell.SOLID)
                .fill(25, 18, 6, 1, EArcadeCell.ONE_WAY)
                .fill(44, 10, 15, 1, EArcadeCell.SOLID)
                // Higher platforms for the sandbox
                .fill(14, 14, 5, 1, EArcadeCell.ONE_WAY)
                .fill(28, 12, 4, 1, EArcadeCell.SOLID)
                // In the small room
                .fill(66, 20, 3, 1, EArcadeCell.SOLID)
                .fill(71, 17, 4, 1, EArcadeCell.ONE_WAY)
                // The room of routes, closed
                .fill(79, 7, 28, 16, EArcadeCell.EMPTY);
    }

    // Back and forth by an offset from where it is created, in a period, at rest at both ends: a trapezoid close to a
    // cosine, a third of each way ramping up, a third at full speed, a third braking
    private ArcadeRouteMover mover(ArcadeBody body, float dx, float dy, float period) {
        float x = body.x();
        float y = body.y();
        float half = period / 2;
        float length = (float) Math.hypot(dx, dy);
        ArcadeRouteMover mover = new ArcadeRouteMover(body, Route.of(x, y, x + dx, y + dy)).setAnchor(0, 0);
        mover.follower().setSpeed(1.5f * length / half).setAcceleration(4.5f * length / (half * half));
        mover.attach();
        mover.follower().start();
        movers.add(mover);
        return mover;
    }

    private ArcadeBody crate(float x, float y) {
        return world.createActor(x, y, 1, 1).setPushable(true).setName("crate");
    }

    // A crushed crate breaks; a crushed player starts again; the stone resists
    private void crushed(ArcadeBody body) {
        crushed.add(body);
        if (body == player) {
            player.detach().setGravityScale(1).setPosition(PLAYER_START_X, PLAYER_START_Y).setVelocity(0, 0);
        } else if (body != stone) {
            world.remove(body);
        }
    }

    // ---- Tick ----

    /**
     * One step: the commands of the player, the step of the world (the routes of the platforms before it, at the time
     * of the physics: they stop with it), then the body carried placed. The scene calls it as many times as the clock
     * of the world grants steps ({@code ArcadeWorld2D.stepsDue}).
     */
    public void tick(CratesInput input) {
        controlPlayer(input);

        // The stone falls again from its start at each period, unless carried
        if (carried != stone && world.stepCount() % Math.round(STONE_PERIOD / tickSeconds) == 0)
            stone.setPosition(STONE_X, STONE_Y).setVelocity(0, 0);
        if (carried != stone && stone.isOnGround()) {
            float speed = stone.velocityX() * STONE_GROUND_DAMPING.get();
            stone.setVelocityX(Math.abs(speed) < 0.05f ? 0 : speed);
        }

        world.step(tickSeconds);
        placeCarried();
    }

    private void controlPlayer(CratesInput input) {
        int run = 0;
        if (input.left)
            run -= 1;
        if (input.right)
            run += 1;

        if (input.grab) {
            if (player.attachedTo() != null)
                letGo();
            else if (near(player, grating, 0))
                player.attachTo(grating).setGravityScale(0).setVelocity(0, 0);
        }

        if (player.attachedTo() != null) {
            // Climbs on the grating, carried by it; lets go once off it
            int climb = 0;
            if (input.up)
                climb -= 1;
            if (input.down)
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

            if (input.jump && player.isOnGround())
                player.setVelocityY(-JUMP_SPEED.get());
            if (input.dropThrough)
                player.dropThrough();
        }

        // A knockback away from where the player faces, without steering for a moment
        if (input.knockback) {
            letGo();
            player.setVelocityX(0).impulse(-facing * KNOCKBACK_X, KNOCKBACK_Y);
            knockbackTicks = KNOCKBACK_TICKS.get();
        }

        if (input.carry) {
            if (carried != null)
                drop();
            else
                pickUp();
        }
    }

    private void letGo() {
        if (player.attachedTo() != null)
            player.detach().setGravityScale(1);
    }

    // The nearest crate or the stone within a unit of the player, out of the world
    private void pickUp() {
        ArcadeBody nearest = null;
        float best = Float.MAX_VALUE;
        List<ArcadeBody> bodies = world.bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body == player || !(body.isPushable() || body == stone) || !near(player, body, 1))
                continue;
            float distance = Math.abs(body.x() + body.width() / 2 - player.x() - player.width() / 2)
                    + Math.abs(body.y() + body.height() / 2 - player.y() - player.height() / 2);
            if (distance < best) {
                best = distance;
                nearest = body;
            }
        }
        if (nearest == null)
            return;

        world.remove(nearest);
        carried = nearest;
        lastCarried = nearest;
        placeCarried();
    }

    // Back in the world above the player, thrown forward with its speed
    private void drop() {
        carried.setVelocity(player.velocityX() + facing * 6, player.velocityY() - 6);
        world.add(carried);
        carried = null;
    }

    // Above the head of the player, centered, on whole pixels: it moves with the player, pixel for pixel
    private void placeCarried() {
        if (carried == null)
            return;
        int x = player.pixelX() + (player.pixelWidth() - carried.pixelWidth()) / 2;
        int y = player.pixelY() - carried.pixelHeight();
        carried.setPosition((float) x / PIXELS_PER_UNIT, (float) y / PIXELS_PER_UNIT);
    }

    // Within this distance of each other, in units
    private static boolean near(ArcadeBody a, ArcadeBody b, float distance) {
        return a.x() - distance < b.x() + b.width() && b.x() - distance < a.x() + a.width()
                && a.y() - distance < b.y() + b.height() && b.y() - distance < a.y() + a.height();
    }

    // ---- Edition (sandbox) ----

    /** A tile inside the rooms (not their outer border) that the mouse may edit. */
    public boolean isEditable(int column, int row) {
        return column >= 1 && row >= 1 && column < COLUMNS - 1 && row < ROWS - 1;
    }

    public void setCell(int column, int row, EArcadeCell kind) {
        if (isEditable(column, row))
            grid.set(column, row, kind);
    }

    public void addCrate(int column, int row) {
        if (isEditable(column, row))
            crate(column, row);
    }

    public void addPlatform(int column, int row) {
        if (isEditable(column, row))
            mover(world.createKinematic(column, row, 3, 0.5f).setName("platform"), 4, 0, 4);
    }

    /** Takes the world out of the list of the command {@code physics}. */
    public void unload() {
        world.unregister();
    }

    // ---- Reads ----

    public ArcadeWorld2D world() {
        return world;
    }

    public ArrayArcadeGrid grid() {
        return grid;
    }

    public ArcadeBody player() {
        return player;
    }

    public ArcadeBody stone() {
        return stone;
    }

    public ArcadeBody grating() {
        return grating;
    }

    /** The body above the head of the player, null when nothing is carried. */
    public ArcadeBody carried() {
        return carried;
    }

    /** The last body picked up, carried or dropped since; null before the first. */
    public ArcadeBody lastCarried() {
        return lastCarried;
    }

    /** The platforms of the room of routes (to draw their routes). */
    public List<ArcadeRouteMover> routes() {
        return Collections.unmodifiableList(routes);
    }

    /** Starts again the platform of the route done once, from the end where it stopped. */
    public void relaunchOnce() {
        once.follower().start();
    }

    /** The top crate of the horizontal platform and of the vertical one. */
    public ArcadeBody horizontalTop() {
        return horizontalStack[horizontalStack.length - 1];
    }

    public ArcadeBody verticalTop() {
        return verticalStack[verticalStack.length - 1];
    }

    /** The bodies crushed since the start, in order (a crate crushed is out of the world). */
    public List<ArcadeBody> crushed() {
        return Collections.unmodifiableList(crushed);
    }

    // ---- The acceptance script ----

    /**
     * The scenario replayed at the start of the scene and checked by its test: the player pushes a stack of two
     * (the top one follows), jumps over it, climbs the step and pushes the crate on the crate beside it (it alone
     * moves, then falls from the edge), jumps through the one-way platform and lands on it, takes a knockback, picks
     * up a crate, runs with it, stops, drops it. The platforms carry their stacks and the press crushes its crate
     * meanwhile.
     */
    public static CratesScript script() {
        int r = CratesScript.RIGHT, l = CratesScript.LEFT;
        return new CratesScript.Builder()
                .phase("settle").idle(10)
                .phase("push").hold(r, 36)
                .phase("back").hold(l, 8)
                .phase("jump over").press(CratesScript.JUMP, r, 40)
                .phase("push top").hold(r, 30)
                .phase("one-way").press(CratesScript.JUMP, 0, 50)
                .phase("knockback").hold(l, 1).press(CratesScript.KNOCKBACK, 0, 40)
                .phase("walk").hold(r, 12)
                .phase("pick up").press(CratesScript.CARRY, 0, 4)
                .phase("carry").hold(r, 60)
                .phase("stop").idle(80)
                .phase("drop").press(CratesScript.CARRY, 0, 60)
                .build();
    }
}
