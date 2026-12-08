package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector2fc;

import java.util.Objects;

/**
 * A 2D camera that follows a target. At each tick: the point of the target plus an offset, kept in a dead zone, kept
 * in the bounds (a room: the center of the room on an axis where it is smaller than the view), smoothed by an
 * exponential decay whose time is set per axis; when the camera rounds its view to the pixel
 * ({@link Camera2D#isPixelSnapped()}), the gap between the camera and the center it aims is rounded to the pixel too, so
 * that the target never moves back by a pixel on the screen while it moves at any speed, and the camera ends exactly
 * on the center it aims once the target stops; then a shake is added (it may show a bit out of the bounds).
 * <pre>
 * addUpdatable(new FollowCamera2DComponent(camera2D())
 *         .setTarget(out -&gt; out.set(body.x() + body.width() / 2, body.y() + body.height() / 2))
 *         .setSmoothing(0.15f).snapToTarget());
 * </pre>
 * Add it to a scene (Scene.addUpdatable): it moves the camera in its postUpdate, after the update of the scene (the
 * world moved there is followed without a tick of delay), by the fixed duration of a tick
 * ({@link GameTime#FixedDeltaTime()}): the camera moves at the pace of the world it follows. The component owns the
 * position of its camera; the rotation of the camera is ignored. Allocates nothing per tick.
 */
public final class FollowCamera2DComponent implements IUpdatable {
    // The time set covers 90 % of the gap: exp(-time / tau) = 0.1
    private static final float LN_10 = (float) Math.log(10.0);

    private final Camera2D camera;

    private ICameraTarget2D target;
    private final Vector2f offset = new Vector2f();
    private float deadZoneWidth, deadZoneHeight;
    private float smoothingX, smoothingY;

    private boolean bounded;
    private float minX, minY, maxX, maxY;

    private Shaking2D shake;
    private final Vector2f shakeOffset = new Vector2f();
    // The last view set had a shake: the next tick puts the view back without it
    private boolean shaken;

    // The point aimed this tick (target and offset), the center wanted (dead zone and bounds), the smoothed center
    private final Vector2f aim = new Vector2f();
    private final Vector2f goal = new Vector2f();
    private final Vector2f center = new Vector2f();
    // The gap goal - center shown, in pixels of the screen (rounded), the goal of the previous tick, the center shown
    private final Vector2f gap = new Vector2f();
    private final Vector2f previousGoal = new Vector2f();
    private final Vector2f shown = new Vector2f();

