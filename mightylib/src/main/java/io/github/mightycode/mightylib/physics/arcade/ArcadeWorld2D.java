package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A world of arcade 2D physics: bodies ({@link ArcadeBody}) moved pixel by pixel against a grid
 * ({@link IArcadeGrid}), stepped by the game ({@link #step()} in the update of its scene, once per tick: the result
 * depends only on the steps, never on the frame rate).
 * <p>
 * Every value of the API is in units of the game, converted to integer physics pixels by
 * {@link #setPixelsPerUnit} (1 by default: one unit is one pixel). Coordinates are those of the screen: y grows
 * downward, a gravity that pulls down is positive. A step moves the actors one after another in the order they were
 * added: gravity, velocity, then the X axis then the Y axis pixel by pixel, so that nothing is crossed whatever the
 * speed. Not thread-safe: created, changed and stepped on one thread.
 * <p>
 * Created on the thread of an engine, the world is listed by the command {@code physics} of that engine (weakly: it
 * is forgotten with its last reference, nothing to free), which shows its bodies, draws them and pauses or steps it.
 */
public final class ArcadeWorld2D {
    /** Name of a world created without a name. */
    public static final String DEFAULT_NAME = "world";

    private static final Color4f ACTOR_COLOR = new Color4f(0.3f, 0.7f, 1f, 1f);
    private static final Color4f CONTACT_COLOR = new Color4f(0.2f, 1f, 0.3f, 1f);
    private static final Color4f SOLID_CELL_COLOR = new Color4f(1f, 0.3f, 0.3f, 1f);
    private static final Color4f ONE_WAY_CELL_COLOR = new Color4f(1f, 0.85f, 0.2f, 1f);

    static {
        PhysicsAccess.setArcadeWorld(new Access());
    }

    private final String name;
    private final List<ArcadeBody> bodies;
    private final List<ArcadeBody> bodiesView;

    private float pixelsPerUnit;
    private float gravityX;
    private float gravityY;
    private IArcadeGrid grid;
    private int createdBodies;
    private IArcadeListener listener;
    private final ArcadeEvents events;
    private boolean stepping;
    private boolean paused;
    private int stepsAllowed;
    private boolean debugDrawEnabled;

    // Cell found by the last grid test that blocked
    private int blockingColumn;
    private int blockingRow;

    /** A world named {@link #DEFAULT_NAME}. */
    public ArcadeWorld2D() {
        this(DEFAULT_NAME);
    }

    /**
     * @param name name of the world for the command {@code physics}, followed by #2, #3... if a world alive of the
     *             engine of the thread already has it
     */
    public ArcadeWorld2D(String name) {
        Objects.requireNonNull(name, "name");
        Engine engine = Engine.currentOrNull();
        this.name = engine == null ? name : ArcadeWorlds.of(engine).register(this, name);
        bodies = new ArrayList<>();
        bodiesView = Collections.unmodifiableList(bodies);
        pixelsPerUnit = 1;
        events = new ArcadeEvents();
    }

    /** Name of the world for the command {@code physics}, unique among the worlds alive of its engine. */
    public String name() {
        return name;
    }

    // ---- Settings ----

    /** Physics pixels in one unit of the game. */
    public float pixelsPerUnit() {
        return pixelsPerUnit;
    }

    /**
     * Sets the physics pixels in one unit of the game (16 for a game that counts in tiles of 16 pixels).
     * @throws IllegalStateException once a body was created (its pixels were computed with the previous value)
     */
    public ArcadeWorld2D setPixelsPerUnit(float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("Pixels per unit must be more than 0, got " + pixelsPerUnit);
        if (createdBodies > 0)
            throw new IllegalStateException("Pixels per unit set after the creation of a body");

        this.pixelsPerUnit = pixelsPerUnit;
        return this;
    }

    /** Horizontal gravity, in units per second squared. */
    public float gravityX() {
        return gravityX;
    }

    /** Vertical gravity, in units per second squared (positive downward). */
    public float gravityY() {
        return gravityY;
    }

    /** Sets the gravity, in units per second squared (y positive downward); none by default. */
    public ArcadeWorld2D setGravity(float gravityX, float gravityY) {
        this.gravityX = gravityX;
        this.gravityY = gravityY;
        return this;
    }

    /** The grid that blocks the bodies, {@code null} for none. */
    public IArcadeGrid grid() {
        return grid;
    }

    /** Sets the grid that blocks the bodies ({@code null} for none), read at each step. */
    public ArcadeWorld2D setGrid(IArcadeGrid grid) {
        if (grid != null && grid.cellSize() <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + grid.cellSize());

        this.grid = grid;
        return this;
    }

    /** The listener of the events of the steps, {@code null} for none. */
    public IArcadeListener listener() {
        return listener;
    }

    /** Sets the listener of the events of the steps ({@code null} for none), called at the end of each step. */
    public ArcadeWorld2D setListener(IArcadeListener listener) {
        this.listener = listener;
        return this;
    }

    // ---- Bodies ----

    /**
     * Creates an actor (moved by the physics) and adds it to the world.
     * @param x      left side, in units
     * @param y      top side, in units
     * @param width  width in units (at least one pixel)
     * @param height height in units (at least one pixel)
     */
    public ArcadeBody createActor(float x, float y, float width, float height) {
        ArcadeBody body = new ArcadeBody(this, EArcadeRole.ACTOR, x, y, width, height);
        ++createdBodies;
        add(body);
        return body;
    }

    /**
     * Puts back a body of this world removed by {@link #remove} (an object dropped where the game placed it), after
     * the bodies already there.
     * @throws IllegalArgumentException for a body of another world
     * @throws IllegalStateException if it is already in the world
     */
    public void add(ArcadeBody body) {
        Objects.requireNonNull(body, "body");
        if (body.world() != this)
            throw new IllegalArgumentException("Body of another world: " + body);
        if (body.inWorld)
            throw new IllegalStateException("Body already in the world: " + body);

        body.inWorld = true;
        bodies.add(body);
    }

    /**
     * Takes a body out of the world (an object picked up): no longer stepped nor colliding, its state kept, its
     * contacts forgotten. Does nothing for a body not in the world.
     * @return whether the body was in the world
     */
    public boolean remove(ArcadeBody body) {
        if (body == null || body.world() != this || !body.inWorld)
            return false;

        bodies.remove(body);
        body.inWorld = false;
        body.contacts = 0;
        body.dropping = false;
        return true;
    }

    /** The bodies in the world, in the order they are stepped (read-only view). */
    public List<ArcadeBody> bodies() {
        return bodiesView;
    }

    // ---- Step ----

    /** Steps the world by the fixed duration of a tick of the engine of the thread ({@link GameTime#FixedDeltaTime()}). */
    public void step() {
        step(GameTime.FixedDeltaTime());
    }

    /**
     * Moves every body by this duration: call it with the same duration at each tick for a deterministic result.
     * @param seconds duration of the step (0 or more)
     */
    public void step(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A step lasts 0 seconds or more, got " + seconds);
        if (stepping)
            throw new IllegalStateException("Step of the world asked during its step (by its listener)");
        if (paused) {
            if (stepsAllowed == 0)
                return;
            --stepsAllowed;
        }

        stepping = true;
        try {
            for (int i = 0; i < bodies.size(); ++i) {
                ArcadeBody body = bodies.get(i);
                if (body.role() == EArcadeRole.ACTOR)
                    stepActor(body, seconds);
            }

            for (int i = 0; i < bodies.size(); ++i)
                updateContacts(bodies.get(i));

            events.dispatch(listener);
        } finally {
            events.clear();
            stepping = false;
        }
    }

    private void stepActor(ArcadeBody body, float seconds) {
        body.velocityX += gravityX * body.gravityScale * seconds;
        body.velocityY += gravityY * body.gravityScale * seconds;

        body.remainderX += body.velocityX * pixelsPerUnit * seconds;
        int moveX = Math.round(body.remainderX);
        body.remainderX -= moveX;
        if (!moveX(body, moveX) && body.velocityX != 0) {
            // Against what blocks it after its move (arrived exactly there, or already there): a hit now
            int sign = body.velocityX > 0 ? 1 : -1;
            if (gridBlocksX(body, sign))
                blockX(body, sign);
        }

        body.remainderY += body.velocityY * pixelsPerUnit * seconds;
        int moveY = Math.round(body.remainderY);
        body.remainderY -= moveY;
        if (!moveY(body, moveY) && body.velocityY != 0) {
            int sign = body.velocityY > 0 ? 1 : -1;
            if (gridBlocksY(body, sign))
                blockY(body, sign);
        }
    }

    // Moves the body pixel by pixel; returns whether it was blocked
    private boolean moveX(ArcadeBody body, int pixels) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            if (gridBlocksX(body, sign)) {
                blockX(body, sign);
                return true;
            }
            body.x += sign;
        }
        return false;
    }

    private boolean moveY(ArcadeBody body, int pixels) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            if (gridBlocksY(body, sign)) {
                blockY(body, sign);
                return true;
            }
            body.y += sign;
        }
        return false;
    }

    // The body is blocked toward sign: hit, remainder dropped, speed of the axis stopped or bounced
    private void blockX(ArcadeBody body, int sign) {
        hit(body, sign > 0 ? EArcadeSide.RIGHT : EArcadeSide.LEFT, body.velocityX);
        body.remainderX = 0;
        body.velocityX = body.speedAfterHit(body.velocityX);
    }

    private void blockY(ArcadeBody body, int sign) {
        hit(body, sign > 0 ? EArcadeSide.BOTTOM : EArcadeSide.TOP, body.velocityY);
        body.remainderY = 0;
        body.velocityY = body.speedAfterHit(body.velocityY);
    }

    // A hit on a side not touched at the end of the previous step becomes an event
    private void hit(ArcadeBody body, EArcadeSide side, float velocity) {
        if (!body.isTouching(side))
            events.hit(body, side, Math.abs(velocity), null, blockingColumn, blockingRow);
    }

    // ---- Contacts ----

    private void updateContacts(ArcadeBody body) {
        int contacts = 0;
        if (gridBlocksX(body, -1))
            contacts |= 1 << EArcadeSide.LEFT.ordinal();
        if (gridBlocksX(body, 1))
            contacts |= 1 << EArcadeSide.RIGHT.ordinal();
        if (gridBlocksY(body, -1))
            contacts |= 1 << EArcadeSide.TOP.ordinal();
        if (gridBlocksY(body, 1))
            contacts |= 1 << EArcadeSide.BOTTOM.ordinal();

        boolean wasOnGround = body.isOnGround();
        body.contacts = contacts;
        if (body.isOnGround() != wasOnGround)
            events.ground(body, !wasOnGround);

        // The drop ends when the body left the line of the one-way cells, or stands above none of them
        if (body.dropping && (body.y + body.height != body.dropLine || !oneWayUnder(body)))
            body.dropping = false;
    }

    // Called by ArcadeBody.dropThrough
    boolean startDropThrough(ArcadeBody body) {
        if (!oneWayUnder(body))
            return false;

        body.dropping = true;
        body.dropLine = body.y + body.height;
        return true;
    }

    // Whether a one-way cell starts just under the bottom of the body
    private boolean oneWayUnder(ArcadeBody body) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return false;

        int size = cells.cellSize();
        int entered = body.y + body.height - cells.originY();
        if (Math.floorMod(entered, size) != 0)
            return false;

        int row = Math.floorDiv(entered, size);
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size);
        int lastColumn = Math.floorDiv(body.x + body.width - 1 - cells.originX(), size);
        for (int column = firstColumn; column <= lastColumn; ++column) {
            if (cells.cell(column, row) == EArcadeCell.ONE_WAY)
                return true;
        }

        return false;
    }

    // ---- Grid ----

    // Whether a cell of the grid blocks a move of the body by one pixel toward sign on X. A cell blocks only the pixel
    // that enters it: a body already overlapping a cell (placed there by the game) gets out of it freely.
    private boolean gridBlocksX(ArcadeBody body, int sign) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return false;

        int size = cells.cellSize();
        // Column of pixels entered, relative to the grid
        int entered = (sign > 0 ? body.x + body.width : body.x - 1) - cells.originX();
        if (Math.floorMod(sign > 0 ? entered : entered + 1, size) != 0)
            return false;

        int column = Math.floorDiv(entered, size);
        int firstRow = Math.floorDiv(body.y - cells.originY(), size);
        int lastRow = Math.floorDiv(body.y + body.height - 1 - cells.originY(), size);
        for (int row = firstRow; row <= lastRow; ++row) {
            if (cells.cell(column, row) == EArcadeCell.SOLID)
                return blockedBy(column, row);
        }

        return false;
    }

    // Whether a cell of the grid blocks a move of the body by one pixel toward sign on Y (same rule as on X). A
    // one-way cell blocks only a body that goes down onto its top (its bottom on the top of the cell before the
    // pixel), unless the body drops through the one-way cells of that line.
    private boolean gridBlocksY(ArcadeBody body, int sign) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return false;

        int size = cells.cellSize();
        int entered = (sign > 0 ? body.y + body.height : body.y - 1) - cells.originY();
        if (Math.floorMod(sign > 0 ? entered : entered + 1, size) != 0)
            return false;

        int row = Math.floorDiv(entered, size);
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size);
        int lastColumn = Math.floorDiv(body.x + body.width - 1 - cells.originX(), size);
        boolean oneWayBlocks = sign > 0 && !(body.dropping && body.y + body.height == body.dropLine);
        for (int column = firstColumn; column <= lastColumn; ++column) {
            EArcadeCell kind = cells.cell(column, row);
            if (kind == EArcadeCell.SOLID || (oneWayBlocks && kind == EArcadeCell.ONE_WAY))
                return blockedBy(column, row);
        }

        return false;
    }

    private boolean blockedBy(int column, int row) {
        blockingColumn = column;
        blockingRow = row;
        return true;
    }

    // ---- Debug ----

    /** Whether {@link #debugDraw} draws (off by default; also switched by the command {@code physics draw}). */
    public boolean isDebugDrawEnabled() {
        return debugDrawEnabled;
    }

    public ArcadeWorld2D setDebugDrawEnabled(boolean enabled) {
        this.debugDrawEnabled = enabled;
        return this;
    }

    /**
     * Draws the bodies (box by role, sides in contact) and the blocking cells around them, in units of the game,
     * when {@link #isDebugDrawEnabled}: call it at each update after the step (the drawings last one frame). The
     * camera of the view shows units of the game.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (!debugDrawEnabled || draw == null || !draw.isEnabled())
            return;

        for (int i = 0; i < bodies.size(); ++i)
            debugDrawCells(draw, bodies.get(i));

        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            float left = body.x / pixelsPerUnit;
            float top = body.y / pixelsPerUnit;
            float right = (body.x + body.width) / pixelsPerUnit;
            float bottom = (body.y + body.height) / pixelsPerUnit;
            draw.rect(left, top, right - left, bottom - top, ACTOR_COLOR);

            if (body.isTouching(EArcadeSide.LEFT))
                draw.line(left, top, left, bottom, CONTACT_COLOR);
            if (body.isTouching(EArcadeSide.RIGHT))
                draw.line(right, top, right, bottom, CONTACT_COLOR);
            if (body.isTouching(EArcadeSide.TOP))
                draw.line(left, top, right, top, CONTACT_COLOR);
            if (body.isTouching(EArcadeSide.BOTTOM))
                draw.line(left, bottom, right, bottom, CONTACT_COLOR);
        }
    }

    // The blocking cells of the grid within one cell around the body
    private void debugDrawCells(DebugDraw2D draw, ArcadeBody body) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return;

        int size = cells.cellSize();
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size) - 1;
        int lastColumn = Math.floorDiv(body.x + body.width - 1 - cells.originX(), size) + 1;
        int firstRow = Math.floorDiv(body.y - cells.originY(), size) - 1;
        int lastRow = Math.floorDiv(body.y + body.height - 1 - cells.originY(), size) + 1;
        float unitSize = size / pixelsPerUnit;
        for (int row = firstRow; row <= lastRow; ++row) {
            for (int column = firstColumn; column <= lastColumn; ++column) {
                EArcadeCell kind = cells.cell(column, row);
                float left = (cells.originX() + column * size) / pixelsPerUnit;
                float top = (cells.originY() + row * size) / pixelsPerUnit;
                if (kind == EArcadeCell.SOLID)
                    draw.rect(left, top, unitSize, unitSize, SOLID_CELL_COLOR);
                else if (kind == EArcadeCell.ONE_WAY)
                    draw.line(left, top, left + unitSize, top, ONE_WAY_CELL_COLOR);
            }
        }
    }

    private JSONObject describe() {
        JSONObject data = new JSONObject()
                .put("name", name)
                .put("pixelsPerUnit", pixelsPerUnit)
                .put("gravity", new JSONArray().put(gravityX).put(gravityY))
                .put("bodies", bodies.size())
                .put("paused", paused)
                .put("stepsAllowed", stepsAllowed)
                .put("draw", debugDrawEnabled);
        if (grid != null) {
            data.put("grid", new JSONObject()
                    .put("type", grid.getClass().getSimpleName())
                    .put("cellSize", grid.cellSize())
                    .put("origin", new JSONArray().put(grid.originX()).put(grid.originY()))
                    .put("columns", grid.columns())
                    .put("rows", grid.rows()));
        }
        return data;
    }

    private JSONArray describeBodies() {
        JSONArray array = new JSONArray();
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            JSONArray contacts = new JSONArray();
            for (EArcadeSide side : EArcadeSide.values()) {
                if (body.isTouching(side))
                    contacts.put(side.name());
            }

            JSONObject data = new JSONObject()
                    .put("index", i)
                    .put("role", body.role().name())
                    .put("pixel", new JSONArray().put(body.x).put(body.y))
                    .put("position", new JSONArray().put(body.x()).put(body.y()))
                    .put("remainder", new JSONArray().put(body.remainderX).put(body.remainderY))
                    .put("pixelSize", new JSONArray().put(body.width).put(body.height))
                    .put("size", new JSONArray().put(body.width()).put(body.height()))
                    .put("velocity", new JSONArray().put(body.velocityX).put(body.velocityY))
                    .put("contacts", contacts)
                    .put("dropping", body.dropping)
                    .put("gravityScale", body.gravityScale)
                    .put("restitution", body.restitution)
                    .put("bounceThreshold", body.bounceThreshold);
            if (body.name() != null)
                data.put("name", body.name());
            array.put(data);
        }
        return array;
    }

    // The command physics reaches the members below through PhysicsAccess
    private static final class Access implements PhysicsAccess.IArcadeWorldAccess {
        @Override
        public JSONObject describe(ArcadeWorld2D world) { return world.describe(); }

        @Override
        public JSONArray describeBodies(ArcadeWorld2D world) { return world.describeBodies(); }

        @Override
        public void setPaused(ArcadeWorld2D world, boolean paused) {
            world.paused = paused;
            world.stepsAllowed = 0;
        }

        @Override
        public boolean isPaused(ArcadeWorld2D world) { return world.paused; }

        @Override
        public void allowSteps(ArcadeWorld2D world, int count) {
            if (count < 0)
                throw new IllegalArgumentException("Negative count of steps: " + count);
            world.stepsAllowed += count;
        }
    }
}
