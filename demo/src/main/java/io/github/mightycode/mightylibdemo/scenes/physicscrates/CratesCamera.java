package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.ICameraTarget2D;
import org.joml.Vector2f;

/**
 * The camera of a {@link CratesLevel}: a {@link FollowCamera2DComponent} (smoothed, small dead zone, a unit above the
 * target) bounded to the room of its target, and the targets it goes through. The first one is the player, or what
 * the player carries. {@link #update} after the tick of the level, then the component follows (its postUpdate in a
 * scene, {@code follow(seconds)} in a test).
 */
public final class CratesCamera {
    public static final float SMOOTHING = 0.15f;
    public static final float DEAD_ZONE_WIDTH = 0.1f, DEAD_ZONE_HEIGHT = 0.2f;
    public static final float OFFSET_Y = -1f;

    private static final String[] NAMES = {"player (or what it carries)", "crate carried or dropped",
            "crate of the horizontal platform", "crate of the vertical platform", "stone", "room of routes"};

    private CratesLevel level;
    private final FollowCamera2DComponent follow;
    private final ICameraTarget2D[] targets;
    private final Vector2f aim = new Vector2f();
    private int target;
    // The room of the target: BIG_ROOM, SMALL_ROOM or ROUTES_ROOM
    private float[] room;

    public CratesCamera(CratesLevel level, Camera2D camera) {
        this.level = level;
        follow = new FollowCamera2DComponent(camera).setSmoothing(SMOOTHING)
                .setDeadZone(DEAD_ZONE_WIDTH, DEAD_ZONE_HEIGHT).setOffset(0, OFFSET_Y);
        targets = new ICameraTarget2D[]{
                out -> center(this.level.carried() != null ? this.level.carried() : this.level.player(), out),
                out -> center(this.level.lastCarried() != null ? this.level.lastCarried() : this.level.player(), out),
                out -> center(this.level.horizontalTop(), out),
                out -> center(this.level.verticalTop(), out),
                out -> center(this.level.stone(), out),
                out -> out.set((CratesLevel.ROUTES_ROOM[0] + CratesLevel.ROUTES_ROOM[2]) / 2,
                        (CratesLevel.ROUTES_ROOM[1] + CratesLevel.ROUTES_ROOM[3]) / 2)};
        follow.setTarget(targets[0]);
        setRoom(CratesLevel.BIG_ROOM);
    }

    // The center of the body at its pixel position (the one drawn), without allocation
    static Vector2f center(ArcadeBody body, Vector2f out) {
        return out.set((body.pixelX() + body.pixelWidth() * 0.5f) / CratesLevel.PIXELS_PER_UNIT,
                (body.pixelY() + body.pixelHeight() * 0.5f) / CratesLevel.PIXELS_PER_UNIT);
    }

    /** Follows a new level from its player, the camera on it at once. */
    public void setLevel(CratesLevel level) {
        this.level = level;
        target = 0;
        follow.setTarget(targets[0]);
        setRoom(CratesLevel.BIG_ROOM);
    }

    public FollowCamera2DComponent follow() {
        return follow;
    }

    /** The next target, the first after the last. */
    public void nextTarget() {
        target = (target + 1) % targets.length;
        follow.setTarget(targets[target]);
    }

    public String targetName() {
        return NAMES[target];
    }

    /** After the tick of the level, before the follow: the bounds of the room of the target; a change jumps into it. */
    public void update() {
        targets[target].position(aim);
        float[] now = aim.x > CratesLevel.ROUTES_ROOM[0] ? CratesLevel.ROUTES_ROOM
                : aim.x > CratesLevel.SMALL_ROOM[0] ? CratesLevel.SMALL_ROOM : CratesLevel.BIG_ROOM;
        if (now != room)
            setRoom(now);
    }

    private void setRoom(float[] bounds) {
        room = bounds;
        follow.setBounds(bounds[0], bounds[1], bounds[2], bounds[3]).snapToTarget();
    }

    /** Takes the camera follow out of the command {@code camera follow}, its tweaks closed. */
    public void unload() {
        follow.unload();
    }
}