    /** Follows nothing until a target is given: the camera stays where it is. */
    public FollowCamera2DComponent(Camera2D camera) {
        this.camera = Objects.requireNonNull(camera, "camera");
        camera.getViewCenter(center);
        rest(center);
        aim.set(center);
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
    public FollowCamera2DComponent setTarget(ICameraTarget2D target) {
        this.target = target;
        return this;
    }

    /** Follows this point, read at each tick (the vector is kept, not copied); null: the camera stays where it is. */
    public FollowCamera2DComponent setTarget(Vector2fc point) {
        target = point == null ? null : out -> out.set(point);
        return this;
    }

    public ICameraTarget2D getTarget() {
        return target;
    }

    /** Added to the point of the target, in units of the world: (0, -2) shows more above the target. */
    public FollowCamera2DComponent setOffset(float x, float y) {
        offset.set(x, y);
        return this;
    }

    public Vector2f getOffset(Vector2f out) {
        return out.set(offset);
    }

    /**
     * A rectangle centered on the view, in parts of the view (0 to 1 on each axis, 0 by default): the camera does not
     * move while the aimed point stays in it, and moves so that the point stays on its border otherwise.
     */
    public FollowCamera2DComponent setDeadZone(float width, float height) {
        deadZoneWidth = part(width, "width");
        deadZoneHeight = part(height, "height");
        return this;
    }

    private static float part(float value, String name) {
        if (!(value >= 0f && value <= 1f))
            throw new IllegalArgumentException("The " + name + " of a dead zone is a part of the view, 0 to 1: " + value);
        return value;
    }

    public float getDeadZoneWidth() { return deadZoneWidth; }
    public float getDeadZoneHeight() { return deadZoneHeight; }

    /** The same smoothing on both axes, see {@link #setSmoothing(float, float)}. */
    public FollowCamera2DComponent setSmoothing(float seconds) {
        return setSmoothing(seconds, seconds);
    }

    /**
     * The time, in seconds, the camera takes to cover 90 % of its gap to the point it aims on each axis (an
     * exponential decay, the same whatever the duration of the ticks); 0, the default: the camera sticks to it.
     */
    public FollowCamera2DComponent setSmoothing(float secondsX, float secondsY) {
        smoothingX = time(secondsX);
        smoothingY = time(secondsY);
        return this;
    }

    private static float time(float seconds) {
        if (!(seconds >= 0f) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("A smoothing time is positive or zero, in seconds: " + seconds);
        return seconds;
    }

    public float getSmoothingX() { return smoothingX; }
    public float getSmoothingY() { return smoothingY; }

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

    public float getMinX() { return minX; }
    public float getMinY() { return minY; }
    public float getMaxX() { return maxX; }
    public float getMaxY() { return maxY; }

    /**
     * A shake added to the view after the bounds, in units of the world, without smoothing nor rounding of the gap: the
     * component updates it by its own time at each tick and forgets it once finished. null: no shake.
     */
    public FollowCamera2DComponent setShake(Shaking2D shake) {
        this.shake = shake;
        if (shake == null)
            shakeOffset.zero();
        return this;
    }

    /** The shake running, null once finished. */
    public Shaking2D getShake() {
        return shake;
    }

    /**
     * Puts the center of the view on the aimed point now (kept in the bounds), without smoothing nor dead zone: the
     * first tick, a change of room, a respawn. Without target, nothing changes.
     */
    public FollowCamera2DComponent snapToTarget() {
        if (target == null)
            return this;

        readAim();
        goal.set(aim);
        bound(goal);
        rest(goal);
        apply();
        return this;
    }

    /** Does nothing: the camera moves in {@link #postUpdate()}, after the update of the scene. */
    @Override
    public void update() {}

    /** Follows the target by the fixed duration of a tick of the engine of the current thread. */
    @Override
    public void postUpdate() {
        follow(GameTime.FixedDeltaTime());
    }

    /**
     * Moves the camera toward its target and updates the shake over this time, in seconds (0 or less: no move);
     * allocates nothing. Without target, the camera stays where it is shown.
     */
    public void follow(float seconds) {
        float time = Math.max(seconds, 0f);
        boolean shakes = updateShake(time);

        if (target == null) {
            // The next target is reached from where the camera is shown
            rest(shown);
            if (shakes)
                apply();
            return;
        }

        readAim();
        goal.x = outOfDeadZone(aim.x, center.x, deadZoneWidth * camera.getViewWidth() * 0.5f);
        goal.y = outOfDeadZone(aim.y, center.y, deadZoneHeight * camera.getViewHeight() * 0.5f);
        bound(goal);

        center.x = smooth(center.x, goal.x, smoothingX, time);
        center.y = smooth(center.y, goal.y, smoothingY, time);
        bound(center);

        if (camera.isPixelSnapped()) {
            float pixelsX = camera.getPixelsPerUnit() * camera.getZoomLevelX();
            float pixelsY = camera.getPixelsPerUnit() * camera.getZoomLevelY();
            gap.x = roundedGap(gap.x, (goal.x - center.x) * pixelsX, goal.x - previousGoal.x,
                    Math.max(1f, camera.getZoomLevelX()));
            gap.y = roundedGap(gap.y, (goal.y - center.y) * pixelsY, goal.y - previousGoal.y,
                    Math.max(1f, camera.getZoomLevelY()));
            shown.set(goal.x - gap.x / pixelsX, goal.y - gap.y / pixelsY);
            bound(shown);
        } else {
            gap.zero();
            shown.set(center);
        }
        previousGoal.set(goal);

        apply();
    }

    // Updates the shake; true when the view must be set for it (a shake now or in the last view set)
    private boolean updateShake(float seconds) {
        if (shake != null) {
            shake.update(seconds);
            shake.value(shakeOffset);
            if (shake.isFinished()) {
                shake = null;
                shakeOffset.zero();
            }
        }
        return shake != null || shaken;
    }

    private void apply() {
        shaken = shakeOffset.x != 0f || shakeOffset.y != 0f;
        camera.setViewCenter(shown.x + shakeOffset.x, shown.y + shakeOffset.y);
    }

    // A center kept in the bounds, for the size of the view now
    private void bound(Vector2f point) {
        if (!bounded)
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
     * The gap between the goal and the camera, in pixels of the screen, rounded to the nearest pixel (under half a
     * pixel: 0, the camera on its goal). The screen position of the target moves by the change of this gap: while the
     * goal moves, the gap does not go back against the move as long as the exact gap stays within the tolerance (a
     * pixel of the world in pixels of the screen, at least 1). A target on whole pixels of the world that moves by 2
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

    private void readAim() {
        target.position(aim);
        aim.add(offset);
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

    /** The point aimed at the last tick: the target and the offset, in units. */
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

    /** The gap between the goal and the center shown, in pixels of the screen (0 without rounding to the pixel). */
    public Vector2f getPixelGap(Vector2f out) {
        return out.set(gap);
    }

    public Camera2D getCamera() {
        return camera;
    }

    @Override
    public void unload() {}
}
