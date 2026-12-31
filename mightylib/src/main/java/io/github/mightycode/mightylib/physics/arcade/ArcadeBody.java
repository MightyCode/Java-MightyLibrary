package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.Arrays;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * An axis-aligned box of an {@link ArcadeWorld2D}, created by its world: an actor moved by the physics
 * ({@link ArcadeWorld2D#createActor}) or a kinematic solid moved by the code ({@link ArcadeWorld2D#createKinematic}).
 * <p>
 * Its position is an integer number of physics pixels (top left corner, y grows downward) plus a remainder below one
 * pixel kept from step to step; its size is an integer number of physics pixels. Every value of the API is in units
 * of the game ({@code float}), converted by the pixels per unit of the world; {@link #pixelX()} and the other
 * {@code pixel} readers give the integer pixels, for a drawing at the pixel. Read and changed on the thread that steps
 * its world.
 * <p>
 * What blocks an actor is seen from the actor that moves or is pushed: another body B blocks it, carries it and
 * pushes it when its {@link #mask()} has one of the {@link #categories()} of B. A kinematic solid is {@code solid},
 * an actor is {@code actor} and sees {@code solid}: the actors cross one another, the solids stop them. The cells of
 * the grid always block.
 */
public final class ArcadeBody {
    private static final ArcadeBody[] NO_BODIES = new ArcadeBody[0];

    /** {@link #stepsSinceGround()} of a body that has not stood on the ground since it entered its world. */
    public static final int NEVER_ON_GROUND = Integer.MAX_VALUE;

    private final ArcadeWorld2D world;
    private final EArcadeRole role;
    boolean inWorld;
    // Among the bodies created of its world: since it entered it for the first time
    boolean counted;

    // Position and size in physics pixels, remainders in [-0.5, 0.5)
    int x;
    int y;
    int width;
    int height;
    float remainderX;
    float remainderY;
    // The position at the start of the last step, in physics pixels (remainder included): drawn from there
    float previousX;
    float previousY;
    // Where it was shown at the end of the last tick, in physics pixels (a speed without a steady count of steps)
    private float shownX;
    private float shownY;

    // Velocity in units per second
    float velocityX;
    float velocityY;

    float gravityScale;
    // Fastest speed downward of an actor, in units per second (infinite: none)
    float maxFallSpeed = Float.POSITIVE_INFINITY;
    // Multiplies the time of each step for this body alone
    private float timeScale = 1;
    float restitution;
    // Height of the steps an actor walks up and down, in physics pixels (0: none)
    int stepHeight;
    // Farthest shift of an actor around a corner above it, in physics pixels (0: none)
    int cornerCorrection;
    float bounceThreshold;

    private Object userData;
    private String name;

    // Whether its owner (the component of an entity) wants its events now, asked at each of them, null without owner
    // that listens; those kept until the owner reads them, null before the first
    BooleanSupplier eventsWanted;
    ArcadeEvents keptEvents;

    // Settings of the collisions between bodies: bits of CollisionCategories this body is, and sees as blocking
    int categories;
    int mask;
    boolean pushable;
    boolean incompressible;
    boolean oneWay;
    boolean passesOneWayCells;
    // Actor: takes the velocity of its carrier when it leaves it for the air
    boolean keepsCarrierVelocity;

    // Kinematic: displacement asked by moveBy or moveTo for the next step, in physics pixels
    float pendingX;
    float pendingY;
    // Kinematic: velocity of its last step, displacements asked included, 0 on an axis where it was stopped (units
    // per second)
    float movedVelocityX;
    float movedVelocityY;

    // Mark of the solver: an actor chose this body as its carrier in the step of this mark
    int riddenMark;

    // Place in the list of the bodies of the world (order of the steps and of the searches)
    int index;
    // Kinematic solid this body is attached to (an actor carried whatever its place, a solid moved with it), null for
    // none, and the bodies attached to this kinematic solid
    ArcadeBody attachedTo;
    ArcadeBody[] attached = NO_BODIES;
    int attachedCount;

    // Body this one rides during the current step (chosen at its start), null for none
    ArcadeBody carrier;
    // Velocity of the carrier of the last step, in units per second (0 without carrier)
    float carrierVelocityX;
    float carrierVelocityY;
    // Body under this one at the end of the last step, null for a cell or nothing
    ArcadeBody ground;

    // Sides touched at the end of the last step (bits of EArcadeSide ordinals)
    int contacts;
    // Steps since the last one that ended on the ground (0 on it, NEVER_ON_GROUND before the first in its world),
    // whether it left the ground rising, and the vertical velocity at the start of the current step (before gravity)
    int stepsSinceGround = NEVER_ON_GROUND;
    boolean leftGroundRising;
    float startVelocityY;
    // Whether the actor overlapped a solid cell of the grid at the end of the last step
    boolean embedded;
    // Drop through the one-way cells whose top is on the line dropLine (bottom of the body when asked)
    boolean dropGrid;
    int dropLine;
    // Drop through these one-way bodies, until it neither overlaps nor touches them
    ArcadeBody[] dropBodies = new ArcadeBody[2];
    int dropBodyCount;

    // Marks of the solver: moved by the current one-pixel move, checked by the current check (and its result)
    int moveMark;
    int checkMark;
    boolean checkResult;
    // Mark of the current search, to list a body once
    int searchMark;
    // Mark of the one-pixel move this kinematic solid makes, from its checks
    int leavingMark;

    // Cells of the spatial hash of the solver listing this body (columns and rows included), mark of its queries
    boolean inHash;
    int hashColumn0;
    int hashRow0;
    int hashColumn1;
    int hashRow1;
    int queryMark;

    // Zones of the world whose content lists this body, mark of the comparisons of ArcadeZones
    int zoneCount;
    int zoneMark;
    // The reading of the zones after which it was put in the world (ArcadeZones)
    long addedAtReading;

    ArcadeBody(ArcadeWorld2D world, EArcadeRole role, float x, float y, float width, float height) {
        this.world = world;
        this.role = role;
        this.gravityScale = role == EArcadeRole.ACTOR ? 1 : 0;
        this.categories = role == EArcadeRole.KINEMATIC ? CollisionCategories.SOLID_BIT
                : CollisionCategories.ACTOR_BIT;
        this.mask = CollisionCategories.SOLID_BIT;
        setSize(width, height);
        setPosition(x, y);
    }

    /** The world that created this body (it keeps it even while removed from it). */
    public ArcadeWorld2D world() {
        return world;
    }

    public EArcadeRole role() {
        return role;
    }

    /** Whether the body is in its world (stepped, colliding), false after {@link ArcadeWorld2D#remove}. */
    public boolean isInWorld() {
        return inWorld;
    }

    // ---- Position and size ----

    /** Left side, in units, remainder included. */
    public float x() {
        return (x + remainderX) / world.pixelsPerUnit();
    }

    /** Top side, in units, remainder included. */
    public float y() {
        return (y + remainderY) / world.pixelsPerUnit();
    }

    /** Width in units (its pixel width divided by the pixels per unit). */
    public float width() {
        return width / world.pixelsPerUnit();
    }

    /** Height in units (its pixel height divided by the pixels per unit). */
    public float height() {
        return height / world.pixelsPerUnit();
    }

    /** Left side, in physics pixels. */
    public int pixelX() {
        return x;
    }

    /** Top side, in physics pixels. */
    public int pixelY() {
        return y;
    }

    public int pixelWidth() {
        return width;
    }

    public int pixelHeight() {
        return height;
    }

    /** Part of the horizontal position below one pixel, in physics pixels, in [-0.5, 0.5). */
    public float remainderX() {
        return remainderX;
    }

    /** Part of the vertical position below one pixel, in physics pixels, in [-0.5, 0.5). */
    public float remainderY() {
        return remainderY;
    }

    /**
     * The top left corner drawn by the frame drawn now, in units: between its position at the start of the last step
     * and its position, by the fraction of its world ({@link ArcadeWorld2D#drawFraction()}); its position outside of
     * a frame or when the interpolation is off. For a game that draws the body itself; no allocation; on the thread
     * of the engine. The rules of the game (collisions, scripts) read {@link #x()} and {@link #y()}.
     * @return out
     */
    public Vector2f drawPosition(Vector2f out) {
        float fraction = world.drawFraction();
        float ppu = world.pixelsPerUnit();
        float currentX = x + remainderX;
        float currentY = y + remainderY;
        if (world.isDrawnUneven()) {
            float toX = previousX + (currentX - previousX) * world.sampled();
            float toY = previousY + (currentY - previousY) * world.sampled();
            return out.set((shownX + (toX - shownX) * fraction) / ppu, (shownY + (toY - shownY) * fraction) / ppu);
        }
        return out.set((previousX + (currentX - previousX) * fraction) / ppu,
                (previousY + (currentY - previousY) * fraction) / ppu);
    }

    /**
     * The top left corner the frames of this tick move toward, in units: its position at the normal speed; in a slow
     * motion of its world, where a step comes every few ticks, a part of the way of the last step that moves on evenly
     * at each tick. For what follows the body tick after tick (a smoothed camera); the rules of the game read
     * {@link #x()} and {@link #y()}. No allocation; on the thread of the engine.
     * @return out
     */
    public Vector2f steadyPosition(Vector2f out) {
        float part = world.isUneven() ? world.sampled() : world.steadyFraction();
        float currentX = x + remainderX;
        float currentY = y + remainderY;
        if (part < 1f) {
            currentX = previousX + (currentX - previousX) * part;
            currentY = previousY + (currentY - previousY) * part;
        }
        return out.set(currentX / world.pixelsPerUnit(), currentY / world.pixelsPerUnit());
    }

    /**
     * Its center, for a camera or a sound that follows it: at the tick, as drawn by each frame and evenly in a slow
     * motion. A new object, to keep.
     */
    public ITarget2D centerTarget() {
        return new CenterTarget(this);
    }

    private static final class CenterTarget implements ITarget2D {
        private final ArcadeBody body;

        private CenterTarget(ArcadeBody body) {
            this.body = body;
        }

        @Override
        public void position(Vector2f out) {
            out.set(body.x(), body.y());
            center(out);
        }

        @Override
        public void drawPosition(Vector2f out) {
            center(body.drawPosition(out));
        }

        @Override
        public void steadyPosition(Vector2f out) {
            center(body.steadyPosition(out));
        }

        private void center(Vector2f corner) {
            corner.add(body.width() * 0.5f, body.height() * 0.5f);
        }
    }

    /**
     * Draws the body at its position from now on, without coming from where it was (a teleport not done by
     * {@link #setPosition}, which already does it).
     */
    public ArcadeBody resetInterpolation() {
        previousX = shownX = x + remainderX;
        previousY = shownY = y + remainderY;
        return this;
    }

    // Before a step: the state drawn from
    void keepPreviousPosition() {
        previousX = x + remainderX;
        previousY = y + remainderY;
    }

    // Before the steps of a tick: where it was shown, this part of its last step; the state drawn from when asked
    void keepShownPosition(float fraction, boolean asPrevious) {
        shownX = previousX + (x + remainderX - previousX) * fraction;
        shownY = previousY + (y + remainderY - previousY) * fraction;
        if (asPrevious) {
            previousX = shownX;
            previousY = shownY;
        }
    }

    /**
     * Places the top left corner, in units, without any collision (a teleport: the game places the body where it
     * fits, drawn there at once: {@link #resetInterpolation()}). The nearest pixel becomes the position, the rest the
     * remainder. The kinematic solids attached to this one ({@link #attachTo}) are placed with it. The velocity of what
     * carried it ({@link #carrierVelocityX()}) is forgotten.
     */
    public ArcadeBody setPosition(float x, float y) {
        float ppu = world.pixelsPerUnit();
        float pixelX = x * ppu;
        float pixelY = y * ppu;
        if (!Float.isFinite(pixelX) || !Float.isFinite(pixelY))
            throw new IllegalArgumentException("Position not finite: " + x + ", " + y);

        int fromX = this.x;
        int fromY = this.y;
        this.x = Math.round(pixelX);
        this.y = Math.round(pixelY);
        this.remainderX = pixelX - this.x;
        this.remainderY = pixelY - this.y;
        forgetCarrierVelocity();
        if (inWorld)
            world.solver().moved(this);
        for (int i = 0; i < attachedCount; ++i) {
            if (attached[i].role == EArcadeRole.KINEMATIC)
                attached[i].shiftBy(this.x - fromX, this.y - fromY);
        }
        return resetInterpolation();
    }

    // A solid placed with the one it is attached to, in physics pixels
    private void shiftBy(int dx, int dy) {
        x += dx;
        y += dy;
        if (inWorld)
            world.solver().moved(this);
        resetInterpolation();
    }

    /**
     * Changes the size, in units, without any collision; the top left corner stays. Each side is rounded to the
     * nearest pixel.
     * @throws IllegalArgumentException if a side is below one pixel
     */
    public ArcadeBody setSize(float width, float height) {
        float ppu = world.pixelsPerUnit();
        int pixelWidth = Math.round(width * ppu);
        int pixelHeight = Math.round(height * ppu);
        if (!(width * ppu >= 0.5f) || !(height * ppu >= 0.5f) || pixelWidth < 1 || pixelHeight < 1)
            throw new IllegalArgumentException("A body is at least one pixel wide and high, got " + width + " x "
                    + height + " units (" + ppu + " pixels per unit)");

        this.width = pixelWidth;
        this.height = pixelHeight;
        if (inWorld)
            world.solver().moved(this);
        return this;
    }

    /**
     * Kinematic solid: moves by this displacement, in units, at the next step, pushing and carrying the actors
     * (added to its velocity and to the other displacements asked before the step).
     * @throws IllegalStateException for an actor (moved by the physics)
     */
    public ArcadeBody moveBy(float dx, float dy) {
        requireKinematic("moveBy");
        if (attachedTo != null)
            return this;
        float ppu = world.pixelsPerUnit();
        pendingX += dx * ppu;
        pendingY += dy * ppu;
        return this;
    }

    /**
     * Kinematic solid: moves to this top left corner, in units, at the next step, pushing and carrying the actors
     * (a path given by the code: a moving platform). Replaces the displacements asked before the step.
     * @throws IllegalStateException for an actor (moved by the physics)
     */
    public ArcadeBody moveTo(float x, float y) {
        requireKinematic("moveTo");
        if (attachedTo != null)
            return this;
        float ppu = world.pixelsPerUnit();
        pendingX = x * ppu - (this.x + remainderX);
        pendingY = y * ppu - (this.y + remainderY);
        return this;
    }

    /**
     * Actor: moves now by this displacement, in units, x then y, pixel by pixel as in a step: what its mask sees
     * stops it, the pushable bodies in front are pushed, its riders carried, the cells of the grid block. Its velocity
     * stays and no hit is reported; its contacts are those of the last step until the next one. For the moves the
     * code gives (a patrol) rather than a velocity.
     *
     * @return whether something stopped it on an axis
     * @throws IllegalStateException for a kinematic solid ({@link #moveBy}), or a body out of its world
     */
    public boolean move(float dx, float dy) {
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("move moves an actor, not a kinematic solid (moveBy): " + this);
        if (!inWorld)
            throw new IllegalStateException("move of a body out of its world: " + this);
        if (world.isStepping())
            throw new IllegalStateException("move during the step of its world (by its listener): " + this);
        if (!Float.isFinite(dx) || !Float.isFinite(dy))
            throw new IllegalArgumentException("Move not finite: " + dx + ", " + dy);
        return world.solver().move(this, dx, dy);
    }

    private void requireKinematic(String method) {
        if (role != EArcadeRole.KINEMATIC)
            throw new IllegalStateException(method + " moves a kinematic solid, not an actor: " + this);
    }

    // ---- Velocity ----

    /** Horizontal velocity, in units per second. */
    public float velocityX() {
        return velocityX;
    }

    /** Vertical velocity, in units per second (positive downward). */
    public float velocityY() {
        return velocityY;
    }

    /** Sets the velocity, in units per second (y positive downward). */
    public ArcadeBody setVelocity(float velocityX, float velocityY) {
        this.velocityX = velocityX;
        this.velocityY = velocityY;
        return this;
    }

    public ArcadeBody setVelocityX(float velocityX) {
        this.velocityX = velocityX;
        return this;
    }

    public ArcadeBody setVelocityY(float velocityY) {
        this.velocityY = velocityY;
        return this;
    }

    /** Adds to the velocity, in units per second (a knockback, a jump); the game caps its speeds if it wants to. */
    public ArcadeBody impulse(float velocityX, float velocityY) {
        this.velocityX += velocityX;
        this.velocityY += velocityY;
        return this;
    }

    /**
     * Horizontal velocity of what carried the actor during the last step, in units per second: the moving platform or
     * the crate it stood on, the solid it is attached to, and what carried that one. Displacements asked by
     * {@link #moveTo} and {@link #moveBy} count, not a {@link #setPosition}. 0 when nothing carried it. Still given
     * after the step in which the actor jumps off, 0 after the next one.
     */
    public float carrierVelocityX() {
        return carrierVelocityX;
    }

    /** Vertical velocity of what carried the actor during the last step, as {@link #carrierVelocityX()}. */
    public float carrierVelocityY() {
        return carrierVelocityY;
    }

    // ---- Settings ----

    /** Factor of the gravity of the world on this body: 1 by default, 0 for a flying body. */
    public float gravityScale() {
        return gravityScale;
    }

    public ArcadeBody setGravityScale(float gravityScale) {
        this.gravityScale = gravityScale;
        return this;
    }

    /** The speed of the time of this body alone, 1 by default ({@link #setTimeScale}). */
    public float timeScale() {
        return timeScale;
    }

    /**
     * Slows down or speeds up this body alone: its velocity and its gravity act over the time of the step times this
     * scale, so an actor at 0.5 follows about the same path in twice the time. At 0 it no longer moves by itself (its
     * velocity is kept), while a solid still pushes and carries it. An {@link ArcadeRouteMover} follows it too;
     * {@link #moveTo} and {@link #move} are not scaled.
     * @param scale 0 or more
     * @throws IllegalArgumentException when negative or not finite
     */
    public ArcadeBody setTimeScale(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("The time scale of a body is 0 or more, got " + scale);
        timeScale = scale;
        return this;
    }

    /** Fastest speed of the actor downward, in units per second (infinite by default: no limit). */
    public float maxFallSpeed() {
        return maxFallSpeed;
    }

    /**
     * Sets the fastest speed of an actor downward: at each step, after the gravity, a faster fall is brought back to
     * it, whatever made it (the gravity, {@link #setVelocity}, {@link #impulse}). The speeds upward and along x are
     * not limited, nor is {@link #move}.
     * @param speed in units per second, {@link Float#POSITIVE_INFINITY} (the default) for no limit
     * @throws IllegalArgumentException for a speed below 0 or not a number
     * @throws IllegalStateException for a kinematic solid
     */
    public ArcadeBody setMaxFallSpeed(float speed) {
        if (!(speed >= 0))
            throw new IllegalArgumentException("The fastest fall is 0 or more, got " + speed);
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("Only an actor has a fastest fall: " + this);
        maxFallSpeed = speed;
        return this;
    }

    /** Whether the actor takes the velocity of what carried it when it leaves it (false by default). */
    public boolean keepsCarrierVelocity() {
        return keepsCarrierVelocity;
    }

    /**
     * Sets whether an actor that leaves what carries it for the air (a jump off a moving platform, its edge, a
     * {@link #detach}) goes on at that speed: {@link #carrierVelocityX()} is added to its velocity once, at the start
     * of the next step, and {@link #carrierVelocityY()} if it goes up (a jump is higher from a rising platform, never
     * lower from one that goes down). Nothing when it steps onto the ground or onto another body. A game that sets the
     * velocity along x at each tick replaces it: it reads {@link #carrierVelocityX()} at the jump and adds it itself.
     * @throws IllegalStateException for a kinematic solid
     */
    public ArcadeBody setKeepsCarrierVelocity(boolean keeps) {
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("Only an actor is carried: " + this);
        keepsCarrierVelocity = keeps;
        return this;
    }

    /** Height of the steps the actor walks up and down without leaving the ground, in units (0 by default). */
    public float stepHeight() {
        return stepHeight / world.pixelsPerUnit();
    }

    /**
     * Sets the height of the steps an actor walks up and down along x, rounded to the physics pixels: blocked on the
     * ground by an edge of this height at most (a pixel stair, a low solid), it goes up onto it if the room above it
     * and the place beside it are free; walking off a step of this height at most, it stays on the ground. No hit
     * and no ground event, its speed along x kept. Not when it rises (a jump, a {@link #move} upward), drops through
     * or is moved by a solid.
     * @param height in units, 0 (the default) for none
     * @throws IllegalArgumentException for a height below 0 or not finite
     * @throws IllegalStateException for a kinematic solid
     */
    public ArcadeBody setStepHeight(float height) {
        if (!(height >= 0) || Float.isInfinite(height))
            throw new IllegalArgumentException("The step height is 0 or more, got " + height);
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("Only an actor walks up steps: " + this);
        long pixels = Math.round((double) (height * world.pixelsPerUnit()));
        if (pixels > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Step height too large: " + height);
        stepHeight = (int) pixels;
        return this;
    }

    /** Farthest shift of the actor around a corner that stops its rise, in units (0 by default). */
    public float cornerCorrection() {
        return cornerCorrection / world.pixelsPerUnit();
    }

    /**
     * Sets how far an actor slides along x around a corner that stops it going up, rounded to the physics pixels: a
     * jump whose head hits the edge of a tile by this distance at most goes on beside it. It takes the shortest free
     * way, never against its speed along x (at rest, either side). No hit event, its velocity kept. Not when it is
     * moved by a solid, nor when something it carries is what stops it.
     * @param distance in units, 0 (the default) for none
     * @throws IllegalArgumentException for a distance below 0 or not finite
     * @throws IllegalStateException for a kinematic solid
     */
    public ArcadeBody setCornerCorrection(float distance) {
        if (!(distance >= 0) || Float.isInfinite(distance))
            throw new IllegalArgumentException("The corner correction is 0 or more, got " + distance);
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("Only an actor slides around corners: " + this);
        long pixels = Math.round((double) (distance * world.pixelsPerUnit()));
        if (pixels > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Corner correction too large: " + distance);
        cornerCorrection = (int) pixels;
        return this;
    }

    /** Part of the speed kept, reversed, when the body hits something: 0 (the default) stops it. */
    public float restitution() {
        return restitution;
    }

    /** Speed under which a hit stops the body instead of bouncing it, in units per second. */
    public float bounceThreshold() {
        return bounceThreshold;
    }

    /**
     * A hit at a speed of at least {@code threshold} (units per second) reverses the speed of its axis times
     * {@code restitution}; a slower hit stops the axis.
     */
    public ArcadeBody setRestitution(float restitution, float threshold) {
        if (restitution < 0 || threshold < 0)
            throw new IllegalArgumentException("Negative restitution or threshold: " + restitution + ", " + threshold);

        this.restitution = restitution;
        this.bounceThreshold = threshold;
        return this;
    }

    /**
     * Whether a kinematic solid that pushes this actor against something it cannot cross stops (true), or goes on
     * through the actor, which is crushed ({@link IArcadeListener#onCrush}, false, the default).
     */
    public boolean isIncompressible() {
        return incompressible;
    }

    public ArcadeBody setIncompressible(boolean incompressible) {
        this.incompressible = incompressible;
        return this;
    }

    /**
     * The bits of the categories of collision of this body ({@link CollisionCategories}): an actor whose mask has
     * one of them is blocked by it, stands on it and is pushed by it. {@code solid} by default for a kinematic
     * solid, {@code actor} for an actor (a crate the player stands on adds {@code solid}).
     */
    public int categories() {
        return categories;
    }

    /** Sets the bits of the categories of this body; 0: it blocks no actor (a grating). */
    public ArcadeBody setCategories(int categories) {
        this.categories = categories;
        return this;
    }

    /** Whether this body is in all the categories of these bits. */
    public boolean inCategories(int bits) {
        return (categories & bits) == bits;
    }

    /**
     * The bits of the categories that block this actor, carry it and push it: {@code solid} by default. The mask of
     * a kinematic solid has no effect: nothing blocks it.
     */
    public int mask() {
        return mask;
    }

    /** Sets the bits of the categories this actor sees; 0: only the cells of the grid block it (a ghost). */
    public ArcadeBody setMask(int mask) {
        this.mask = mask;
        return this;
    }

    // Whether this actor sees that body (blocked, carried, pushed by it)
    boolean sees(ArcadeBody other) {
        return (mask & other.categories) != 0;
    }

    /**
     * Whether an actor that walks into this blocking actor pushes it (a crate): the pusher and everything in front of
     * it move by the same pixel, or nothing does (a wall in front stops them all). Pushed sideways only: an actor
     * stands on a pushable body and is stopped under it. False by default.
     */
    public boolean isPushable() {
        return pushable;
    }

    /**
     * Sets whether the actors push this body; true also adds {@code solid} to its categories, so that the actors
     * see it.
     */
    public ArcadeBody setPushable(boolean pushable) {
        this.pushable = pushable;
        if (pushable)
            categories |= CollisionCategories.SOLID_BIT;
        return this;
    }

    /**
     * Whether the body blocks the actors only from above: they go up through it, stand on it (carried when it moves)
     * and {@link #dropThrough} it, like a one-way cell; only the actors whose mask has one of its categories. False
     * by default.
     */
    public boolean isOneWay() {
        return oneWay;
    }

    /** Sets whether the body blocks from above only; true also adds {@code solid} to its categories. */
    public ArcadeBody setOneWay(boolean oneWay) {
        this.oneWay = oneWay;
        if (oneWay)
            categories |= CollisionCategories.SOLID_BIT;
        return this;
    }

    /**
     * Whether the body always goes through the one-way cells of the grid (a ghost, an enemy that ignores the
     * platforms), as if it dropped through them at each step. False by default.
     */
    public boolean passesOneWayCells() {
        return passesOneWayCells;
    }

    /** Sets whether the body always goes through the one-way cells of the grid; see {@link #passesOneWayCells()}. */
    public ArcadeBody setPassesOneWayCells(boolean passes) {
        this.passesOneWayCells = passes;
        return this;
    }

    // ---- Attachment ----

    /**
     * Attaches this body to a kinematic solid.
     * <p>
     * An actor is carried by each move of the solid wherever the actor is (a climber on a moving grating, a rider
     * held), instead of the body it stands on. Carried only where it fits: a wall stops it, the solid goes on. The
     * actor still moves by its own velocity (a climber sets its gravity scale to 0).
     * <p>
     * A kinematic solid becomes a part of that solid, at its place now (a door or a platform made of several boxes):
     * both move together, pixel by pixel, pushing and carrying the actors as one; an incompressible actor stops both.
     * The part has no move of its own: its velocity, {@link #moveBy} and {@link #moveTo} do nothing while it is
     * attached. {@link #setPosition} still changes its place from the solid.
     * <p>
     * Kept while one of them is removed from the world (moved again once both are back): a part stays there, still and
     * solid, when its solid alone is removed.
     * @param solid a kinematic solid of the same world, replaces the previous attachment
     * @throws IllegalArgumentException for a body of another world, an actor, or itself; for a kinematic solid, a
     *                                  solid that is a part itself
     * @throws IllegalStateException if this body is a kinematic solid that has parts
     */
    public ArcadeBody attachTo(ArcadeBody solid) {
        Objects.requireNonNull(solid, "solid");
        if (solid.world != world || solid == this || solid.role != EArcadeRole.KINEMATIC)
            throw new IllegalArgumentException("A body is attached to a kinematic solid of its world, not " + solid);
        if (role == EArcadeRole.KINEMATIC) {
            // One level: a set is a solid and its parts
            if (solid.attachedTo != null)
                throw new IllegalArgumentException("Attached to " + solid + ", itself a part of " + solid.attachedTo);
            for (int i = 0; i < attachedCount; ++i) {
                if (attached[i].role == EArcadeRole.KINEMATIC)
                    throw new IllegalStateException("A solid with parts is not attached: " + this);
            }
        }

        detach();
        if (solid.attachedCount == solid.attached.length)
            solid.attached = Arrays.copyOf(solid.attached, Math.max(2, solid.attachedCount * 2));
        solid.attached[solid.attachedCount++] = this;
        attachedTo = solid;
        // A part asks for no move: nothing left to add once detached
        pendingX = 0;
        pendingY = 0;
        return this;
    }

    /** Ends the attachment of {@link #attachTo}; does nothing if the body is not attached. */
    public ArcadeBody detach() {
        ArcadeBody solid = attachedTo;
        if (solid == null)
            return this;

        for (int i = 0; i < solid.attachedCount; ++i) {
            if (solid.attached[i] == this) {
                System.arraycopy(solid.attached, i + 1, solid.attached, i, solid.attachedCount - i - 1);
                solid.attached[--solid.attachedCount] = null;
                break;
            }
        }
        attachedTo = null;
        return this;
    }

    /** The kinematic solid this body is attached to, {@code null} for none. */
    public ArcadeBody attachedTo() {
        return attachedTo;
    }

    // The solid a part belongs to, the body itself otherwise (an actor attached is carried, not a part)
    ArcadeBody wholeSolid() {
        return role == EArcadeRole.KINEMATIC && attachedTo != null ? attachedTo : this;
    }

    /** Object of the game attached to this body (its entity), {@code null} by default. */
    public Object userData() {
        return userData;
    }

    public ArcadeBody setUserData(Object userData) {
        this.userData = userData;
        return this;
    }

    /** Name shown by the debug tools (command physics), {@code null} by default. */
    public String name() {
        return name;
    }

    public ArcadeBody setName(String name) {
        this.name = name;
        return this;
    }

    // ---- Contacts ----

    /**
     * Whether this side touched something that blocks it at the end of the last step (a cell, a body), probed one
     * pixel away; false for a body not in its world. A step that an actor on the ground walks up
     * ({@link #setStepHeight}) does not block it. Not updated by {@link #setPosition} until the next step.
     */
    public boolean isTouching(EArcadeSide side) {
        return (contacts & (1 << side.ordinal())) != 0;
    }

    /** Whether the body stands on something at the end of the last step ({@link #isTouching} its bottom). */
    public boolean isOnGround() {
        return isTouching(EArcadeSide.BOTTOM);
    }

    /** Whether the top of the body touches something at the end of the last step. */
    public boolean isOnCeiling() {
        return isTouching(EArcadeSide.TOP);
    }

    /**
     * Whether the left or right side of the body touches something that blocks it at the end of the last step: not a
     * step it walks up ({@link #isTouching}).
     */
    public boolean isOnWall() {
        return isTouching(EArcadeSide.LEFT) || isTouching(EArcadeSide.RIGHT);
    }

    /**
     * The body this one stands on at the end of the last step (a moving platform, a crate), {@code null} when it
     * stands on a cell of the grid or on nothing.
     */
    public ArcadeBody ground() {
        return ground;
    }

    /**
     * The steps of its world since the last one that ended with the body on the ground ({@link #isOnGround}): 0 on
     * it, 1 after the first step in the air, and so on (a grace time after leaving an edge, counted in game time: two
     * steps per tick at double speed). {@link #NEVER_ON_GROUND} for a body that has not stood on the ground since it
     * entered its world, a kinematic solid, or a body not in its world.
     */
    public int stepsSinceGround() {
        return stepsSinceGround;
    }

    /**
     * Whether the body left the ground rising: its vertical velocity went up at the start of the step that ended it
     * in the air (a jump, a bounce), before gravity. False on the ground, and when it left by falling (from an edge,
     * through a one-way platform, when what it stood on moved away).
     */
    public boolean leftGroundRising() {
        return leftGroundRising;
    }

    /**
     * Whether the actor is caught in the grid at the end of the last step: its box overlaps a solid cell or a box of
     * one, the rule of {@link ArcadeWorld2D#fits(ArcadeBody)} ({@link EArcadeCell#ONE_WAY} cells and the bodies do not
     * count). The cause is not known: the grid changed under it (a tile set, a cutout zone moved, switched off or
     * resized), or the game placed it there ({@link #setPosition}, {@link #setSize}, created in a wall). An actor
     * caught still moves through what it overlaps and stops at the next edge; what to do of it is up to the game
     * ({@link IArcadeListener#onEmbed}, {@link ArcadeWorld2D#findFreePlace}). Not updated by a move between two steps
     * ({@link ArcadeWorld2D#fits(ArcadeBody)} and {@link ArcadeWorld2D#embeddedBodies} tell it at once, from the
     * grid). Always false for a kinematic solid, a body out of its world, and an actor covering more than
     * {@link ArcadeWorld2D#MAX_FIT_CELLS} cells (not tested).
     */
    public boolean isEmbedded() {
        return embedded;
    }

    /**
     * Whether this side (left or right) touches something that blocks the body at the end of the last step: not a
     * step it walks up ({@link #isTouching}).
     * @throws IllegalArgumentException for the top or the bottom
     */
    public boolean isOnWall(EArcadeSide side) {
        if (side != EArcadeSide.LEFT && side != EArcadeSide.RIGHT)
            throw new IllegalArgumentException("A wall is on the left or the right, not " + side);

        return isTouching(side);
    }

    /**
     * Whether the ground goes on past this side (left or right) of an actor that stands on it: something it would
     * stand on (a solid or one-way cell, a body its mask sees) under the pixel just beside its feet, or higher or
     * lower within its {@link #stepHeight()}. False at an edge: a walker turns back there. Read now, where the body is, on the
     * thread of the steps; a wall on this side is told by {@link #isOnWall(EArcadeSide)}. In the air, mostly false
     * (ask {@link #isOnGround()} first); always false for a kinematic solid or a body not in its world.
     * @throws IllegalArgumentException for the top or the bottom
     */
    public boolean hasGroundAhead(EArcadeSide side) {
        if (side != EArcadeSide.LEFT && side != EArcadeSide.RIGHT)
            throw new IllegalArgumentException("The ground goes on to the left or the right, not " + side);

        return inWorld && role == EArcadeRole.ACTOR
                && world.solver().hasGroundAhead(this, side == EArcadeSide.RIGHT ? 1 : -1);
    }

    /**
     * Lets the body fall through the one-way cells and bodies it stands on now (a drop asked by the player): the cells
     * no longer block it until it left their top line, the bodies until it neither overlaps nor touches them. Does
     * nothing if it stands on nothing one-way (on a solid cell, in the air) or is not in its world.
     * @return whether the body stands on something one-way, by one pixel at least: held by a solid one too, it falls
     * once it is over the one-way part alone
     */
    public boolean dropThrough() {
        return inWorld && world.solver().startDropThrough(this);
    }

    /** Whether the body drops through the one-way cells or bodies it stood on ({@link #dropThrough}). */
    public boolean isDroppingThrough() {
        return dropGrid || dropBodyCount > 0;
    }

    // Whether this body drops through that one-way body
    boolean ignores(ArcadeBody other) {
        for (int i = 0; i < dropBodyCount; ++i) {
            if (dropBodies[i] == other)
                return true;
        }
        return false;
    }

    void forgetContacts() {
        contacts = 0;
        stepsSinceGround = NEVER_ON_GROUND;
        leftGroundRising = false;
        embedded = false;
        ground = null;
        carrier = null;
        forgetCarrierVelocity();
        dropGrid = false;
        Arrays.fill(dropBodies, 0, dropBodyCount, null);
        dropBodyCount = 0;
    }

    private void forgetCarrierVelocity() {
        carrierVelocityX = 0;
        carrierVelocityY = 0;
    }

    // ---- Physics ----

    // Speed of an axis after a hit at this speed
    float speedAfterHit(float speed) {
        if (restitution > 0 && Math.abs(speed) >= bounceThreshold)
            return -speed * restitution;

        return 0;
    }

    @Override
    public String toString() {
        return (name == null ? "" : name + " ") + role + " (" + x + ", " + y + ", " + width + " x " + height + " px)";
    }
}
