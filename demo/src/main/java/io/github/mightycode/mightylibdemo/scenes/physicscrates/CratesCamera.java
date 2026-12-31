package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;

import java.util.function.Supplier;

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
    private final ITarget2D[] targets;
    private final Vector2f aim = new Vector2f();
    private int target;
    // The room of the target: BIG_ROOM, SMALL_ROOM or ROUTES_ROOM
    private float[] room;

    public CratesCamera(CratesLevel level, Camera2D camera) {
        this.level = level;
        follow = new FollowCamera2DComponent(camera).setSmoothing(SMOOTHING)
                .setDeadZone(DEAD_ZONE_WIDTH, DEAD_ZONE_HEIGHT).setOffset(0, OFFSET_Y)
                // Off (0) until "tweak set follow_camera.vertical_lock 0.6"
                .setVerticalLock(() -> target != 0 || this.level.player().isOnGround(), 0);
        targets = new ITarget2D[]{
                new BodyTarget(() -> this.level.carried() != null ? this.level.carried() : this.level.player()),
                new BodyTarget(() -> this.level.lastCarried() != null ? this.level.lastCarried() : this.level.player()),
                new BodyTarget(() -> this.level.horizontalTop()),
                new BodyTarget(() -> this.level.verticalTop()),
                new BodyTarget(() -> this.level.stone()),
                out -> out.set((CratesLevel.ROUTES_ROOM[0] + CratesLevel.ROUTES_ROOM[2]) / 2,
                        (CratesLevel.ROUTES_ROOM[1] + CratesLevel.ROUTES_ROOM[3]) / 2)};
        follow.setTarget(targets[0]);
        setRoom(CratesLevel.BIG_ROOM);
    }

    // The center of a body at its pixel, as its rectangle is drawn: at the tick, in the frame, and evenly in a slow
    // motion
    private static final class BodyTarget implements ITarget2D {
        private final Supplier<ArcadeBody> body;

        BodyTarget(Supplier<ArcadeBody> body) {
            this.body = body;
        }

        @Override
        public void position(Vector2f out) {
            center(body.get(), out);
        }

        @Override
        public void drawPosition(Vector2f out) {
            ArcadeBody followed = body.get();
            toCenter(followed, followed.drawPosition(out));
        }

        @Override
        public void steadyPosition(Vector2f out) {
            ArcadeBody followed = body.get();
            toCenter(followed, followed.steadyPosition(out));
        }

        private static void toCenter(ArcadeBody body, Vector2f corner) {
            float ppu = CratesLevel.PIXELS_PER_UNIT;
            corner.set((Math.round(corner.x * ppu) + body.pixelWidth() * 0.5f) / ppu,
                    (Math.round(corner.y * ppu) + body.pixelHeight() * 0.5f) / ppu);
        }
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
