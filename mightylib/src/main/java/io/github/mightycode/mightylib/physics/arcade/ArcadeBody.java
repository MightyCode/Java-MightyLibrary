package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.Objects;

/**
 * An axis-aligned box of an {@link ArcadeWorld2D}, created by its world: an actor moved by the physics
 * ({@link ArcadeWorld2D#createActor}) or a kinematic solid moved by the code ({@link ArcadeWorld2D#createKinematic}).
 * <p>
 * Its position is an integer number of physics pixels (top left corner, y grows downward) plus a remainder below one
 * pixel kept from step to step; its size is an integer number of physics pixels. Every value of the API is in units
 * of the game ({@code float}), converted by the pixels per unit of the world; {@link #pixelX()} and the other
 * {@code pixel} readers give the integer pixels, for a drawing at the pixel. Read and changed on the thread that steps
 * its world.
 */
public final class ArcadeBody {
    private static final ArcadeBody[] NO_BODIES = new ArcadeBody[0];

    private final ArcadeWorld2D world;
    private final EArcadeRole role;
    boolean inWorld;

    // Position and size in physics pixels, remainders in [-0.5, 0.5)
    int x;
    int y;
    int width;
    int height;
    float remainderX;
    float remainderY;

    // Velocity in units per second
    float velocityX;
    float velocityY;

    float gravityScale;
    float restitution;
    float bounceThreshold;

    private Object userData;
    private String name;

    // Settings of the collisions between bodies
    boolean blocksActors;
    boolean pushable;
    boolean incompressible;
    boolean oneWay;

    // Kinematic: displacement asked by moveBy or moveTo for the next step, in physics pixels
    float pendingX;
    float pendingY;

    // Place in the list of the bodies of the world (order of the steps and of the searches)
    int index;
    // Kinematic solid this actor is attached to (carried whatever its place), null for none, and the actors attached
    // to this kinematic solid
    ArcadeBody attachedTo;
    ArcadeBody[] attached = NO_BODIES;
    int attachedCount;

    // Body this one rides during the current step (chosen at its start), null for none
    ArcadeBody carrier;
    // Body under this one at the end of the last step, null for a cell or nothing
    ArcadeBody ground;

    // Sides touched at the end of the last step (bits of EArcadeSide ordinals)
    int contacts;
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

    // Cells of the spatial hash of the solver listing this body (columns and rows included), mark of its queries
    boolean inHash;
    int hashColumn0;
    int hashRow0;
    int hashColumn1;
    int hashRow1;
    int queryMark;

