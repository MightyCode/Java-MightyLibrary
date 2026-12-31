package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.DrawFraction;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.ICamera2DFrameHook;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.internal.CameraFollowers;
import io.github.mightycode.mightylib.tweaks.BoolTweak;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.Vector2Tweak;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.joml.Vector2fc;

import java.util.Objects;
import java.util.Random;
import java.util.function.BooleanSupplier;

/**
 * A 2D camera that follows a target. At each tick: the point of the target plus an offset, kept in a dead zone, kept
 * in the bounds (a room: the center of the room on an axis where it is smaller than the view), smoothed by an
 * exponential decay whose time is set per axis; when the camera rounds its view to the pixel
 * ({@link Camera2D#isPixelSnapped()}), the gap between the camera and the center it aims is rounded to the pixel too, so
 * that the target never moves back by a pixel on the screen while it moves at any speed, and the camera ends exactly
 * on the center it aims once the target stops; then a shake is added (it may show a bit out of the bounds).
 * <pre>
 * addUpdatable(new FollowCamera2DComponent(camera2D())
 *         .setTarget(player.centerTarget())
 *         .setSmoothing(0.15f).snapToTarget());
 * </pre>
 * Add it to a scene (Scene.addUpdatable): it moves the camera in its postUpdate, after the update of the scene (the
 * world moved there is followed without a tick of delay), by the fixed duration of a tick at the pace of its clock
 * ({@link #setClock}: the game clock of its engine by default): the camera moves at the pace of the world it follows,
 * by the same step at each tick at the normal speed (replayed alike), and holds with its
 * shake in a pause or a freeze (a smoothing of 0 still keeps it on its target). In a slow motion it reads its target
 * where the frames of the tick go ({@link ITarget2D#steadyPosition}), not at the last step. The component owns the
 * position of its camera; the rotation of the camera is ignored. Allocates nothing per tick.
 * <p>
 * Between two ticks, at each frame ({@link Camera2D#setFrameHook}), each axis on its own (a target that runs and jumps
 * is still followed exactly in x): when the gap between the center shown and the point of the target is the same at the
 * last two ticks (stuck to its target, or pushed by the edge of its dead zone), the drawn center is the point of the
 * target as drawn ({@link ITarget2D#drawPosition}) plus that gap, the camera follows exactly the target drawn;
 * otherwise (smoothing, still in its dead zone, against a bound) it goes from the center shown at the last tick to the
 * one of this tick by the time of its clock ({@link #setClock}), held with it in a pause or a freeze.
 * Then the bounds and the shake. The position kept by the camera ({@code Camera2D.getCamPosRef}) stays that of the
 * tick. {@link #snapToTarget()} and a new target are drawn at once.
 * <p>
 * For a platformer, the camera can also look ahead of a target that moves ({@link #setLookahead}) and wait for the
 * landing before it follows a jump ({@link #setVerticalLock}).
 * <p>
 * Its settings are tweakable values of a group {@code follow_camera} (command {@code tweak}): {@code smoothing},
 * {@code dead_zone}, {@code offset}, {@code lookahead}, {@code lookahead_smoothing}, {@code vertical_lock} and
 * {@code bounds} (the bounds given kept or not); the setters give their defaults, a value tweaked wins until reset, and
 * is taken at the next tick. {@link #unload()} closes the group.
 * <p>
 * Debug: the command {@code camera} and {@link DebugInfoCamera2D} (information {@code follow}) show the follow of the
 * camera; {@link #debugDraw(DebugDraw2D)} draws the dead zone, the bounds, the goal and the aimed point.
 */
public final class FollowCamera2DComponent implements IUpdatable {
    private static final Color4f DEAD_ZONE_COLOR = new Color4f(0.3f, 0.9f, 1f, 1f);
    private static final Color4f BOUNDS_COLOR = new Color4f(1f, 0.55f, 0.15f, 1f);
    private static final Color4f GOAL_COLOR = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f AIM_COLOR = new Color4f(1f, 0.3f, 0.6f, 1f);

