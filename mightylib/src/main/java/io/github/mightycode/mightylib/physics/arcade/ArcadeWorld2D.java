package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.main.utils.GameTime;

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
 */
public final class ArcadeWorld2D {
    private final List<ArcadeBody> bodies;
    private final List<ArcadeBody> bodiesView;

    private float pixelsPerUnit;
    private float gravityX;
    private float gravityY;
    private IArcadeGrid grid;
    private int createdBodies;

    public ArcadeWorld2D() {
        bodies = new ArrayList<>();
        bodiesView = Collections.unmodifiableList(bodies);
        pixelsPerUnit = 1;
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

        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body.role() == EArcadeRole.ACTOR)
                stepActor(body, seconds);
        }
    }

    private void stepActor(ArcadeBody body, float seconds) {
        body.velocityX += gravityX * body.gravityScale * seconds;
        body.velocityY += gravityY * body.gravityScale * seconds;

        body.remainderX += body.velocityX * pixelsPerUnit * seconds;
        int moveX = Math.round(body.remainderX);
        if (moveX != 0) {
            body.remainderX -= moveX;
            moveX(body, moveX);
        }

        body.remainderY += body.velocityY * pixelsPerUnit * seconds;
        int moveY = Math.round(body.remainderY);
        if (moveY != 0) {
            body.remainderY -= moveY;
            moveY(body, moveY);
        }
    }

    private void moveX(ArcadeBody body, int pixels) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            if (gridBlocksX(body, sign)) {
                body.remainderX = 0;
                body.velocityX = body.speedAfterHit(body.velocityX);
                return;
            }
            body.x += sign;
        }
    }

    private void moveY(ArcadeBody body, int pixels) {
        int sign = Integer.signum(pixels);
        for (int left = pixels; left != 0; left -= sign) {
            if (gridBlocksY(body, sign)) {
                body.remainderY = 0;
                body.velocityY = body.speedAfterHit(body.velocityY);
                return;
            }
            body.y += sign;
        }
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
                return true;
        }

        return false;
    }

    // Whether a cell of the grid blocks a move of the body by one pixel toward sign on Y (same rule as on X)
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
        for (int column = firstColumn; column <= lastColumn; ++column) {
            if (cells.cell(column, row) == EArcadeCell.SOLID)
                return true;
        }

        return false;
    }
}