    ArcadeBody(ArcadeWorld2D world, EArcadeRole role, float x, float y, float width, float height) {
        this.world = world;
        this.role = role;
        this.gravityScale = role == EArcadeRole.ACTOR ? 1 : 0;
        this.blocksActors = role == EArcadeRole.KINEMATIC;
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
     * Places the top left corner, in units, without any collision (a teleport: the game places the body where it
     * fits). The nearest pixel becomes the position, the rest the remainder.
     */
    public ArcadeBody setPosition(float x, float y) {
        float ppu = world.pixelsPerUnit();
        float pixelX = x * ppu;
        float pixelY = y * ppu;
        if (!Float.isFinite(pixelX) || !Float.isFinite(pixelY))
            throw new IllegalArgumentException("Position not finite: " + x + ", " + y);

        this.x = Math.round(pixelX);
        this.y = Math.round(pixelY);
        this.remainderX = pixelX - this.x;
        this.remainderY = pixelY - this.y;
        return this;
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
        return this;
    }

    /**
     * Kinematic solid: moves by this displacement, in units, at the next step, pushing and carrying the actors
     * (added to its velocity and to the other displacements asked before the step).
     * @throws IllegalStateException for an actor (moved by the physics)
     */
    public ArcadeBody moveBy(float dx, float dy) {
        requireKinematic("moveBy");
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
        float ppu = world.pixelsPerUnit();
        pendingX = x * ppu - (this.x + remainderX);
        pendingY = y * ppu - (this.y + remainderY);
        return this;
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

    // ---- Settings ----

    /** Factor of the gravity of the world on this body: 1 by default, 0 for a flying body. */
    public float gravityScale() {
        return gravityScale;
    }

    public ArcadeBody setGravityScale(float gravityScale) {
        this.gravityScale = gravityScale;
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
     * Whether the actors are blocked by this body and stand on it (carried when it moves): true by default for a
     * kinematic solid, false for an actor (a crate, a block that the player stands on, sets it).
     */
    public boolean blocksActors() {
        return blocksActors;
    }

    public ArcadeBody setBlocksActors(boolean blocksActors) {
        this.blocksActors = blocksActors;
        return this;
    }

    /**
     * Whether an actor that walks into this blocking actor pushes it (a crate): the pusher and everything in front of
     * it move by the same pixel, or nothing does (a wall in front stops them all). Pushed sideways only: an actor
     * stands on a pushable body and is stopped under it. False by default.
     */
    public boolean isPushable() {
        return pushable;
    }

    /** Sets whether the actors push this body; true also makes it block the actors ({@link #setBlocksActors}). */
    public ArcadeBody setPushable(boolean pushable) {
        this.pushable = pushable;
        if (pushable)
            blocksActors = true;
        return this;
    }

    /**
     * Whether the body blocks the actors only from above: they go up through it, stand on it (carried when it moves)
     * and {@link #dropThrough} it, like a one-way cell; whatever {@link #blocksActors}. False by default.
     */
    public boolean isOneWay() {
        return oneWay;
    }

    public ArcadeBody setOneWay(boolean oneWay) {
        this.oneWay = oneWay;
        return this;
    }

    // ---- Attachment ----

    /**
     * Attaches this actor to a kinematic solid: carried by each of its moves wherever the actor is (a climber on a
     * moving grating, a rider held), instead of the body it stands on. Carried only where it fits: a wall stops it,
     * the solid goes on. The actor still moves by its own velocity (a climber sets its gravity scale to 0). Kept while
     * one of them is removed from the world (carried again once both are back).
     * @param solid a kinematic solid of the same world, replaces the previous attachment
     * @throws IllegalArgumentException for a body of another world, an actor, or itself
     * @throws IllegalStateException if this body is a kinematic solid
     */
    public ArcadeBody attachTo(ArcadeBody solid) {
        Objects.requireNonNull(solid, "solid");
        if (role != EArcadeRole.ACTOR)
            throw new IllegalStateException("Only an actor is attached, not " + this);
        if (solid.world != world || solid == this || solid.role != EArcadeRole.KINEMATIC)
            throw new IllegalArgumentException("An actor is attached to a kinematic solid of its world, not " + solid);

        detach();
        if (solid.attachedCount == solid.attached.length)
            solid.attached = Arrays.copyOf(solid.attached, Math.max(2, solid.attachedCount * 2));
        solid.attached[solid.attachedCount++] = this;
        attachedTo = solid;
        return this;
    }

    /** Ends the attachment of {@link #attachTo}; does nothing if the actor is not attached. */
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

    /** The kinematic solid this actor is attached to, {@code null} for none. */
    public ArcadeBody attachedTo() {
        return attachedTo;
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
     * pixel away; false for a body not in its world. Not updated by {@link #setPosition} until the next step.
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

    /** Whether the left or right side of the body touches something at the end of the last step. */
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
     * Whether this side (left or right) touches something at the end of the last step.
     * @throws IllegalArgumentException for the top or the bottom
     */
    public boolean isOnWall(EArcadeSide side) {
        if (side != EArcadeSide.LEFT && side != EArcadeSide.RIGHT)
            throw new IllegalArgumentException("A wall is on the left or the right, not " + side);

        return isTouching(side);
    }

    /**
     * Lets the body fall through the one-way cells and bodies it stands on now (a drop asked by the player): the cells
     * no longer block it until it left their top line, the bodies until it neither overlaps nor touches them. Does
     * nothing if it stands on nothing one-way (on a solid cell, in the air) or is not in its world.
     * @return whether the body stands on something one-way and will drop through it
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
        ground = null;
        carrier = null;
        dropGrid = false;
        Arrays.fill(dropBodies, 0, dropBodyCount, null);
        dropBodyCount = 0;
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