    // The time set covers 90 % of the gap: exp(-time / tau) = 0.1
    private static final float LN_10 = (float) Math.log(10.0);

    // Two gaps to the target closer than this, in virtual pixels, are the same one: with 10 pixels per unit, the
    // rounding of the floats alone makes them differ (it does not shrink with a finer surface)
    private static final float SAME_GAP_PIXELS = 0.01f;

    // The most the camera looks ahead, in parts of the view: a target moved far at once (a teleport) is no speed
    private static final float MAX_LOOKAHEAD = 0.25f;
    private static final float DEFAULT_LOOKAHEAD_SMOOTHING = 0.5f;

    private final Camera2D camera;

    private ITarget2D target;
    private final TweakGroup tweaks;
    private final Vector2Tweak offset;
    private final Vector2Tweak deadZone;
    private final Vector2Tweak smoothing;
    private final Vector2Tweak lookahead;
    private final FloatTweak lookaheadSmoothing;
    private final FloatTweak verticalLock;
    private final BoolTweak boundsKept;

    // Null without vertical lock
    private BooleanSupplier onGround;

    private boolean bounded;
    private float minX, minY, maxX, maxY;

    private final ShakeCamera2DComponent shake;
    private final Vector2f shakeOffset = new Vector2f();
    // The last view set had a shake: the next tick puts the view back without it
    private boolean shaken;

    private boolean debugDrawEnabled;

    // The point followed this tick (target and offset), the point aimed (locked to the ground, then ahead of it), the
    // center wanted (dead zone and bounds), the smoothed center
    private final Vector2f point = new Vector2f();
    private final Vector2f aim = new Vector2f();
    private final Vector2f goal = new Vector2f();
    private final Vector2f center = new Vector2f();
    // The gap goal - center shown, in pixels of the surface (rounded), the goal of the previous tick, the center shown
    private final Vector2f gap = new Vector2f();
    // The pixels of the surface per virtual pixel the gap was counted with
    private int gapSurfaceScale = 1;
    private final Vector2f previousGoal = new Vector2f();
    private final Vector2f shown = new Vector2f();
    // The point locked to the ground at the last tick, whose moves give the speed looked ahead by; how far ahead, and
    // the same in whole pixels of the surface when the view is rounded
    private final Vector2f locked = new Vector2f();
    private final Vector2f lead = new Vector2f();
    private final Vector2f leadPixels = new Vector2f();
    // The next point read is no move of the previous one (a new target, a jump of the camera)
    private boolean pointReset = true;
    // The center shown minus the point followed at the last tick and at the one before, and the centers shown at these
    // ticks: the frames are drawn between them
    private final Vector2f targetGap = new Vector2f();
    private final Vector2f previousTargetGap = new Vector2f();
    private final Vector2f tickShown = new Vector2f();
    private final Vector2f previousShown = new Vector2f();
    // The next tick starts the gap drawn anew (a new target)
    private boolean gapReset = true;
    private final Vector2f drawnAim = new Vector2f();
    private final Vector2f drawnCenter = new Vector2f();
    // The time of the engine of its creation (frame drawn), null without engine
    private final GameTime time;
    // The clock its postUpdate follows at the pace of, and the time that weighs its ticks (GameTime.ticksMoved); null
    // without engine (the fixed duration of a tick)
    private IClock clock;
    private GameTime clockTime;
    // Where a frame is between the last two centers shown, by the time of the clock
    private final DrawFraction drawFraction = new DrawFraction();
    private final ICamera2DFrameHook frameHook = ignored -> placeForFrame();

    /**
     * Follows nothing until a target is given: the camera stays where it is. Its shake draws from
     * the stream {@code effects()} of the current engine ({@code Engine.random()}).
     */
    public FollowCamera2DComponent(Camera2D camera) {
        this(camera, EngineRandom.Effects());
    }

