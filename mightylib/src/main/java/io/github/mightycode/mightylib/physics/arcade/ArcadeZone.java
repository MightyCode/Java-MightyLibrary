package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.CollisionCategories;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A box of an {@link ArcadeWorld2D} that notices the bodies in it and blocks nothing: a deadly room, the exit of a
 * level, a pressure plate, the sight of an enemy. Created by {@link ArcadeWorld2D#createZone}; it is not a body: no
 * search, no ray and no body meets it.
 * <p>
 * Its content ({@link #bodies()}) is read at the end of each step, once every body is at its place, with the rule of
 * {@link ArcadeWorld2D#bodiesIn}: a box rounded to the pixels, a body that only touches it is not in it. It notices
 * the bodies whose categories have a bit of {@link #mask()}, the actors by default; never the cells of the grid nor
 * the other zones. A body that crosses the whole zone within one step is not noticed. A change of the zone (its place,
 * its size, its mask) counts from the next step.
 * <p>
 * Its values are in units of the game. Read and changed on the thread that steps its world.
 */
public final class ArcadeZone {
    private final ArcadeWorld2D world;
    boolean inWorld;
    private boolean enabled = true;
    // Whether a step read its content since it was put in the world or enabled: empty until then
    boolean contentRead;

    // Box in physics pixels: its place, or its offset from the top left corner of the body it is attached to
    private int x;
    private int y;
    private int width;
    private int height;
    private ArcadeBody attachedTo;

    private int mask = CollisionCategories.ACTOR_BIT;
    private ArcadeBody excluded;

    // The bodies in the zone (ArcadeBody.zoneCount counts the zones that list a body), and those whose entry was told
    // to the listener and not the exit: compared at each step, so that each entry has one exit
    final List<ArcadeBody> inside = new ArrayList<>();
    private final List<ArcadeBody> insideView = Collections.unmodifiableList(inside);
    final List<ArcadeBody> told = new ArrayList<>();
    IArcadeZoneListener listener;

    private Object userData;
    private String name;

    ArcadeZone(ArcadeWorld2D world, float x, float y, float width, float height) {
        this.world = world;
        setBox(x, y, width, height);
    }

    /** The world that created this zone (it keeps it even while removed from it). */
    public ArcadeWorld2D world() {
        return world;
    }

    /** Whether the zone is in its world, false after {@link ArcadeWorld2D#remove(ArcadeZone)}. */
    public boolean isInWorld() {
        return inWorld;
    }

    // ---- Box ----

    /** Left side, in units, on a whole pixel; that of the moment for a zone attached to a body. */
    public float x() {
        return left() / world.pixelsPerUnit();
    }

    /** Top side, in units, on a whole pixel; that of the moment for a zone attached to a body. */
    public float y() {
        return top() / world.pixelsPerUnit();
    }

    /** Width in units, a whole number of pixels. */
    public float width() {
        return width / world.pixelsPerUnit();
    }

    /** Height in units, a whole number of pixels. */
    public float height() {
        return height / world.pixelsPerUnit();
    }

    // The sides in physics pixels (right and bottom excluded): in long, a body may be at the end of the pixels
    long left() {
        return attachedTo == null ? x : (long) attachedTo.x + x;
    }

    long top() {
        return attachedTo == null ? y : (long) attachedTo.y + y;
    }

    // The top left corner drawn by the frame drawn now, in units: with the body it follows
    void drawPosition(Vector2f out) {
        if (attachedTo == null)
            out.set(x(), y());
        else
            attachedTo.drawPosition(out).add(x / world.pixelsPerUnit(), y / world.pixelsPerUnit());
    }

    int pixelWidth() {
        return width;
    }

    int pixelHeight() {
        return height;
    }

    /**
     * Places the top left corner, in units, rounded to the nearest pixel. Ends the attachment of {@link #attachTo}.
     * @throws IllegalArgumentException if the position is not finite or the box goes out of the pixels a body can have
     *                                  (an {@code int})
     */
    public ArcadeZone setPosition(float x, float y) {
        world.roundBox(x, y, width(), height());
        attachedTo = null;
        this.x = (int) world.boxLeft();
        this.y = (int) world.boxTop();
        return this;
    }

    /**
     * Changes the size, in units, each side rounded to the nearest pixel; the top left corner stays.
     * @throws IllegalArgumentException if a side is below one pixel or beyond the pixels a body can have
     */
    public ArcadeZone setSize(float width, float height) {
        world.roundBox(0, 0, width, height);
        this.width = (int) world.boxRight();
        this.height = (int) world.boxBottom();
        return this;
    }

    private void setBox(float x, float y, float width, float height) {
        world.roundBox(x, y, width, height);
        this.x = (int) world.boxLeft();
        this.y = (int) world.boxTop();
        this.width = (int) (world.boxRight() - world.boxLeft());
        this.height = (int) (world.boxBottom() - world.boxTop());
    }

    /**
     * Makes the zone follow a body: at each step it is read where the body ends that step (the sight of an enemy). The
     * body itself is noticed like any other one: {@link #setExcluded} leaves it out. Out of the world, the body still
     * gives its place to the zone.
     * @param body a body of the same world, replaces the previous attachment
     * @param dx   from the left side of the body to the one of the zone, in units, rounded to the nearest pixel
     * @param dy   from the top side of the body to the one of the zone, in units, rounded to the nearest pixel
     * @throws IllegalArgumentException for a body of another world, or an offset not finite or out of the pixels a
     *                                  body can have
     */
    public ArcadeZone attachTo(ArcadeBody body, float dx, float dy) {
        world.requireOwn(body);
        world.roundBox(dx, dy, width(), height());
        attachedTo = body;
        x = (int) world.boxLeft();
        y = (int) world.boxTop();
        return this;
    }

    /** Ends the attachment of {@link #attachTo}: the zone stays where it is. Does nothing if it is not attached. */
    public ArcadeZone detach() {
        if (attachedTo != null) {
            x = clamp(left());
            y = clamp(top());
            attachedTo = null;
        }
        return this;
    }

    /** The body this zone follows, {@code null} for none. */
    public ArcadeBody attachedTo() {
        return attachedTo;
    }

    // ---- What it notices ----

    /** The bits of the categories of the bodies this zone notices: {@code actor} by default. */
    public int mask() {
        return mask;
    }

    /**
     * Sets the bits of the categories of the bodies this zone notices ({@link CollisionCategories#mask},
     * {@link CollisionCategories#ALL_BITS} for all): a body is noticed when its {@link ArcadeBody#categories()} have
     * one of them. 0: none.
     */
    public ArcadeZone setMask(int mask) {
        this.mask = mask;
        return this;
    }

    /** The body this zone never notices, {@code null} for none. */
    public ArcadeBody excluded() {
        return excluded;
    }

    /**
     * Sets a body this zone never notices, with the whole solid it makes: the solid it is attached to and the parts of
     * that solid ({@link ArcadeBody#attachTo}); an actor attached to a solid is not a part of it.
     * @param body a body of the same world, {@code null} (the default) for none
     * @throws IllegalArgumentException for a body of another world
     */
    public ArcadeZone setExcluded(ArcadeBody body) {
        if (body != null)
            world.requireOwn(body);
        excluded = body;
        return this;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Sets whether the zone notices the bodies (true by default). Disabled, it is empty at once, the exits told at the
     * next step; enabled again, it is filled at the next step.
     */
    public ArcadeZone setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (!enabled)
            world.zoneList().empty(this);
        return this;
    }

    // ---- Content ----

    /**
     * The bodies in the zone at the end of the last step, in the order of the world (read-only view, that changes with
     * the zone). A body taken out of the world is no longer there at once.
     */
    public List<ArcadeBody> bodies() {
        return insideView;
    }

    /** Whether this body is in the zone ({@link #bodies()}). */
    public boolean contains(ArcadeBody body) {
        return inside.contains(body);
    }

    /** Whether no body is in the zone ({@link #bodies()}). */
    public boolean isEmpty() {
        return inside.isEmpty();
    }

    /** The listener of the entries and the exits, {@code null} for none. */
    public IArcadeZoneListener listener() {
        return listener;
    }

    /**
     * Sets the listener of the entries and the exits ({@code null} for none), called at the end of each step. It is
     * told the difference with what was told before: the bodies already in the zone enter at the next step for the first
     * listener, not for one that replaces another.
     */
    public ArcadeZone setListener(IArcadeZoneListener listener) {
        this.listener = listener;
        return this;
    }

    // The bodies in the box now; the solver finds them in the order of the world
    void read(ArcadeSolver solver) {
        for (int i = 0; i < inside.size(); ++i)
            --inside.get(i).zoneCount;
        solver.query(clamp(left()), clamp(top()), clamp(left() + width), clamp(top() + height), mask, excluded, inside);
        if (excluded != null)
            dropExcludedSet();
        for (int i = 0; i < inside.size(); ++i)
            ++inside.get(i).zoneCount;
        contentRead = true;
    }

    private void dropExcludedSet() {
        ArcadeBody excludedSolid = excluded.wholeSolid();
        int kept = 0;
        for (int i = 0; i < inside.size(); ++i) {
            ArcadeBody body = inside.get(i);
            if (body.wholeSolid() != excludedSolid)
                inside.set(kept++, body);
        }
        for (int i = inside.size() - 1; i >= kept; --i)
            inside.remove(i);
    }

    private static int clamp(long pixel) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, pixel));
    }

    /** Object of the game attached to this zone, {@code null} by default. */
    public Object userData() {
        return userData;
    }

    public ArcadeZone setUserData(Object userData) {
        this.userData = userData;
        return this;
    }

    /** Name shown by the debug tools (command physics), {@code null} by default. */
    public String name() {
        return name;
    }

    public ArcadeZone setName(String name) {
        this.name = name;
        return this;
    }

    @Override
    public String toString() {
        return (name == null ? "" : name + " ") + "zone (" + left() + ", " + top() + ", " + width + " x " + height
                + " px)";
    }
}
