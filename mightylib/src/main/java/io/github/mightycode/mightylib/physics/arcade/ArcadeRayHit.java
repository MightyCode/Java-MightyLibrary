package io.github.mightycode.mightylib.physics.arcade;

/**
 * What a ray of an {@link ArcadeWorld2D} meets first, filled by {@link ArcadeWorld2D#rayCast}: made once by the game and
 * given again at each ray (nothing allocated).
 */
public final class ArcadeRayHit {
    private ArcadeBody body;
    private int column;
    private int row;
    private EArcadeSide side = EArcadeSide.LEFT;
    private float x;
    private float y;
    private float distance;

    /** A hit at (0, 0), until a ray fills it. */
    public ArcadeRayHit() {
        // Filled by the world
    }

    void set(ArcadeBody body, int column, int row, EArcadeSide side) {
        this.body = body;
        this.column = column;
        this.row = row;
        this.side = side;
    }

    void setPoint(float x, float y, float distance) {
        this.x = x;
        this.y = y;
        this.distance = distance;
    }

    /** The body hit, {@code null} for a cell of the grid. */
    public ArcadeBody body() {
        return body;
    }

    /** Column of the cell hit when {@link #body} is {@code null}, 0 otherwise. */
    public int column() {
        return column;
    }

    /** Row of the cell hit when {@link #body} is {@code null}, 0 otherwise. */
    public int row() {
        return row;
    }

    /** The side of what is hit by which the ray goes in: {@link EArcadeSide#TOP} for a ray that falls on the ground. */
    public EArcadeSide side() {
        return side;
    }

    /** X of the point hit, in units: on the {@link #side} of what is hit. */
    public float x() {
        return x;
    }

    /** Y of the point hit, in units: on the {@link #side} of what is hit. */
    public float y() {
        return y;
    }

    /** From the start of the ray to the point hit, in units. */
    public float distance() {
        return distance;
    }

    /** Forgets the body hit: for a hit kept longer than the world of its rays. */
    public void clear() {
        body = null;
    }

    @Override
    public String toString() {
        return (body != null ? body.toString() : "cell " + column + ", " + row) + " by its side " + side + " at " + x
                + ", " + y;
    }
}