    /**
     * Follows nothing until a target is given: the camera stays where it is. Its shake draws from this random (a seeded
     * one replays the same offsets).
     */
    public FollowCamera2DComponent(Camera2D camera, Random random) {
        this.camera = Objects.requireNonNull(camera, "camera");
        shake = new ShakeCamera2DComponent(camera, random, true);
        tweaks = Tweaks.group("follow_camera");
        smoothing = tweaks.vector2Value("smoothing", 0f, 0f)
                .describe("Seconds to cover 90 % of the gap to the target, per axis (0: stuck to it)");
        deadZone = tweaks.vector2Value("dead_zone", 0f, 0f)
                .describe("Rectangle centered on the view where the target moves the camera not, in parts of the view");
        offset = tweaks.vector2Value("offset", 0f, 0f)
                .describe("Added to the point of the target, in units of the world");
        lookahead = tweaks.vector2Value("lookahead", 0f, 0f)
                .describe("Seconds of the move of the target the camera looks ahead by, per axis (0: none)");
        lookaheadSmoothing = tweaks.floatValue("lookahead_smoothing", DEFAULT_LOOKAHEAD_SMOOTHING)
                .describe("Seconds to cover 90 % of a change of what the camera looks ahead by");
        verticalLock = tweaks.floatValue("vertical_lock", 0f)
                .describe("Part of the view the target jumps in without moving the camera (0: jumps are followed)");
        boundsKept = tweaks.boolValue("bounds", true)
                .describe("The view stays in the bounds given by the game");
        camera.getViewCenter(center);
        rest(center);
        aim.set(center);
        Engine engine = Engine.currentOrNull();
        time = engine != null ? engine.time() : null;
        clock = time != null ? time.game() : null;
        clockTime = time;
        camera.setFrameHook(frameHook);
        CameraFollowers.register(camera, this);
    }

    // The camera shown on this point, at rest on it
    private void rest(Vector2fc point) {
        center.set(point);
        goal.set(point);
        previousGoal.set(point);
        shown.set(point);
        gap.zero();
    }

    /** The point followed, read at each tick; null: the camera stays where it is (a target lost). */
    public FollowCamera2DComponent setTarget(ITarget2D target) {
        this.target = target;
        gapReset = true;
        pointReset = true;
        return this;
    }

    /** Follows this point, read at each tick (the vector is kept, not copied); null: the camera stays where it is. */
    public FollowCamera2DComponent setTarget(Vector2fc point) {
        return setTarget(point == null ? null : out -> out.set(point));
    }

    public ITarget2D getTarget() {
        return target;
    }

    /** Added to the point of the target, in units of the world: (0, -2) shows more above the target. */
    public FollowCamera2DComponent setOffset(float x, float y) {
        offset.setDefault(x, y);
        return this;
    }

    public Vector2f getOffset(Vector2f out) {
        return offset.get(out);
    }

    /**
     * A rectangle centered on the view, in parts of the view (0 to 1 on each axis, 0 by default): the camera does not
     * move while the aimed point stays in it, and moves so that the point stays on its border otherwise.
     */
    public FollowCamera2DComponent setDeadZone(float width, float height) {
        deadZone.setDefault(part(width, "width"), part(height, "height"));
        return this;
    }

    private static float part(float value, String name) {
        if (!(value >= 0f && value <= 1f))
            throw new IllegalArgumentException("The " + name + " of a dead zone is a part of the view, 0 to 1: " + value);
        return value;
    }

    /** The width of the dead zone in parts of the view, a tweaked value kept between 0 and 1. */
    public float getDeadZoneWidth() { return clampPart(deadZone.x()); }
    /** The height of the dead zone in parts of the view, a tweaked value kept between 0 and 1. */
    public float getDeadZoneHeight() { return clampPart(deadZone.y()); }

    private static float clampPart(float value) {
        return value >= 0f ? Math.min(value, 1f) : 0f;
    }

    /** The same smoothing on both axes, see {@link #setSmoothing(float, float)}. */
    public FollowCamera2DComponent setSmoothing(float seconds) {
        return setSmoothing(seconds, seconds);
    }

