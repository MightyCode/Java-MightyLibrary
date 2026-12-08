package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector2fc;

import java.util.Objects;

/**
 * A 2D camera that follows a target: the center of its view goes to the point of the target (plus an offset), outside
 * a dead zone, smoothed by an exponential decay whose time is set per axis.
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

    // The point aimed this tick (target and offset), the center wanted (out of the dead zone) and the smoothed center
    private final Vector2f aim = new Vector2f();
    private final Vector2f goal = new Vector2f();
    private final Vector2f center = new Vector2f();

    /** Follows nothing until a target is given: the camera stays where it is. */
    public FollowCamera2DComponent(Camera2D camera) {
        this.camera = Objects.requireNonNull(camera, "camera");
        camera.getViewCenter(center);
        goal.set(center);
        aim.set(center);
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
     * Puts the center of the view on the aimed point now, without smoothing nor dead zone: the first tick, a change of
     * room, a respawn. Without target, nothing changes.
     */
    public FollowCamera2DComponent snapToTarget() {
        if (target == null)
            return this;

        readAim();
        goal.set(aim);
        center.set(aim);
        camera.setViewCenter(center.x, center.y);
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

    /** Moves the camera toward its target over this time, in seconds (0 or less: no move); allocates nothing. */
    public void follow(float seconds) {
        if (target == null)
            return;

        readAim();
        goal.x = outOfDeadZone(aim.x, center.x, deadZoneWidth * camera.getViewWidth() * 0.5f);
        goal.y = outOfDeadZone(aim.y, center.y, deadZoneHeight * camera.getViewHeight() * 0.5f);

        float time = Math.max(seconds, 0f);
        center.x = smooth(center.x, goal.x, smoothingX, time);
        center.y = smooth(center.y, goal.y, smoothingY, time);

        camera.setViewCenter(center.x, center.y);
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

    public Camera2D getCamera() {
        return camera;
    }

    @Override
    public void unload() {}
}
