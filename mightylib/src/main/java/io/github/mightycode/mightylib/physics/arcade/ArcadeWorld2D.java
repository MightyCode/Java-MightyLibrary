package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.arcade.internal.ArcadeWorlds;
import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.Vector2Tweak;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.json.JSONArray;
import org.json.JSONObject;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * A world of arcade 2D physics: bodies ({@link ArcadeBody}) moved pixel by pixel against a grid
 * ({@link IArcadeGrid}), stepped by the game ({@link #step()} in the update of its scene, once per tick: the time of
 * its clock is cut into steps of a fixed duration, so the result depends only on the steps, never on the frame rate
 * nor on the scale of the time).
 * <p>
 * Every value of the API is in units of the game, converted to integer physics pixels by
 * {@link #setPixelsPerUnit} (1 by default: one unit is one pixel). Coordinates are those of the screen: y grows
 * downward, a gravity that pulls down is positive. A step moves the kinematic solids, then the actors, each kind in
 * the order the bodies were added: velocity (and gravity for an actor), then the X axis then the Y axis pixel by
 * pixel, so that nothing is crossed whatever the speed. A solid pushes the actors it enters and carries the ones
 * standing on it; an actor pushes the pushable bodies in front of it, all of them by the same pixel or none. Not
 * thread-safe: created, changed and stepped on one thread.
 * <p>
 * Created on the main thread of an engine, the world is listed by the command {@code physics} of that engine, which
 * shows its bodies and its clock and draws them: weakly (nothing to free), until {@link #unregister} (in the
 * {@code unload} of its scene) or its last reference. A world created on another thread is not listed.
 * <p>
 * Its settings tuned while the game runs are tweakable values of a group named like the world ({@link TweakGroup},
 * command {@code tweak}): {@code world.gravity}, whose default is the value given by {@link #setGravity} (a value
 * tweaked wins over it until reset).
 */
public final class ArcadeWorld2D {
    /** Name of a world created without a name. */
    public static final String DEFAULT_NAME = "world";
    /** Most cells of the grid that {@link #fits} reads for one box (1 048 576: a square of 1 024 cells per side). */
    public static final int MAX_FIT_CELLS = 1 << 20;
    /** Farthest shift that {@link #findFreePlace} searches, in pixels of physics (256). */
    public static final int MAX_FREE_PLACE_PIXELS = 256;
    /** Smallest side of a cell of {@link #setCellPixels} (8). */
    public static final int MIN_CELL_PIXELS = 8;
    /** Largest side of a cell of {@link #setCellPixels} (65 536). */
    public static final int MAX_CELL_PIXELS = 1 << 16;

    private static final IArcadeStepListener[] NO_STEP_LISTENERS = new IArcadeStepListener[0];
    // Beyond it a float of fits is out of the pixels of a body, before any rounding (2^32: no overflow of a long)
    private static final float FIT_PIXEL_LIMIT = 4294967296f;
    // What the routine of fits found: free, overlapping a solid cell, or not tested (too many cells, out of the cells)
    private static final int FIT_FREE = 0;
    private static final int FIT_BLOCKED = 1;
    private static final int FIT_TOO_MANY_CELLS = 2;
    private static final int FIT_OUT_OF_CELLS = 3;

    // Part of a step that may be missing when it is taken (it is taken from the next tick's time)
    private static final float STEP_TOLERANCE = 0.25f;
    private static final Color4f ACTOR_COLOR = new Color4f(0.3f, 0.7f, 1f, 1f);
    private static final Color4f BLOCKING_COLOR = new Color4f(0.2f, 0.4f, 1f, 1f);
    private static final Color4f PUSHABLE_COLOR = new Color4f(0.85f, 0.5f, 1f, 1f);
    private static final Color4f KINEMATIC_COLOR = new Color4f(1f, 0.55f, 0.15f, 1f);
    private static final Color4f GRATING_COLOR = new Color4f(1f, 0.85f, 0.6f, 1f);
    // An actor caught in the grid (isEmbedded), whatever its kind
    private static final Color4f EMBEDDED_COLOR = new Color4f(1f, 0.15f, 0.75f, 1f);
    private static final Color4f GROUND_COLOR = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f CONTACT_COLOR = new Color4f(0.2f, 1f, 0.3f, 1f);
    private static final Color4f SOLID_CELL_COLOR = new Color4f(1f, 0.3f, 0.3f, 1f);
    private static final Color4f ONE_WAY_CELL_COLOR = new Color4f(1f, 0.85f, 0.2f, 1f);
    private static final Color4f CUTOUT_ZONE_COLOR = new Color4f(0.2f, 0.9f, 0.9f, 1f);
    // A zone that notices the bodies, without any then with one at least
    private static final Color4f EMPTY_ZONE_COLOR = new Color4f(0.6f, 0.6f, 0.6f, 1f);
    private static final Color4f ENTERED_ZONE_COLOR = new Color4f(0.7f, 1f, 0.2f, 1f);

    static {
        PhysicsAccess.setArcadeWorld(new Access());
    }

    private final String name;
    // The grid whose cut layers were checked against the pixels per unit of the world (at its first step)
    private IArcadeGrid checkedGrid;
    // The worlds of the command physics listing this one, null when not listed
    private ArcadeWorlds registry;
    private final List<ArcadeBody> bodies;
    private final List<ArcadeBody> bodiesView;

    private float pixelsPerUnit;
    private CollisionCategories collisionCategories;
    // The tweakable settings of the world (command tweak), listed with it
    private final TweakGroup tweaks;
    private final Vector2Tweak gravity;
    private IArcadeGrid grid;
    // The bodies that were in the world, there or not, and the zones created: their pixels and their categories no
    // longer change their meaning
    private int createdBodies;
    private int createdZones;
    private IArcadeListener listener;
    // Replaced, never changed in place: one added or removed while they are called is taken at the next step
    private IArcadeStepListener[] stepListeners = NO_STEP_LISTENERS;
    private final ArcadeEvents events;
    private final ArcadeZones zones = new ArcadeZones();
    private boolean stepping;
    private long stepCount;

    // The clock cut into fixed steps by step(): the time of the game of the engine of its creation by default
    private IClock clock;
    // The time of the engine of its creation (frame drawn, interpolation), null without engine
    private final GameTime time;
    // Time of the clock not stepped yet, in seconds (slightly negative: a step taken a bit early)
    private double accumulated;
    // The time of the clock when its last tick was cut into steps, and the steps of that tick not run yet
    private double cutAt = Double.NaN;
    private int due;
    // The time of the clock at the last tick that granted steps (NaN before), the time of these steps, and whether the
    // next step is the first of them (the state before it is the one drawn from): the drawing goes from that tick
    private double steppedAt = Double.NaN;
    private double steppedSpan;
    private boolean firstStepPending;
    // A speed of the clock that gives no steady count of steps per tick (0.8: 1, 1, 1, 1 then 0): the drawing goes from
    // where the bodies were shown at the end of the last tick to their place at a constant delay, between the last two
    // steps by sampled, over the time of the tick (cutSpan). movedBefore: the ticks the clock moved at its last tick
    private boolean uneven;
    private double movedBefore = Double.NaN;
    private float sampled;
    private double cutSpan;
    // At an even speed, the part of the last steps the frames of the last tick of the clock move toward: 1 at the
    // normal speed, less in a slow motion of one step every few ticks
    private float steadyFraction = 1f;
    private boolean debugDrawEnabled;

    private final ArcadeSolver solver;
    // A box of a cell and a drawn position, for the debug drawing
    private final int[] debugBox = new int[4];
    // The sets whose zones were drawn by debugDraw, each once
    private final List<CutoutSet2D> debugSets = new ArrayList<>();
    private final Vector2f debugPosition = new Vector2f();
    // A box of a cell read by fits, and the last box in units rounded to the pixels (right and bottom excluded)
    private final int[] fitBox = new int[4];
    // The line of crossesSolid and of rayCast
    private final ArcadeLine line = new ArcadeLine();
    // The cells covered by the last box refused as too large, for the message
    private long fitCovered;
    private long boxLeft;
    private long boxTop;
    private long boxRight;
    private long boxBottom;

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
        bodies = new ArrayList<>();
        bodiesView = Collections.unmodifiableList(bodies);
        events = new ArcadeEvents();
        solver = new ArcadeSolver(this, bodies, events);

        // Listed once complete, only on the main thread of its engine, where the command physics reads it
        Engine engine = Engine.currentOrNull();
        clock = engine != null ? engine.time().game() : null;
        time = engine != null ? engine.time() : null;
        // The unit of the project (EngineConfig.setPixelsPerUnit), 1 without engine
        pixelsPerUnit = engine != null ? engine.config().getPixelsPerUnit() : 1;
        // The categories the plugins declared once the registrations are frozen, the reserved ones without engine
        // or while the plugins register (a world made then only knows the reserved ones)
        collisionCategories = engine != null && engine.registrations() != null
                ? engine.registrations().collisionCategories() : CollisionCategories.DEFAULT;
        if (engine != null && engine.mainThread().isCurrent()) {
            registry = ArcadeWorlds.of(engine);
            this.name = registry.register(this, name);
        } else {
            this.name = name;
        }
        tweaks = Tweaks.group(GroupName(name));
        gravity = tweaks.vector2Value("gravity", 0, 0)
                .describe("Gravity of the world, units per second squared, y positive downward");
    }

    // The name of a group of tweaks made from the name of the world: lowercase, other characters as '-'
    private static String GroupName(String name) {
        StringBuilder group = new StringBuilder();
        for (char character : name.toLowerCase(Locale.ROOT).toCharArray())
            group.append((character >= 'a' && character <= 'z') || (character >= '0' && character <= '9')
                    || character == '_' || character == '-' ? character : '-');
        return group.length() == 0 ? DEFAULT_NAME : group.toString();
    }

    /**
     * Takes the world out of the list of the command {@code physics} of its engine, its name free again for a new
     * world: call it when the scene that steps it ends ({@code unload}), else it stays listed until it is garbage
     * collected. The world still works. Does nothing for a world not listed.
     */
    public void unregister() {
        if (registry != null) {
            registry.unregister(this);
            registry = null;
        }
        tweaks.close();
    }

    /** The tweakable settings of the world, under the name of the world ({@code world.gravity}). */
    public TweakGroup tweaks() {
        return tweaks;
    }

    /**
     * Name of the world for the command {@code physics}, unique among the worlds listed by its engine when it was
     * created.
     */
    public String name() {
        return name;
    }

    // ---- Settings ----

    /** Physics pixels in one unit of the game. */
    public float pixelsPerUnit() {
        return pixelsPerUnit;
    }

    /**
     * Sets the physics pixels in one unit of the game (16 for a game that counts in tiles of 16 pixels); a new world
     * takes the one of the project (EngineConfig.setPixelsPerUnit), 1 without engine.
     * @throws IllegalStateException once a body or a zone was created (its pixels were computed with the previous
     *                               value)
     */
    public ArcadeWorld2D setPixelsPerUnit(float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("Pixels per unit must be more than 0, got " + pixelsPerUnit);
        if (createdBodies > 0 || createdZones > 0)
            throw new IllegalStateException("Pixels per unit set after the creation of a body or a zone");

        this.pixelsPerUnit = pixelsPerUnit;
        return this;
    }

    /** The side of a cell of the index of the bodies, in physics pixels: 64 by default. */
    public int cellPixels() {
        return solver.hash().cellSize();
    }

    /**
     * Changes the side of a cell of the index of the bodies, in physics pixels: about the size of the largest common
     * body (each body is listed in every cell it overlaps). Only the cost of the searches changes, never their
     * results; the bodies are listed again, so once when the world is made rather than during the game.
     * @param cellPixels a power of two, from {@link #MIN_CELL_PIXELS} to {@link #MAX_CELL_PIXELS}
     */
    public ArcadeWorld2D setCellPixels(int cellPixels) {
        if (cellPixels < MIN_CELL_PIXELS || cellPixels > MAX_CELL_PIXELS || Integer.bitCount(cellPixels) != 1)
            throw new IllegalArgumentException("The side of a cell is a power of two from " + MIN_CELL_PIXELS + " to "
                    + MAX_CELL_PIXELS + " pixels, got " + cellPixels);

        solver.hash().setCellSize(cellPixels, bodies);
        return this;
    }

    /**
     * The named categories of collision of the bodies, to turn names into bits: those the plugins of the engine of
     * the thread declared, the reserved ones without engine.
     */
    public CollisionCategories collisionCategories() {
        return collisionCategories;
    }

    /**
     * Sets the named categories of collision (a world made without engine).
     * @throws IllegalStateException once a body or a zone was created (its bits would change their names)
     */
    public ArcadeWorld2D setCollisionCategories(CollisionCategories collisionCategories) {
        if (createdBodies > 0 || createdZones > 0)
            throw new IllegalStateException("Collision categories set after the creation of a body or a zone");
        this.collisionCategories = Objects.requireNonNull(collisionCategories, "collisionCategories");
        return this;
    }

    /** Horizontal gravity, in units per second squared. */
    public float gravityX() {
        return gravity.x();
    }

    /** Vertical gravity, in units per second squared (positive downward). */
    public float gravityY() {
        return gravity.y();
    }

    /**
     * Sets the gravity, in units per second squared (y positive downward); none by default. It is the default of the
     * tweakable value {@code gravity} of the world: a value tweaked by the command {@code tweak} wins until reset.
     */
    public ArcadeWorld2D setGravity(float gravityX, float gravityY) {
        gravity.setDefault(gravityX, gravityY);
        return this;
    }

    /** The grid that blocks the bodies, {@code null} for none. */
    public IArcadeGrid grid() {
        return grid;
    }

    /**
     * Sets the grid that blocks the bodies ({@code null} for none), read at each step. A warning at the next step for
     * a cut grid ({@link CutoutArcadeGrid}, stacked too) whose set counts other pixels per unit than the world: its
     * zones would cut it elsewhere than in the drawing.
     */
    public ArcadeWorld2D setGrid(IArcadeGrid grid) {
        if (grid != null && grid.cellSize() <= 0)
            throw new IllegalArgumentException("The size of a cell must be more than 0, got " + grid.cellSize());

        this.grid = grid;
        return this;
    }

    // The sets of the cut grids count their pixels like the world, the zones being placed in physics pixels
    private void warnCutPixels(IArcadeGrid cells) {
        if (cells instanceof StackedArcadeGrid) {
            List<IArcadeGrid> layers = ((StackedArcadeGrid) cells).layers();
            for (int i = 0; i < layers.size(); ++i)
                warnCutPixels(layers.get(i));
        } else if (cells instanceof CutoutArcadeGrid) {
            CutoutArcadeGrid cut = (CutoutArcadeGrid) cells;
            if (cut.set().pixelsPerUnit() != pixelsPerUnit)
                Logger.Warn(Logger.CATEGORY_ENGINE, "Arcade world " + name + ": a cut grid has a set of "
                        + cut.set().pixelsPerUnit() + " pixels per unit, the world " + pixelsPerUnit
                        + ": its zones cut it elsewhere than in the drawing");
            warnCutPixels(cut.base());
        }
    }

    /**
     * Whether a box would be free in the grid: it overlaps no {@link EArcadeCell#SOLID} cell, nor a solid box of such
     * a cell; {@link EArcadeCell#ONE_WAY} cells and boxes and the bodies are ignored. True without a grid.
     * Rounded to the pixels like {@link ArcadeBody#setPosition} and {@link ArcadeBody#setSize}: a body placed there
     * with that size touches no solid cell. Each covered cell is read: at most {@link #MAX_FIT_CELLS} of them. Read on
     * the thread of the steps.
     * @param x      left side, in units
     * @param y      top side, in units
     * @param width  width in units (at least one pixel)
     * @param height height in units (at least one pixel)
     * @throws IllegalArgumentException if the position is not finite, a side is below one pixel, the box goes out
     *                                  of the pixels a body can have (an {@code int}) or of the cells of the grid, or
     *                                  it covers more than {@link #MAX_FIT_CELLS} cells
     */
    public boolean fits(float x, float y, float width, float height) {
        roundBox(x, y, width, height);
        return fitsPixels(boxLeft, boxTop, boxRight, boxBottom);
    }

    /**
     * Whether a body would be free in the grid where it is now: {@link #fits(float, float, float, float)} for its box
     * in pixels ({@link ArcadeBody#pixelX()}, {@link ArcadeBody#pixelWidth()}...), without going through the units.
     * Also for a body out of the world (a carried object about to be put down). Read on the thread of the steps.
     * @throws IllegalArgumentException for a body of another world, or a box out of the cells of the grid or covering
     *                                  more than {@link #MAX_FIT_CELLS} cells
     */
    public boolean fits(ArcadeBody body) {
        requireOwn(body);
        return fitsPixels(body.x, body.y, (long) body.x + body.width, (long) body.y + body.height);
    }

    /**
     * The bodies of the world (actors and kinematic solids) overlapping a box: a body that only touches it is not
     * found. Rounded to the pixels like {@link #fits(float, float, float, float)}, with the same refusals for the box
     * itself (no cell of the grid is read). For a door that waits until nothing stands in it, a pressure plate, an
     * explosion. Read on the thread of the steps, also from the listener (at the end of a step); a body moved by
     * {@link ArcadeBody#setPosition} since the last step is found where it is now. Allocation free when {@code out}
     * has the room.
     * @param x       left side, in units
     * @param y       top side, in units
     * @param width   width in units (at least one pixel)
     * @param height  height in units (at least one pixel)
     * @param mask    the categories looked for ({@link CollisionCategories#mask}, {@link CollisionCategories#ALL_BITS}
     *                for all): a body is found when its {@link ArcadeBody#categories()} have one of these bits (a body
     *                without category never is)
     * @param exclude a body never found (the one asking), {@code null} for none
     * @param out     cleared, then filled with the bodies found, in the order of the world ({@link #bodies()})
     * @return the number of bodies found
     * @throws IllegalArgumentException if the position is not finite, a side is below one pixel or the box goes out
     *                                  of the pixels a body can have (an {@code int})
     */
    public int bodiesIn(float x, float y, float width, float height, int mask, ArcadeBody exclude,
                        List<ArcadeBody> out) {
        Objects.requireNonNull(out, "out");
        roundBox(x, y, width, height);
        return solver.query((int) boxLeft, (int) boxTop, (int) boxRight, (int) boxBottom, mask, exclude, out);
    }

    /**
     * The other bodies of the world overlapping a body where it is (its box in pixels), as {@link #bodiesIn}: also
     * for a body out of the world (a carried object about to be put down), never the body itself.
     * @param mask the categories looked for ({@link CollisionCategories#ALL_BITS} for all)
     * @param out  cleared, then filled with the bodies found, in the order of the world
     * @return the number of bodies found
     * @throws IllegalArgumentException for a body of another world
     */
    public int bodiesOverlapping(ArcadeBody body, int mask, List<ArcadeBody> out) {
        requireOwn(body);
        Objects.requireNonNull(out, "out");
        int right = (int) Math.min((long) body.x + body.width, Integer.MAX_VALUE);
        int bottom = (int) Math.min((long) body.y + body.height, Integer.MAX_VALUE);
        return solver.query(body.x, body.y, right, bottom, mask, body, out);
    }

    /**
     * The actors of the world caught in the grid now ({@link ArcadeBody#isEmbedded} read at once, without waiting for
     * the step): their box overlaps a solid cell or a box of one, the rule of {@link #fits(ArcadeBody)}. For a game
     * that refuses a change of the grid (a cutout zone that would close on an actor is put back). Goes through every
     * body of the world; to test only a region, {@link #bodiesIn} then {@link #fits(ArcadeBody)}. Read on the thread
     * of the steps, also from the listener. Allocation free when {@code out} has the room.
     * @param mask the categories looked for ({@link CollisionCategories#ALL_BITS} for all): an actor is found when its
     *             {@link ArcadeBody#categories()} have one of these bits (an actor without category never is)
     * @param out  cleared, then filled with the actors found, in the order of the world ({@link #bodies()})
     * @return the number of actors found; never a kinematic solid, nor an actor covering more than
     *         {@link #MAX_FIT_CELLS} cells (not tested, as for {@link ArcadeBody#isEmbedded})
     */
    public int embeddedBodies(int mask, List<ArcadeBody> out) {
        Objects.requireNonNull(out, "out");
        out.clear();
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            if (body.role() == EArcadeRole.ACTOR && (body.categories & mask) != 0 && overlapsSolidCell(body))
                out.add(body);
        }
        return out.size();
    }

    /**
     * The nearest place where a body would be free, in every direction, without moving it: a place in whole pixels
     * where its box overlaps no solid cell ({@link #fits(ArcadeBody)}) and no other body of the world whose categories
     * have a bit of the mask. The nearest is the smallest shift {@code dx² + dy²} in pixels, within the distance; on a
     * tie the smallest {@code dy} (upward), then the smallest {@code dx} (leftward): the same answer for the same
     * world. The place where the body is when it is free already. For an actor caught in the grid
     * ({@link IArcadeListener#onEmbed}): the game calls {@link ArcadeBody#setPosition} with it (a teleport), or kills
     * the actor when there is none. Also for a body out of the world (a carried object put down). Read on the thread
     * of the steps, also from the listener; allocation free. Costs at worst {@code (2r + 1)²} tests of a box, {@code r}
     * the distance in pixels (nothing free nearby). A place out of the cells of the grid (beyond the indices of an
     * {@code int}) is never free.
     * @param maxDistance the farthest shift, in units (rounded down to the pixels), at most
     *                    {@link #MAX_FREE_PLACE_PIXELS} pixels
     * @param mask        the categories of the bodies that must not overlap the place (usually {@link ArcadeBody#mask()};
     *                    0 for the grid alone); the body itself never counts
     * @param out         set to the top left corner of the place in units (whole pixels) when one is found, unchanged
     *                    otherwise
     * @return whether a free place was found within the distance
     * @throws IllegalArgumentException for a distance not finite, negative or beyond {@link #MAX_FREE_PLACE_PIXELS}
     *                                  pixels, a body of another world, or a box covering more than
     *                                  {@link #MAX_FIT_CELLS} cells
     */
    public boolean findFreePlace(ArcadeBody body, float maxDistance, int mask, Vector2f out) {
        requireOwn(body);
        Objects.requireNonNull(out, "out");
        double pixels = (double) maxDistance * pixelsPerUnit;
        if (!Double.isFinite(pixels) || pixels < 0 || pixels > MAX_FREE_PLACE_PIXELS)
            throw new IllegalArgumentException("Distance not finite, negative or beyond " + MAX_FREE_PLACE_PIXELS
                    + " pixels: " + maxDistance + " units (" + pixelsPerUnit + " pixels per unit)");
        int radius = (int) Math.floor(pixels);
        long squaredRadius = (long) radius * radius;

        // The place of the body: a box too large is refused as by fits, a place out of the cells of the grid is not
        // free (as every shift of the search)
        int fit = fitPixels(body.x, body.y, (long) body.x + body.width, (long) body.y + body.height);
        if (fit == FIT_TOO_MANY_CELLS)
            throw boxTooLarge();
        if (fit == FIT_FREE && isFreeOfBodies(body, 0, 0, mask)) {
            out.set(body.x / pixelsPerUnit, body.y / pixelsPerUnit);
            return true;
        }

        // Rings of Chebyshev distance k: a shift of the ring k is at least k² away, the search ends past the best
        long bestSquared = Long.MAX_VALUE;
        int bestX = 0;
        int bestY = 0;
        for (int k = 1; k <= radius && (long) k * k <= bestSquared; ++k) {
            for (int dy = -k; dy <= k; ++dy) {
                boolean edgeRow = dy == -k || dy == k;
                int step = edgeRow ? 1 : 2 * k;
                for (int dx = -k; dx <= k; dx += step) {
                    long squared = (long) dx * dx + (long) dy * dy;
                    if (squared > squaredRadius || !isBefore(squared, dx, dy, bestSquared, bestX, bestY))
                        continue;
                    if (isFreePlace(body, dx, dy, mask)) {
                        bestSquared = squared;
                        bestX = dx;
                        bestY = dy;
                    }
                }
            }
        }
        if (bestSquared == Long.MAX_VALUE)
            return false;

        out.set((float) ((double) ((long) body.x + bestX) / pixelsPerUnit),
                (float) ((double) ((long) body.y + bestY) / pixelsPerUnit));
        return true;
    }

    // Whether the shift (dx, dy) comes before the best one in the order of findFreePlace
    private static boolean isBefore(long squared, int dx, int dy, long bestSquared, int bestX, int bestY) {
        if (squared != bestSquared)
            return squared < bestSquared;
        if (dy != bestY)
            return dy < bestY;
        return dx < bestX;
    }

    // Whether the body shifted by (dx, dy) pixels would be free of the grid and of the bodies of the mask; a place out
    // of the pixels of a body, or that the grid cannot test, is not
    private boolean isFreePlace(ArcadeBody body, int dx, int dy, int mask) {
        long left = (long) body.x + dx;
        long top = (long) body.y + dy;
        long right = left + body.width;
        long bottom = top + body.height;
        if (left < Integer.MIN_VALUE || top < Integer.MIN_VALUE || right > Integer.MAX_VALUE
                || bottom > Integer.MAX_VALUE)
            return false;
        return fitPixels(left, top, right, bottom) == FIT_FREE && isFreeOfBodies(body, dx, dy, mask);
    }

    private boolean isFreeOfBodies(ArcadeBody body, int dx, int dy, int mask) {
        int left = body.x + dx;
        int top = body.y + dy;
        int right = (int) Math.min((long) left + body.width, Integer.MAX_VALUE);
        int bottom = (int) Math.min((long) top + body.height, Integer.MAX_VALUE);
        return !solver.anyBodyIn(left, top, right, bottom, mask, body);
    }

    /**
     * Whether a straight line crosses something solid: it goes into a wall and comes out of it. A wall is a
     * {@link EArcadeCell#SOLID} cell (its solid boxes when it has some) or a kinematic solid of the mask that is not
     * one way (a closed door). What the line starts in or ends in is not crossed: a saw half in a wall, a target whose
     * box is partly in the ground, the solid that asks. For a line of sight, or a blow stopped by the walls
     * ({@code HitFilters.NotThroughSolids}). The actors and the {@link EArcadeCell#ONE_WAY} cells never count. Read
     * on the thread of the steps, also from the listener. Allocation free; costs a test per pixel of the line.
     * @param fromX x of the start, in units
     * @param fromY y of the start, in units
     * @param toX   x of the end, in units
     * @param toY   y of the end, in units
     * @param mask  the categories of the kinematic solids that count ({@link CollisionCategories#ALL_BITS} for all,
     *              0 for the grid alone)
     * @throws IllegalArgumentException if a position is not finite or is out of the pixels a body can have (an
     *                                  {@code int})
     */
    public boolean crossesSolid(float fromX, float fromY, float toX, float toY, int mask) {
        beginLine(fromX, fromY, toX, toY, mask);
        try {
            line.keepSolids();
            if (grid == null && line.bodies.isEmpty())
                return false;

            boolean wasFree = false;
            boolean entered = false;
            do {
                if (!line.isInGrid() && line.bodyHere() == null) {
                    if (entered)
                        return true;
                    wasFree = true;
                } else if (wasFree) {
                    entered = true;
                }
            } while (line.advance());
            return false;
        } finally {
            line.end();
        }
    }

    /**
     * The first thing a ray meets, from a point to another, and where: a {@link EArcadeCell#SOLID} cell of the grid
     * (its solid boxes when it has some), or a body of the mask, actor or kinematic solid. For a laser, a shot that
     * hits at once, an enemy that looks for the ground or a wall ahead, a hook. What the ray starts in is not met (the
     * body that shoots, the wall a trap is half in); what it ends in is. The {@link EArcadeCell#ONE_WAY} cells and the
     * one-way bodies never are, as for {@link #crossesSolid}. Where a body stands in a wall, the wall is met first.
     * Read on the thread of the steps, also from the listener; a body moved since the last step is met where it is
     * now. Allocation free; costs a test per pixel of the ray: end it at the range of the shot, not at infinity.
     * @param fromX   x of the start, in units
     * @param fromY   y of the start, in units
     * @param toX     x of the end, in units
     * @param toY     y of the end, in units
     * @param mask    the categories of the bodies that stop the ray ({@link CollisionCategories#ALL_BITS} for all, 0 for
     *                the grid alone); the grid always does
     * @param exclude a body never met, nor the solids of its set ({@link ArcadeBody#attachTo} between kinematic solids),
     *                {@code null} for none
     * @param out     filled when something is met, unchanged otherwise
     * @return whether something is met
     * @throws IllegalArgumentException if a position is not finite or is out of the pixels a body can have (an
     *                                  {@code int})
     */
    public boolean rayCast(float fromX, float fromY, float toX, float toY, int mask, ArcadeBody exclude,
                           ArcadeRayHit out) {
        Objects.requireNonNull(out, "out");
        beginLine(fromX, fromY, toX, toY, mask);
        try {
            line.keepMet(exclude);
            if (grid == null && line.bodies.isEmpty())
                return false;

            // Out of the wall it started in, if any
            boolean outOfGrid = false;
            do {
                boolean inGrid = line.isInGrid();
                ArcadeBody body = inGrid && outOfGrid ? null : line.bodyHere();
                if (body != null || (inGrid && outOfGrid)) {
                    out.set(body, body == null ? line.column : 0, body == null ? line.row : 0, line.side());
                    placeHit(fromX, fromY, toX, toY, out);
                    return true;
                }
                if (!inGrid)
                    outOfGrid = true;
            } while (line.advance());
            return false;
        } finally {
            line.end();
        }
    }

    // The point where the straight ray goes through the side of the pixel the line just went in
    private void placeHit(float fromX, float fromY, float toX, float toY, ArcadeRayHit out) {
        double startX = (double) fromX * pixelsPerUnit;
        double startY = (double) fromY * pixelsPerUnit;
        double rayX = (double) toX * pixelsPerUnit - startX;
        double rayY = (double) toY * pixelsPerUnit - startY;
        double x;
        double y;
        // The line goes from the middle of a pixel to the middle of another: less than a pixel beside the ray, kept on
        // the side of its pixel
        if (line.alongX) {
            x = line.side() == EArcadeSide.LEFT ? line.x : line.x + 1.0;
            y = Math.max(line.y, Math.min(line.y + 1.0, startY + rayY * ((x - startX) / rayX)));
        } else {
            y = line.side() == EArcadeSide.TOP ? line.y : line.y + 1.0;
            x = Math.max(line.x, Math.min(line.x + 1.0, startX + rayX * ((y - startY) / rayY)));
        }
        out.setPoint((float) (x / pixelsPerUnit), (float) (y / pixelsPerUnit),
                (float) (Math.hypot(x - startX, y - startY) / pixelsPerUnit));
    }

    // The line on its first pixel, with the bodies of the mask around it: its end() once done
    private void beginLine(float fromX, float fromY, float toX, float toY, int mask) {
        int x = linePixel(fromX);
        int y = linePixel(fromY);
        int endX = linePixel(toX);
        int endY = linePixel(toY);
        line.begin(grid, x, y, endX, endY);
        solver.query(Math.min(x, endX), Math.min(y, endY), Math.max(x, endX) + 1, Math.max(y, endY) + 1, mask, null,
                line.bodies);
    }

    /**
     * The bodies of the world a point is in, actors and kinematic solids, as {@link #bodiesIn} for the pixel that holds
     * it: the bodies under the mouse, the lever a hand touches. Read on the thread of the steps, also from the listener;
     * allocation free when {@code out} has the room.
     * @param x       x of the point, in units
     * @param y       y of the point, in units
     * @param mask    the categories looked for ({@link CollisionCategories#ALL_BITS} for all)
     * @param exclude a body never found, {@code null} for none
     * @param out     cleared, then filled with the bodies found, in the order of the world ({@link #bodies()})
     * @return the number of bodies found
     * @throws IllegalArgumentException if the position is not finite or is out of the pixels a body can have (an
     *                                  {@code int})
     */
    public int bodiesAt(float x, float y, int mask, ArcadeBody exclude, List<ArcadeBody> out) {
        Objects.requireNonNull(out, "out");
        int pixelX = linePixel(x);
        int pixelY = linePixel(y);
        return solver.query(pixelX, pixelY, pixelX + 1, pixelY + 1, mask, exclude, out);
    }

    // The pixel that holds this coordinate in units, before the last one a body can have (a box of one pixel there)
    private int linePixel(float units) {
        double pixel = Math.floor((double) units * pixelsPerUnit);
        if (!(pixel >= Integer.MIN_VALUE && pixel < Integer.MAX_VALUE))
            throw new IllegalArgumentException("Position not finite or out of the pixels of a body: " + units);
        return (int) pixel;
    }

    void requireOwn(ArcadeBody body) {
        Objects.requireNonNull(body, "body");
        if (body.world() != this)
            throw new IllegalArgumentException("Body of another world: " + body);
    }

    // Rounds a box in units to the pixels like a body (boxLeft... ; right and bottom excluded), refusing a box that a
    // body could not have
    void roundBox(float x, float y, float width, float height) {
        float pixelX = x * pixelsPerUnit;
        float pixelY = y * pixelsPerUnit;
        if (!Float.isFinite(pixelX) || !Float.isFinite(pixelY))
            throw new IllegalArgumentException("Position not finite: " + x + ", " + y);
        float pixelWidth = width * pixelsPerUnit;
        float pixelHeight = height * pixelsPerUnit;
        if (!(pixelWidth >= 0.5f) || !(pixelHeight >= 0.5f))
            throw new IllegalArgumentException("A box is at least one pixel wide and high, got " + width + " x "
                    + height + " units (" + pixelsPerUnit + " pixels per unit)");

        // Bounded floats rounded in long (Math.round would clamp a float out of the int range: refused instead)
        boolean bounded = Math.abs(pixelX) <= FIT_PIXEL_LIMIT && Math.abs(pixelY) <= FIT_PIXEL_LIMIT
                && pixelWidth <= FIT_PIXEL_LIMIT && pixelHeight <= FIT_PIXEL_LIMIT;
        long left = bounded ? Math.round((double) pixelX) : 0;
        long top = bounded ? Math.round((double) pixelY) : 0;
        long right = left + (bounded ? Math.round((double) pixelWidth) : 0);
        long bottom = top + (bounded ? Math.round((double) pixelHeight) : 0);
        if (!bounded || left < Integer.MIN_VALUE || top < Integer.MIN_VALUE || right > Integer.MAX_VALUE
                || bottom > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Box out of the pixels of a body: " + x + ", " + y + ", " + width
                    + " x " + height + " units (" + pixelsPerUnit + " pixels per unit)");

        boxLeft = left;
        boxTop = top;
        boxRight = right;
        boxBottom = bottom;
    }

    // The last box of roundBox, for a zone
    long boxLeft() {
        return boxLeft;
    }

    long boxTop() {
        return boxTop;
    }

    long boxRight() {
        return boxRight;
    }

    long boxBottom() {
        return boxBottom;
    }

    // Whether a box in pixels (right and bottom excluded, within the pixels of a body) overlaps no solid cell
    boolean fitsPixels(long left, long top, long right, long bottom) {
        int fit = fitPixels(left, top, right, bottom);
        if (fit == FIT_TOO_MANY_CELLS)
            throw boxTooLarge();
        if (fit == FIT_OUT_OF_CELLS)
            throw new IllegalArgumentException("Box out of the cells of the grid: pixel " + left + ", " + top);
        return fit == FIT_FREE;
    }

    // The refusal of a box covering more than MAX_FIT_CELLS cells (fitCovered, set by fitPixels)
    private IllegalArgumentException boxTooLarge() {
        return new IllegalArgumentException("Box too large: " + fitCovered + " cells of the grid, at most "
                + MAX_FIT_CELLS);
    }

    // Whether an actor overlaps a solid cell where it is, for the step: never throws, a box that fitsPixels would
    // refuse (more than MAX_FIT_CELLS cells, out of the cells) is not tested (false)
    boolean overlapsSolidCell(ArcadeBody body) {
        return fitPixels(body.x, body.y, (long) body.x + body.width, (long) body.y + body.height) == FIT_BLOCKED;
    }

    // FIT_FREE, FIT_BLOCKED, or why the box is not tested (FIT_TOO_MANY_CELLS with fitCovered, FIT_OUT_OF_CELLS)
    private int fitPixels(long left, long top, long right, long bottom) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return FIT_FREE;

        // Pixels from the origin of the grid, right and bottom excluded
        left -= cells.originX();
        top -= cells.originY();
        right -= cells.originX();
        bottom -= cells.originY();
        int size = cells.cellSize();
        long firstColumn = Math.floorDiv(left, size);
        long lastColumn = Math.floorDiv(right - 1, size);
        long firstRow = Math.floorDiv(top, size);
        long lastRow = Math.floorDiv(bottom - 1, size);
        long covered = (lastColumn - firstColumn + 1) * (lastRow - firstRow + 1);
        if (covered > MAX_FIT_CELLS) {
            fitCovered = covered;
            return FIT_TOO_MANY_CELLS;
        }
        if (firstColumn < Integer.MIN_VALUE || lastColumn > Integer.MAX_VALUE || firstRow < Integer.MIN_VALUE
                || lastRow > Integer.MAX_VALUE)
            return FIT_OUT_OF_CELLS;

        boolean boxes = cells.hasBoxes();
        int[] box = fitBox;
        // Counters in long: an int one would wrap after a last cell at Integer.MAX_VALUE
        for (long r = firstRow; r <= lastRow; ++r) {
            for (long c = firstColumn; c <= lastColumn; ++c) {
                int row = (int) r;
                int column = (int) c;
                if (cells.cell(column, row) != EArcadeCell.SOLID)
                    continue;
                int count = boxes ? cells.boxCount(column, row) : 0;
                if (count <= 0)
                    return FIT_BLOCKED;
                if (boxOverlaps(cells, column, row, count, box, left, top, right, bottom))
                    return FIT_BLOCKED;
            }
        }
        return FIT_FREE;
    }

    // Whether one of the solid boxes of a solid cell overlaps the box (pixels from the origin of the grid, right and
    // bottom excluded); out: the buffer of a box
    private static boolean boxOverlaps(IArcadeGrid cells, int column, int row, int count, int[] out, long left,
                                       long top, long right, long bottom) {
        long size = cells.cellSize();
        for (int i = 0; i < count; ++i) {
            cells.box(column, row, i, out);
            long boxLeft = column * size + out[0];
            long boxTop = row * size + out[1];
            if (boxLeft < right && boxLeft + out[2] > left && boxTop < bottom && boxTop + out[3] > top
                    && cells.boxKind(column, row, i) == EArcadeCell.SOLID)
                return true;
        }
        return false;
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

    /**
     * Adds a listener called before each step, after the ones added before it: the moves of the code for that step
     * (a platform on a path). One added during a call is called from the next step. Does nothing if it is already
     * there.
     * @return this world
     */
    public ArcadeWorld2D addStepListener(IArcadeStepListener stepListener) {
        Objects.requireNonNull(stepListener, "stepListener");
        for (IArcadeStepListener known : stepListeners) {
            if (known == stepListener)
                return this;
        }
        IArcadeStepListener[] next = Arrays.copyOf(stepListeners, stepListeners.length + 1);
        next[stepListeners.length] = stepListener;
        stepListeners = next;
        return this;
    }

    /**
     * Removes a listener added by {@link #addStepListener}; one removed during a call is still called at this step.
     * @return whether it was there
     */
    public boolean removeStepListener(IArcadeStepListener stepListener) {
        for (int i = 0; i < stepListeners.length; ++i) {
            if (stepListeners[i] == stepListener) {
                IArcadeStepListener[] next = new IArcadeStepListener[stepListeners.length - 1];
                System.arraycopy(stepListeners, 0, next, 0, i);
                System.arraycopy(stepListeners, i + 1, next, i, next.length - i);
                stepListeners = next;
                return true;
            }
        }
        return false;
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
        add(body);
        return body;
    }

    /**
     * Creates a kinematic solid (moved by the code: velocity, {@link ArcadeBody#moveBy}, {@link ArcadeBody#moveTo}),
     * without gravity, that blocks, pushes and carries the actors, and adds it to the world.
     * @param x      left side, in units
     * @param y      top side, in units
     * @param width  width in units (at least one pixel)
     * @param height height in units (at least one pixel)
     */
    public ArcadeBody createKinematic(float x, float y, float width, float height) {
        ArcadeBody body = new ArcadeBody(this, EArcadeRole.KINEMATIC, x, y, width, height);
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

        if (!body.counted) {
            body.counted = true;
            ++createdBodies;
        }
        body.inWorld = true;
        body.index = bodies.size();
        bodies.add(body);
        solver.moved(body);
        zones.added(body);
        // Drawn where it is put, not from where it was taken out
        body.resetInterpolation();
    }

    /**
     * Takes a body out of the world (an object picked up): no longer stepped nor colliding, its state kept, its
     * contacts forgotten; it is no longer the {@link ArcadeBody#ground} of the bodies standing on it (their contacts
     * follow at the next step). Does nothing for a body not in the world.
     * @return whether the body was in the world
     */
    public boolean remove(ArcadeBody body) {
        if (body == null || body.world() != this || !body.inWorld)
            return false;

        bodies.remove(body.index);
        for (int i = body.index; i < bodies.size(); ++i)
            bodies.get(i).index = i;
        body.inWorld = false;
        body.forgetContacts();
        solver.removed(body);
        zones.drop(body);
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody other = bodies.get(i);
            if (other.ground == body)
                other.ground = null;
        }
        // The bodies that rode it or dropped through it forget it at the next step
        return true;
    }

    /** The bodies in the world, in the order they are stepped (read-only view). */
    public List<ArcadeBody> bodies() {
        return bodiesView;
    }

    // ---- Zones ----

    /**
     * Creates a zone, a box that notices the bodies in it and blocks nothing, and adds it to the world. Rounded to the
     * pixels like {@link #fits(float, float, float, float)}, with the same refusals for the box itself.
     * @param x      left side, in units
     * @param y      top side, in units
     * @param width  width in units (at least one pixel)
     * @param height height in units (at least one pixel)
     */
    public ArcadeZone createZone(float x, float y, float width, float height) {
        ArcadeZone zone = new ArcadeZone(this, x, y, width, height);
        ++createdZones;
        zones.add(zone);
        return zone;
    }

    /**
     * Puts back a zone of this world removed by {@link #remove(ArcadeZone)}, after the zones already there. Its
     * listener is told, at the next step, the difference with what it was told before.
     * @throws IllegalArgumentException for a zone of another world
     * @throws IllegalStateException if it is already in the world
     */
    public void add(ArcadeZone zone) {
        Objects.requireNonNull(zone, "zone");
        if (zone.world() != this)
            throw new IllegalArgumentException("Zone of another world: " + zone);
        if (zone.inWorld)
            throw new IllegalStateException("Zone already in the world: " + zone);
        zones.add(zone);
    }

    /**
     * Takes a zone out of the world: empty at once, its listener told nothing more. Does nothing for a zone not in the
     * world.
     * @return whether the zone was in the world
     */
    public boolean remove(ArcadeZone zone) {
        if (zone == null || zone.world() != this || !zone.inWorld)
            return false;
        zones.remove(zone);
        return true;
    }

    /** The zones in the world, in the order they were added (read-only view). */
    public List<ArcadeZone> zones() {
        return zones.view();
    }

    // Called by ArcadeZone
    ArcadeZones zoneList() {
        return zones;
    }

    // ---- Step ----

    /**
     * The clock this world follows in {@link #step()}: the time of the game of the engine of the thread of its
     * creation by default ({@code null} without engine).
     */
    public IClock clock() {
        return clock;
    }

    /**
     * Gives this world its own clock: a child of the time of the game to pause or slow it down alone
     * ({@code Clock.child()}), or a clock of the game (replay, network). The time not stepped yet is forgotten.
     * @return this world
     */
    public ArcadeWorld2D setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        accumulated = 0;
        cutAt = Double.NaN;
        due = 0;
        steppedAt = Double.NaN;
        firstStepPending = false;
        uneven = false;
        movedBefore = Double.NaN;
        steadyFraction = 1f;
        return this;
    }

    /**
     * Runs the steps its clock grants at this tick ({@link #stepsDue()}), each of the fixed duration of a tick of the
     * engine of the thread ({@link GameTime#FixedDeltaTime()}): one at the normal speed, none in a pause or a freeze,
     * one tick out of two at half speed, two per tick at double speed. Called once per tick; a second call in the same
     * tick does nothing.
     * @throws IllegalStateException without a clock (a world created without engine) or outside the thread of an
     *                               engine
     */
    public void step() {
        int count = stepsDue();
        due = 0;
        float seconds = GameTime.FixedDeltaTime();
        for (int i = 0; i < count; ++i)
            step(seconds);
    }

    /**
     * The fixed steps its clock grants at this tick, not run yet by {@link #step()}: the time the clock moved since its
     * last tick is added to the time not stepped yet and cut into steps of {@link GameTime#FixedDeltaTime()}, at most
     * as many as {@link GameTime#maxGameDelta()} holds. A game whose own rules run once per step (commands of the
     * player, paths) calls them and {@link #step(float)} this many times instead of {@link #step()}.
     * @throws IllegalStateException without a clock (a world created without engine) or outside the thread of an
     *                               engine
     */
    public int stepsDue() {
        if (clock == null)
            throw new IllegalStateException("The world " + name + " has no clock (created without engine): setClock");
        if (!clock.advanced())
            return 0;
        double now = clock.now();
        if (now == cutAt)
            return due;

        // A new tick of the clock: its time is cut into steps
        cutAt = now;
        GameTime time = Engine.current().time();
        float fixed = time.fixedDeltaTime();
        int max = Math.max(1, (int) Math.ceil(time.maxGameDelta() / fixed - 1e-3));
        accumulated += clock.delta();
        // A step is taken a quarter early: the jitter of the real ticks does not give 0 then 2 steps
        int count = (int) Math.floor((accumulated + fixed * STEP_TOLERANCE) / fixed);
        if (count > max) {
            // More than the cap allows (a high scale): the rest is dropped, the game slows down instead of jumping
            count = max;
            accumulated = 0;
        } else {
            accumulated -= count * (double) fixed;
        }
        due = Math.max(0, count);
        boolean wasUneven = uneven;
        double moved = time.ticksMoved(clock);
        placeUneven(moved, now, fixed);
        if (due > 0 && wasUneven && !uneven) {
            // Back to a steady speed: from where the bodies were shown, not from the state before the step
            steppedAt = now;
            steppedSpan = due * (double) fixed;
            firstStepPending = false;
        } else if (due > 0) {
            steppedAt = now;
            steppedSpan = due * (double) fixed;
            firstStepPending = true;
        }
        // The end of the tick by its speed, not by its real duration, which trembles
        steadyFraction = moved > 1 - 1e-3 ? 1f : fractionAt(now + moved * fixed);
        return due;
    }

    // Before the steps of a tick, at a speed of the clock that gives no steady count of them: keeps where each body was
    // shown at the end of the last tick, and the place between the last two steps to reach at the end of this one
    private void placeUneven(double moved, double now, float fixed) {
        // Twice the same: the tick a freeze ends moves a part of a tick only once
        boolean wanted = Math.abs(moved - movedBefore) < 1e-3 && !IsSteady(moved);
        movedBefore = moved;
        if (!uneven && !wanted)
            return;

        float shownAt = uneven ? sampled : fractionAt(now);
        // A steady speed is taken back at a step only: until then, on to the last state
        uneven = wanted || due == 0;
        for (int i = 0; i < bodies.size(); ++i)
            bodies.get(i).keepShownPosition(shownAt, !uneven);
        // How far the time not stepped is, from the earliest a step is taken: a constant delay
        float reached = (float) Math.max(0.0, Math.min(1.0, accumulated / fixed + STEP_TOLERANCE));
        // Never back: at the start of a slow motion, the bodies may be shown further
        sampled = due > 0 ? reached : Math.max(shownAt, reached);
        cutSpan = clock.delta();
    }

    // Whether this speed gives the same count of steps at each tick, or a step every same count of ticks
    private static boolean IsSteady(double ticksMoved) {
        double ratio = ticksMoved >= 1 ? ticksMoved : 1 / ticksMoved;
        return Math.abs(ratio - Math.rint(ratio)) < 0.01;
    }

    // The part of the last steps passed at this time of the clock
    private float fractionAt(double clockTime) {
        if (Double.isNaN(steppedAt))
            return 1f;
        return (float) Math.max(0.0, Math.min(1.0, (clockTime - steppedAt) / steppedSpan));
    }

    // The frame drawn now shows the bodies from their place of the last tick to this part (sampled) of the last step
    boolean isDrawnUneven() {
        return uneven && time != null && time.isInterpolating();
    }

    float sampled() {
        return sampled;
    }

    // The same as they are during a tick: whether the bodies go toward this part (sampled) of the last step, or toward
    // the steady fraction of it
    boolean isUneven() {
        return uneven;
    }

    float steadyFraction() {
        return steadyFraction;
    }

    // Whether the step runs, its listener included: the bodies are not moved at once then
    boolean isStepping() {
        return stepping;
    }

    /**
     * Moves every body by this duration, whatever its clock: call it with the same duration at each step for a
     * deterministic result (tests, a game that steps the world itself, {@link #stepsDue()}).
     * @param seconds duration of the step (0 or more)
     */
    public void step(float seconds) {
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A step lasts 0 seconds or more, got " + seconds);
        if (stepping)
            throw new IllegalStateException("Step of the world asked during its step (by its listener)");

        if (clock != null && !Double.isNaN(steppedAt) && clock.advanced() && clock.now() != cutAt) {
            // The game steps the world itself now, without stepsDue: drawn from its last step, as if it always had
            steppedAt = Double.NaN;
            firstStepPending = false;
            uneven = false;
            movedBefore = Double.NaN;
            steadyFraction = 1f;
        }

        stepping = true;
        try {
            ++stepCount;
            // The state before the first step of a tick (several steps of a tick drawn as one move); every step of
            // a game that steps the world without stepsDue
            if (firstStepPending || uneven || Double.isNaN(steppedAt)) {
                for (int i = 0; i < bodies.size(); ++i)
                    bodies.get(i).keepPreviousPosition();
            }
            firstStepPending = false;
            IArcadeStepListener[] called = stepListeners;
            for (IArcadeStepListener stepListener : called)
                stepListener.beforeStep(this, seconds);
            if (grid != checkedGrid) {
                checkedGrid = grid;
                warnCutPixels(grid);
            }
            solver.step(seconds);
            // The zones before any listener: what they hold is the end of the step
            zones.read(solver);
            events.dispatch(listener);
            zones.tell();
        } finally {
            events.clear();
            stepping = false;
        }
    }

    /**
     * Where the frame drawn now is between the state before the steps of the last tick that granted some (0) and the
     * current one (1): the time of its clock since that tick plus the time it passed since its advance
     * ({@code IClock.sinceAdvance}), over the time of these steps, bounded. Even at full speed whatever the time not
     * stepped yet, smooth in a slow motion of one step every few ticks, fixed in a pause or a freeze; a world stepped
     * by the game without {@link #stepsDue()} goes from its last step, over one fixed step. At a speed that gives no
     * steady count of steps per tick (0.8, 0.3), the part of the tick instead: the bodies are drawn at a constant delay
     * of up to a step more ({@link ArcadeBody#drawPosition}), without a stop nor a jump. 1 outside of a frame, when
     * the interpolation is off ({@code GameTime.isInterpolating}) or without engine. The same for every body of the
     * world: a passenger and its platform move together.
     */
    public float drawFraction() {
        if (time == null || clock == null || !time.isInterpolating())
            return 1f;

        double since = clock.sinceAdvance();
        double fraction;
        if (uneven)
            fraction = (clock.now() - cutAt + since) / cutSpan;
        else if (Double.isNaN(steppedAt))
            fraction = since / time.fixedDeltaTime();
        else
            return fractionAt(clock.now() + since);
        return (float) Math.max(0.0, Math.min(1.0, fraction));
    }

    /**
     * The steps run since the creation of the world. A path given by the game ({@link ArcadeBody#moveTo} at each
     * step) computed from it stops with the physics.
     */
    public long stepCount() {
        return stepCount;
    }

    /**
     * Whether its clock grants at least one step at this tick not run yet ({@link #stepsDue()} above 0; read it
     * before {@link #step()}): false in a pause, a freeze,
     * or a tick of a slowed time without a step. A game whose commands only make sense with a step (a press of a key,
     * a timer in ticks) skips them when false, so that they are not applied again at each frame of the pause.
     */
    public boolean willStep() {
        return stepsDue() > 0;
    }

    // Called by ArcadeBody
    ArcadeSolver solver() {
        return solver;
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
     * Draws the bodies (box by role and settings, top of the one-way ones, arrow to the body they stand on, sides in
     * contact), the blocking cells around them and the zones enabled (in another color while a body is in them), in
     * units of the game, when {@link #isDebugDrawEnabled}; the bodies at their drawn position
     * ({@link ArcadeBody#drawPosition}): called in the display of the scene, the boxes stay on the sprites; called in
     * the update, at the state of the tick. The drawings last one frame. The camera of the view shows units of the
     * game.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (!debugDrawEnabled || draw == null || !draw.isEnabled())
            return;

        for (int i = 0; i < bodies.size(); ++i)
            debugDrawCells(draw, bodies.get(i));
        if (grid != null) {
            debugSets.clear();
            debugDrawZones(draw, grid);
        }
        for (int i = 0; i < zones.view().size(); ++i)
            debugDrawZone(draw, zones.view().get(i));

        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            body.drawPosition(debugPosition);
            float left = debugPosition.x;
            float top = debugPosition.y;
            float right = left + body.width / pixelsPerUnit;
            float bottom = top + body.height / pixelsPerUnit;
            draw.rect(left, top, right - left, bottom - top, debugColor(body));
            if (body.oneWay)
                draw.line(left, top, right, top, ONE_WAY_CELL_COLOR);

            // An arrow to the body it stands on
            ArcadeBody ground = body.ground;
            if (ground != null) {
                float x = (left + right) / 2;
                ground.drawPosition(debugPosition);
                draw.arrow(x, (top + bottom) / 2, x, debugPosition.y + ground.height / 2f / pixelsPerUnit,
                        GROUND_COLOR);
            }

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

    private void debugDrawZone(DebugDraw2D draw, ArcadeZone zone) {
        if (!zone.isEnabled())
            return;
        zone.drawPosition(debugPosition);
        draw.rect(debugPosition.x, debugPosition.y, zone.width(), zone.height(), debugColor(zone));
    }

    static Color4f debugColor(ArcadeZone zone) {
        return zone.isEmpty() ? EMPTY_ZONE_COLOR : ENTERED_ZONE_COLOR;
    }

    // The color of the box of a body in the debug drawing, by role and settings: an actor caught in the grid has its
    // own, a body of no category is a grating, an actor that is solid blocks
    static Color4f debugColor(ArcadeBody body) {
        if (body.role() == EArcadeRole.KINEMATIC)
            return body.categories != 0 ? KINEMATIC_COLOR : GRATING_COLOR;
        if (body.embedded)
            return EMBEDDED_COLOR;
        if (body.pushable)
            return PUSHABLE_COLOR;
        return (body.categories & CollisionCategories.SOLID_BIT) != 0 ? BLOCKING_COLOR : ACTOR_COLOR;
    }

    private static void setWholeCell(int[] box, int size) {
        box[0] = 0;
        box[1] = 0;
        box[2] = size;
        box[3] = size;
    }

    // The box of each enabled zone of the cut grids, once per set (the boxes of the cells they cut are drawn with
    // the cells)
    private void debugDrawZones(DebugDraw2D draw, IArcadeGrid cells) {
        if (cells instanceof StackedArcadeGrid) {
            List<IArcadeGrid> layers = ((StackedArcadeGrid) cells).layers();
            for (int i = 0; i < layers.size(); ++i)
                debugDrawZones(draw, layers.get(i));
        } else if (cells instanceof CutoutArcadeGrid) {
            CutoutArcadeGrid cut = (CutoutArcadeGrid) cells;
            debugDrawZones(draw, cut.base());
            if (debugSets.contains(cut.set()))
                return;
            debugSets.add(cut.set());
            List<CutoutZone2D> zones = cut.set().zones();
            for (int i = 0; i < zones.size(); ++i) {
                CutoutZone2D zone = zones.get(i);
                if (!zone.isEnabled())
                    continue;
                zone.bounds(debugBox);
                draw.rect(debugBox[0] / pixelsPerUnit, debugBox[1] / pixelsPerUnit, debugBox[2] / pixelsPerUnit,
                        debugBox[3] / pixelsPerUnit, CUTOUT_ZONE_COLOR);
            }
        }
    }

    // The blocking cells (or their boxes) of the grid within one cell around the body
    private void debugDrawCells(DebugDraw2D draw, ArcadeBody body) {
        IArcadeGrid cells = grid;
        if (cells == null)
            return;

        int size = cells.cellSize();
        int firstColumn = Math.floorDiv(body.x - cells.originX(), size) - 1;
        int lastColumn = Math.floorDiv(body.x + body.width - 1 - cells.originX(), size) + 1;
        int firstRow = Math.floorDiv(body.y - cells.originY(), size) - 1;
        int lastRow = Math.floorDiv(body.y + body.height - 1 - cells.originY(), size) + 1;
        for (int row = firstRow; row <= lastRow; ++row) {
            for (int column = firstColumn; column <= lastColumn; ++column) {
                EArcadeCell kind = cells.cell(column, row);
                float left = (cells.originX() + column * size) / pixelsPerUnit;
                float top = (cells.originY() + row * size) / pixelsPerUnit;
                if (kind == EArcadeCell.EMPTY)
                    continue;

                int count = cells.hasBoxes() ? cells.boxCount(column, row) : 0;
                for (int i = 0; i < Math.max(1, count); ++i) {
                    if (count > 0)
                        cells.box(column, row, i, debugBox);
                    else
                        setWholeCell(debugBox, size);
                    float boxLeft = left + debugBox[0] / pixelsPerUnit;
                    float boxTop = top + debugBox[1] / pixelsPerUnit;
                    float boxWidth = debugBox[2] / pixelsPerUnit;
                    EArcadeCell boxKind = count > 0 ? cells.boxKind(column, row, i) : kind;
                    if (boxKind == EArcadeCell.SOLID)
                        draw.rect(boxLeft, boxTop, boxWidth, debugBox[3] / pixelsPerUnit, SOLID_CELL_COLOR);
                    else
                        draw.line(boxLeft, boxTop, boxLeft + boxWidth, boxTop, ONE_WAY_CELL_COLOR);
                }
            }
        }
    }

    // The clock for the command physics: the time of the game, a child of a clock, one of the game, or none
    private String clockKind() {
        if (clock == null)
            return "none";
        Engine engine = Engine.currentOrNull();
        if (engine != null && clock == engine.time().game())
            return "game";
        return clock instanceof Clock ? "child" : "custom";
    }

    private JSONObject describe() {
        JSONObject data = new JSONObject()
                .put("name", name)
                .put("pixelsPerUnit", pixelsPerUnit)
                .put("gravity", new JSONArray().put(gravityX()).put(gravityY()))
                .put("bodies", bodies.size())
                .put("zones", zones.view().size())
                .put("clock", clockKind())
                .put("paused", clock != null && clock.isPaused())
                .put("frozen", clock != null && clock.isFrozen())
                .put("scale", clock != null ? clock.scale() : 1)
                .put("stepCount", stepCount)
                .put("draw", debugDrawEnabled);
        if (grid != null)
            data.put("grid", describeGrid(grid));
        return data;
    }

    // A grid for the command physics: a cut grid tells its base, its kept side and its zones, a stacked one its layers
    private static JSONObject describeGrid(IArcadeGrid grid) {
        JSONObject data = new JSONObject()
                .put("type", grid.getClass().getSimpleName())
                .put("cellSize", grid.cellSize())
                .put("origin", new JSONArray().put(grid.originX()).put(grid.originY()))
                .put("columns", grid.columns())
                .put("rows", grid.rows());
        if (grid instanceof CutoutArcadeGrid) {
            CutoutArcadeGrid cut = (CutoutArcadeGrid) grid;
            data.put("base", describeGrid(cut.base()))
                    .put("kept", cut.kept().name())
                    .put("zones", cut.set().zones().size())
                    .put("enabledZones", cut.set().enabledCount());
        } else if (grid instanceof StackedArcadeGrid) {
            JSONArray layers = new JSONArray();
            for (IArcadeGrid layer : ((StackedArcadeGrid) grid).layers())
                layers.put(describeGrid(layer));
            data.put("layers", layers);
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
                    .put("dropping", body.isDroppingThrough())
                    .put("embedded", body.embedded)
                    .put("categories", new JSONArray(collisionCategories.names(body.categories)))
                    .put("mask", new JSONArray(collisionCategories.names(body.mask)))
                    .put("pushable", body.pushable)
                    .put("oneWay", body.oneWay)
                    .put("passesOneWayCells", body.passesOneWayCells)
                    .put("incompressible", body.incompressible)
                    .put("gravityScale", body.gravityScale)
                    .put("stepHeightPixels", body.stepHeight)
                    .put("cornerCorrectionPixels", body.cornerCorrection)
                    .put("keepsCarrierVelocity", body.keepsCarrierVelocity)
                    .put("carrierVelocity", new JSONArray().put(body.carrierVelocityX).put(body.carrierVelocityY))
                    .put("restitution", body.restitution)
                    .put("bounceThreshold", body.bounceThreshold)
                    .put("timeScale", body.timeScale());
            // JSON has no infinite number: absent without limit
            if (!Float.isInfinite(body.maxFallSpeed))
                data.put("maxFallSpeed", body.maxFallSpeed);
            if (body.name() != null)
                data.put("name", body.name());
            if (body.ground != null)
                data.put("ground", body.ground.index);
            if (body.attachedTo != null)
                data.put("attachedTo", body.attachedTo.inWorld ? body.attachedTo.index : -1);
            array.put(data);
        }
        return array;
    }

    private JSONArray describeZones() {
        JSONArray array = new JSONArray();
        List<ArcadeZone> all = zones.view();
        for (int i = 0; i < all.size(); ++i) {
            ArcadeZone zone = all.get(i);
            JSONArray inside = new JSONArray();
            for (int j = 0; j < zone.inside.size(); ++j) {
                ArcadeBody body = zone.inside.get(j);
                inside.put(describeOwner(new JSONObject().put("index", body.index).put("role", body.role().name()),
                        body.name(), body.userData()));
            }
            JSONObject data = new JSONObject()
                    .put("index", i)
                    .put("position", new JSONArray().put(zone.x()).put(zone.y()))
                    .put("size", new JSONArray().put(zone.width()).put(zone.height()))
                    .put("pixel", new JSONArray().put(zone.left()).put(zone.top()))
                    .put("pixelSize", new JSONArray().put(zone.pixelWidth()).put(zone.pixelHeight()))
                    .put("categories", new JSONArray(collisionCategories.names(zone.mask())))
                    .put("enabled", zone.isEnabled())
                    .put("bodies", inside);
            if (zone.attachedTo() != null)
                data.put("attachedTo", zone.attachedTo().inWorld ? zone.attachedTo().index : -1);
            array.put(describeOwner(data, zone.name(), zone.userData()));
        }
        return array;
    }

    // Its name, and the object of the game it belongs to (its entity)
    private static JSONObject describeOwner(JSONObject data, String name, Object userData) {
        if (name != null)
            data.put("name", name);
        if (userData != null)
            data.put("owner", userData.toString());
        return data;
    }

    // The command physics reaches the members below through PhysicsAccess
    private static final class Access implements PhysicsAccess.IArcadeWorldAccess {
        @Override
        public JSONObject describe(ArcadeWorld2D world) { return world.describe(); }

        @Override
        public JSONArray describeBodies(ArcadeWorld2D world) { return world.describeBodies(); }

        @Override
        public JSONArray describeZones(ArcadeWorld2D world) { return world.describeZones(); }

        @Override
        public boolean isUnreadByZones(ArcadeBody body) { return body.world().zones.isUnread(body); }

        @Override
        public ArcadeBody makeBody(ArcadeWorld2D world, EArcadeRole role, float x, float y, float width,
                                   float height) {
            return new ArcadeBody(world, role, x, y, width, height);
        }

        @Override
        public void keepEvents(ArcadeBody body, BooleanSupplier wanted) {
            body.eventsWanted = wanted;
            if (wanted == null)
                body.keptEvents = null;
        }

        @Override
        public void tellEvents(ArcadeBody body, IArcadeListener listener) {
            if (body.keptEvents != null)
                body.keptEvents.tellKept(listener);
        }
    }
}