    /**
     * The time, in seconds, the camera takes to cover 90 % of its gap to the point it aims on each axis (an
     * exponential decay, the same whatever the duration of the ticks); 0, the default: the camera sticks to it.
     */
    public FollowCamera2DComponent setSmoothing(float secondsX, float secondsY) {
        smoothing.setDefault(time(secondsX), time(secondsY));
        return this;
    }

    private static float time(float seconds) {
        if (!(seconds >= 0f) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A smoothing time is positive or zero, in seconds: " + seconds);
        return seconds;
    }

    /** The smoothing of the width in seconds, a tweaked value below 0 read as 0. */
    public float getSmoothingX() { return Math.max(smoothing.x(), 0f); }
    /** The smoothing of the height in seconds, a tweaked value below 0 read as 0. */
    public float getSmoothingY() { return Math.max(smoothing.y(), 0f); }

    /**
     * The camera looks ahead of a target that moves: it aims the point the target would reach in this time at its speed
     * of now, on each axis, at most a quarter of the view away; back on the target once it stops. 0, the default: none.
     * {@code setLookahead(0.4f, 0)} shows a runner more of what comes. The changes are smoothed apart from the camera
     * ({@link #setLookaheadSmoothing}): a target that turns back does not throw the view on the other side.
     */
    public FollowCamera2DComponent setLookahead(float secondsX, float secondsY) {
        lookahead.setDefault(time(secondsX), time(secondsY));
        return this;
    }

    /** The time looked ahead by in width, in seconds, a tweaked value below 0 read as 0. */
    public float getLookaheadX() { return Math.max(lookahead.x(), 0f); }
    /** The time looked ahead by in height, in seconds, a tweaked value below 0 read as 0. */
    public float getLookaheadY() { return Math.max(lookahead.y(), 0f); }

    /**
     * The time, in seconds, to cover 90 % of a change of what the camera looks ahead by ({@link #setLookahead}), 0.5 by
     * default; 0: the camera jumps ahead as soon as the target starts.
     */
    public FollowCamera2DComponent setLookaheadSmoothing(float seconds) {
        lookaheadSmoothing.setDefault(time(seconds));
        return this;
    }

    /** The smoothing of what the camera looks ahead by, in seconds, a tweaked value below 0 read as 0. */
    public float getLookaheadSmoothing() { return Math.max(lookaheadSmoothing.get(), 0f); }

    /**
     * A jump does not move the camera in height: while the target is in the air, the camera keeps aiming the height it
     * left the ground at, and goes to the new one at the landing (with a vertical smoothing, or it jumps there). A
     * target that goes away from this height, up or down, by more than half this part of the view is followed again: a
     * fall is never out of sight.
     * <pre>
     * follow.setVerticalLock(player::isOnGround, 0.6f);
     * </pre>
     *
     * @param onGround whether the target is on the ground, read at each tick on the main thread
     * @param height   the part of the view the target moves in, 0 to 1; 0: no lock
     */
    public FollowCamera2DComponent setVerticalLock(BooleanSupplier onGround, float height) {
        this.onGround = Objects.requireNonNull(onGround, "onGround");
        if (!(height >= 0f && height <= 1f))
            throw new IllegalArgumentException("The height of a vertical lock is a part of the view, 0 to 1: " + height);
        verticalLock.setDefault(height);
        return this;
    }

    /** The part of the view a jump does not move the camera in, a tweaked value kept between 0 and 1; 0 without lock. */
    public float getVerticalLock() {
        return onGround == null ? 0f : clampPart(verticalLock.get());
    }

    /**
     * The room the view stays in, in units of the world (rotation ignored): on an axis where the room is smaller than
     * the view, the camera stays on the center of the room. After a change of room, {@link #snapToTarget()} jumps
     * into it at once (the camera is put in the bounds without smoothing anyway).
     */
    public FollowCamera2DComponent setBounds(float minX, float minY, float maxX, float maxY) {
        if (!(minX <= maxX && minY <= maxY) || Float.isInfinite(maxX - minX) || Float.isInfinite(maxY - minY))
            throw new IllegalArgumentException("Bounds from (" + minX + ", " + minY + ") to (" + maxX + ", " + maxY
                    + "): a minimum is at most its maximum, both finite");
        this.minX = minX;
        this.minY = minY;
        this.maxX = maxX;
        this.maxY = maxY;
        bounded = true;
        return this;
    }

    /** The camera goes anywhere. */
    public FollowCamera2DComponent clearBounds() {
        bounded = false;
        return this;
    }

    /** Bounds were given (and not cleared). */
    public boolean hasBounds() {
        return bounded;
    }

    /** The view stays in the bounds now: bounds given, and kept by the tweakable value {@code bounds}. */
    public boolean isBounded() {
        return bounded && boundsKept.get();
    }

    public float getMinX() { return minX; }
    public float getMinY() { return minY; }
    public float getMaxX() { return maxX; }
    public float getMaxY() { return maxY; }

    /**
     * The shake of the camera, added to the view after the bounds, in units of the world, without smoothing nor
     * rounding of the gap: this component advances it by its own time at each tick
     * ({@code shake().shake(0.3f, 2, 2)} on this component). It never moves the camera itself.
     */
    public ShakeCamera2DComponent shake() {
        return shake;
    }

    /**
     * Puts the center of the view on the target and its offset now (kept in the bounds), without smoothing, dead zone,
     * lookahead nor vertical lock: the first tick, a change of room, a respawn. Without target, nothing changes.
     */
    public FollowCamera2DComponent snapToTarget() {
        if (target == null)
            return this;

        pointReset = true;
        lead.zero();
        leadPixels.zero();
        readAim(0f);
        goal.set(aim);
        bound(goal);
        rest(goal);
        keepTargetGap(true);
        apply();
        return this;
    }

    /** Does nothing: the camera moves in {@link #postUpdate()}, after the update of the scene. */
    @Override
    public void update() {}

    /**
     * The clock whose time {@link #postUpdate()} follows by: that of the world followed (a child clock that pauses or
     * slows down with it), the real clock for a camera that goes on in a pause. The game clock of the engine of its
     * creation by default (given again to come back to it); never null. Main thread of the engine.
     */
    public FollowCamera2DComponent setClock(IClock clock) {
        return setClock(clock, Engine.current().time());
    }

    // Package-private for the tests: the time whose ticks weigh those of the clock
    FollowCamera2DComponent setClock(IClock clock, GameTime time) {
        this.clock = Objects.requireNonNull(clock, "clock");
        clockTime = Objects.requireNonNull(time, "time");
        drawFraction.reset();
        return this;
    }

    /**
     * Follows the target by the fixed duration of a tick times the ticks of the game its clock moved
     * ({@link GameTime#ticksMoved}): a steady step at the normal speed, 0 in a pause or a freeze, shorter in a slow
     * motion (see {@link #follow}).
     */
    @Override
    public void postUpdate() {
        follow(clockTime != null ? (float) (clockTime.fixedDeltaTime() * clockTime.ticksMoved(clock))
                                 : GameTime.FixedDeltaTime());
    }

    /**
     * Moves the camera toward its target and updates the shake over this time, in seconds (0 or less: the smoothing
     * and the shake do not advance, but a smoothing of 0 still puts the camera on its goal, and the dead zone and the
     * bounds still apply); allocates nothing. Without target, the camera stays where it is shown.
     */
    public void follow(float seconds) {
        float time = Math.max(seconds, 0f);
        boolean shakes = updateShake(time);

        if (target == null) {
            // The next target is reached from where the camera is shown
            rest(shown);
            lead.zero();
            leadPixels.zero();
            if (shakes)
                apply();
            return;
        }

        readAim(time);
        goal.x = outOfDeadZone(aim.x, center.x, getDeadZoneWidth() * camera.getViewWidth() * 0.5f);
        goal.y = outOfDeadZone(aim.y, center.y, getDeadZoneHeight() * camera.getViewHeight() * 0.5f);
        bound(goal);

        center.x = smooth(center.x, goal.x, getSmoothingX(), time);
        center.y = smooth(center.y, goal.y, getSmoothingY(), time);
        bound(center);

        if (camera.isPixelSnapped()) {
            float pixelsX = camera.getSurfacePixelsPerUnitX();
            float pixelsY = camera.getSurfacePixelsPerUnitY();
            int surfaceScale = Math.round(pixelsX / (camera.getPixelsPerUnit() * camera.getZoomLevelX()));
            if (surfaceScale != gapSurfaceScale) {
                // Counted in other pixels
                gap.zero();
                gapSurfaceScale = surfaceScale;
            }
            gap.x = roundedGap(gap.x, (goal.x - center.x) * pixelsX, goal.x - previousGoal.x,
                    Math.max(1f, camera.getZoomLevelX() * surfaceScale));
            gap.y = roundedGap(gap.y, (goal.y - center.y) * pixelsY, goal.y - previousGoal.y,
                    Math.max(1f, camera.getZoomLevelY() * surfaceScale));
            shown.set(goal.x - gap.x / pixelsX, goal.y - gap.y / pixelsY);
            bound(shown);
        } else {
            gap.zero();
            shown.set(center);
        }
        previousGoal.set(goal);
        if (time > 0f) {
            drawFraction.updated(clock, time);
            keepTargetGap(gapReset);
        } else if (gapReset || !shown.equals(tickShown)) {
            // Moved while its time stands still (a new target, a view resized in a pause): shown there at once
            keepTargetGap(true);
        }

        apply();
    }

    // The gap of this tick between the center shown and the point followed; anew: drawn from it at once
    private void keepTargetGap(boolean anew) {
        if (anew) {
            previousTargetGap.set(shown).sub(point);
            previousShown.set(shown);
        } else {
            previousTargetGap.set(targetGap);
            previousShown.set(tickShown);
        }
        targetGap.set(shown).sub(point);
        tickShown.set(shown);
        gapReset = false;
    }

    // A frame drawn between two ticks, on each axis: the target as drawn plus its gap when the gap did not change (stuck
    // to it), else between the last two centers shown by the time of its clock (a target that gives no drawPosition
    // stays still in the dead zone). One axis never decides for the other: with a target drawn on whole pixels, the way
    // between two centers is rounded at other frames than the target, which would tremble by a pixel in x at each jump.
    // Bounded, then the shake; the view only, the position kept stays that of the tick
    private void placeForFrame() {
        if (target == null || gapReset || time == null || !time.isInterpolating()) {
            camera.clearDrawnPosition();
            return;
        }

        drawnCenter.set(previousShown).lerp(tickShown, drawFraction.get(time, clock));
        boolean keptX = isSameGap(previousTargetGap.x, targetGap.x, camera.getZoomLevelX());
        boolean keptY = isSameGap(previousTargetGap.y, targetGap.y, camera.getZoomLevelY());
        if (keptX || keptY) {
            target.drawPosition(drawnAim);
            if (keptX)
                drawnCenter.x = drawnAim.x + offset.x() + targetGap.x;
            if (keptY)
                drawnCenter.y = drawnAim.y + offset.y() + targetGap.y;
        }
        bound(drawnCenter);
        camera.setDrawnViewCenter(drawnCenter.x + shakeOffset.x, drawnCenter.y + shakeOffset.y);
    }

    private boolean isSameGap(float previous, float gap, float zoom) {
        return Math.abs(gap - previous) * camera.getPixelsPerUnit() * zoom <= SAME_GAP_PIXELS;
    }

    // Updates the shake; true when the view must be set for it (a shake now or in the last view set)
    private boolean updateShake(float seconds) {
        shake.advance(seconds);
        shake.offset(shakeOffset);
        return shake.isShaking() || shaken;
    }

    private void apply() {
        shaken = shakeOffset.x != 0f || shakeOffset.y != 0f;
        camera.setViewCenter(shown.x + shakeOffset.x, shown.y + shakeOffset.y);
    }

    // A center kept in the bounds, for the size of the view now
    private void bound(Vector2f point) {
        if (!isBounded())
            return;
        point.x = bound(point.x, minX, maxX, camera.getViewWidth());
        point.y = bound(point.y, minY, maxY, camera.getViewHeight());
    }

    private static float bound(float center, float min, float max, float size) {
        if (max - min <= size)
            return (min + max) * 0.5f;
        float half = size * 0.5f;
        return Math.max(min + half, Math.min(max - half, center));
    }

    /*
     * The gap between the goal and the camera, in pixels of the surface, rounded to the nearest pixel (under half a
     * pixel: 0, the camera on its goal). The screen position of the target moves by the change of this gap: while the
     * goal moves, the gap does not go back against the move as long as the exact gap stays within the tolerance (a
     * pixel of the world in pixels of the surface, at least 1). A target on whole pixels of the world that moves by 2
     * then 3 of them makes the exact gap swing by less than one of them: it never trembles back by a pixel.
     */
    private static float roundedGap(float previous, float exact, float goalMove, float tolerance) {
        float rounded = Math.signum(exact) * (float) Math.floor(Math.abs(exact) + 0.5f);
        float change = rounded - previous;
        if (change != 0f && goalMove != 0f && (change > 0f) != (goalMove > 0f)
                && Math.abs(previous - exact) <= tolerance)
            return previous;
        return rounded;
    }

    // In a slow motion, a target that moves by a step every few ticks is read where the frames of this tick show it at
    // their end: a smoothed camera would else go by jerks around the target drawn
    private void readAim(float seconds) {
        if (time == null || MainUtilsAccess.time().drawsBetweenTicks(time))
            target.steadyPosition(point);
        else
            target.position(point);
        point.add(offset.x(), offset.y());

        // In the air the height of the last tick is kept, pushed by the target as the center by its dead zone
        aim.set(point);
        float lock = getVerticalLock();
        if (lock > 0f && !pointReset && !onGround.getAsBoolean())
            aim.y = outOfDeadZone(point.y, locked.y, lock * camera.getViewHeight() * 0.5f);

        // The move of the locked point: a jump that is not followed is not looked ahead of
        if (!pointReset && seconds > 0f) {
            lead.x = lookAhead(lead.x, aim.x - locked.x, getLookaheadX(), camera.getViewWidth(), seconds);
            lead.y = lookAhead(lead.y, aim.y - locked.y, getLookaheadY(), camera.getViewHeight(), seconds);
        }
        locked.set(aim);
        pointReset = false;

        if (camera.isPixelSnapped()) {
            float pixelsX = camera.getSurfacePixelsPerUnitX();
            float pixelsY = camera.getSurfacePixelsPerUnitY();
            leadPixels.x = wholeLead(leadPixels.x, lead.x * pixelsX, pixelsX / camera.getPixelsPerUnit());
            leadPixels.y = wholeLead(leadPixels.y, lead.y * pixelsY, pixelsY / camera.getPixelsPerUnit());
            aim.add(leadPixels.x / pixelsX, leadPixels.y / pixelsY);
        } else {
            leadPixels.zero();
            aim.add(lead);
        }
    }

    private float lookAhead(float lead, float move, float ahead, float viewSize, float seconds) {
        float most = viewSize * MAX_LOOKAHEAD;
        float wanted = Math.max(-most, Math.min(most, move / seconds * ahead));
        return smooth(lead, wanted, getLookaheadSmoothing(), seconds);
    }

    // The lead in whole pixels of the surface, kept while the exact one is within a pixel of the world (at least one of
    // the surface): the speed of a target on whole pixels swings from a tick to the next, the view must not
    private static float wholeLead(float previous, float exact, float worldPixel) {
        if (Math.abs(exact) < 0.5f)
            return 0f;
        if (Math.abs(previous - exact) <= Math.max(1f, worldPixel))
            return previous;
        return Math.signum(exact) * (float) Math.floor(Math.abs(exact) + 0.5f);
    }

    // The center that keeps the aimed point at most halfSize away from it
    private static float outOfDeadZone(float aim, float center, float halfSize) {
        if (aim > center + halfSize)
            return aim - halfSize;
        if (aim < center - halfSize)
            return aim + halfSize;
        return center;
    }

    // An exponential decay of the gap: the same after one tick of 2 dt as after two of dt
    private static float smooth(float current, float goal, float smoothing, float seconds) {
        if (smoothing <= 0f)
            return goal;
        float keep = (float) Math.exp(-seconds * LN_10 / smoothing);
        return goal + (current - goal) * keep;
    }

    /** The point aimed at the last tick: the target and the offset, locked in height and looked ahead of, in units. */
    public Vector2f getAim(Vector2f out) {
        return out.set(aim);
    }

    /** The center wanted at the last tick (the aimed point kept in the dead zone), in units. */
    public Vector2f getGoal(Vector2f out) {
        return out.set(goal);
    }

    /** The smoothed center of the view, in units. */
    public Vector2f getCenter(Vector2f out) {
        return out.set(center);
    }

    /** The center of the view set at the last tick before the shake (the smoothed center, its gap rounded), in units. */
    public Vector2f getShownCenter(Vector2f out) {
        return out.set(shown);
    }

    /**
     * The gap between the goal and the center shown, in pixels of the surface (0 without rounding to the pixel): virtual
     * pixels, or window pixels with {@code ESurfaceResolution.WINDOW}.
     */
    public Vector2f getPixelGap(Vector2f out) {
        return out.set(gap);
    }

    public Camera2D getCamera() {
        return camera;
    }

    /** Whether {@link #debugDraw} draws (off by default). */
    public boolean isDebugDrawEnabled() {
        return debugDrawEnabled;
    }

    public FollowCamera2DComponent setDebugDrawEnabled(boolean enabled) {
        debugDrawEnabled = enabled;
        return this;
    }

    /**
     * Draws, in units of the world, the dead zone around the smoothed center (where the follow measures it), the bounds
     * kept, the goal (a cross) and the aimed point (a circle, with a target) when {@link #isDebugDrawEnabled}: call it
     * at each tick after the follow (in the postUpdate of the scene, after super.postUpdate(); the drawings last one
     * frame). The camera of the view shows units of the world.
     */
    public void debugDraw(DebugDraw2D draw) {
        if (!debugDrawEnabled || draw == null || !draw.isEnabled())
            return;

        float pixel = 1f / (camera.getPixelsPerUnit() * camera.getZoomLevelX());
        float deadWidth = getDeadZoneWidth() * camera.getViewWidth();
        float deadHeight = getDeadZoneHeight() * camera.getViewHeight();
        if (deadWidth > 0f || deadHeight > 0f)
            draw.rect(center.x - deadWidth * 0.5f, center.y - deadHeight * 0.5f, deadWidth, deadHeight,
                    DEAD_ZONE_COLOR);
        if (isBounded())
            draw.rect(minX, minY, maxX - minX, maxY - minY, BOUNDS_COLOR);
        draw.cross(goal.x, goal.y, 6f * pixel, GOAL_COLOR);
        if (target != null)
            draw.circle(aim.x, aim.y, 3f * pixel, AIM_COLOR);
    }

    /** The tweakable settings of the component. */
    public TweakGroup tweaks() {
        return tweaks;
    }

    /**
     * Closes the group of its tweakable values (listed by the command {@code tweak} until then); the command
     * {@code camera} no longer shows the follow of the camera.
     */
    @Override
    public void unload() {
        tweaks.close();
        if (camera.getFrameHook() == frameHook) {
            camera.setFrameHook(null);
            camera.clearDrawnPosition();
        }
        CameraFollowers.unregister(camera, this);
    }
}
