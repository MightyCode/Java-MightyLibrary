package io.github.mightycode.mightylib.physics.arcade;

/**
 * An axis-aligned box of an {@link ArcadeWorld2D}, created by its world ({@link ArcadeWorld2D#createActor}).
 * <p>
 * Its position is an integer number of physics pixels (top left corner, y grows downward) plus a remainder below one
 * pixel kept from step to step; its size is an integer number of physics pixels. Every value of the API is in units
 * of the game ({@code float}), converted by the pixels per unit of the world; {@link #pixelX()} and the other
 * {@code pixel} readers give the integer pixels, for a drawing at the pixel. Read and changed on the thread that steps
 * its world.
 */
public final class ArcadeBody {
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

    // Sides touched at the end of the last step (bits of EArcadeSide ordinals)
    int contacts;
    // Drop through the one-way cells whose top is on the line dropLine (bottom of the body when asked)
    boolean dropping;
    int dropLine;

    ArcadeBody(ArcadeWorld2D world, EArcadeRole role, float x, float y, float width, float height) {
        this.world = world;
        this.role = role;
        this.gravityScale = 1;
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
     * Whether this side (left or right) touches something at the end of the last step.
     * @throws IllegalArgumentException for the top or the bottom
     */
    public boolean isOnWall(EArcadeSide side) {
        if (side != EArcadeSide.LEFT && side != EArcadeSide.RIGHT)
            throw new IllegalArgumentException("A wall is on the left or the right, not " + side);

        return isTouching(side);
    }

    /**
     * Lets the body fall through the one-way cells it stands on now (a drop asked by the player): they no longer
     * block it until it left their top line. Does nothing if it stands on no one-way cell (on a solid one, in the
     * air) or is not in its world.
     * @return whether the body stands on a one-way cell and will drop through it
     */
    public boolean dropThrough() {
        return inWorld && world.startDropThrough(this);
    }

    /** Whether the body drops through the one-way cells it stood on ({@link #dropThrough}). */
    public boolean isDroppingThrough() {
        return dropping;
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
