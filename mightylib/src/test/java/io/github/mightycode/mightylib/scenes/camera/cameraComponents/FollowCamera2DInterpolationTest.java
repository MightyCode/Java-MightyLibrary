package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The camera that follows drawn between two ticks: stuck = exactly the target drawn, otherwise between its last two
 * centers shown by the time of its clock (smoothed, on a slowed or paused world, still in its dead zone whatever its
 * target), each axis on its own (a runner that jumps does not tremble by a pixel), the bounds kept,
 * a snap or a new target without trail, the position kept by the camera that of the tick, nothing without
 * interpolation, nothing drawn once unloaded.
 */
@ExtendWith(BareEngineExtension.class)
class FollowCamera2DInterpolationTest {
    private static final float EPSILON = 1e-4f;

    private final AtomicLong now = new AtomicLong();
    private GameTime time;
    private long tickNanos;
    private Camera2D camera;
    // The point of the tick and the one drawn
    private final Vector2f point = new Vector2f(15f, 8.4375f);
    private final Vector2f drawnPoint = new Vector2f(15f, 8.4375f);
    private final ITarget2D target = new ITarget2D() {
        @Override
        public void position(Vector2f out) {
            out.set(point);
        }

        @Override
        public void drawPosition(Vector2f out) {
            out.set(drawnPoint);
        }
    };

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, now::get);
        tickNanos = Math.round(time.fixedDeltaTime() * 1e9);
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
        camera.setPixelSnap(EPixelSnap.OFF);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    private void tick(FollowCamera2DComponent follow) {
        now.addAndGet(tickNanos);
        MainUtilsAccess.time().tick(time);
        follow.follow(time.fixedDeltaTime());
    }

    // A frame drawn at this fraction of the tick: the views prepare their cameras
    private void frame(float fraction) {
        now.addAndGet(Math.round(tickNanos * fraction));
        MainUtilsAccess.time().beginFrame(time, true);
        camera.prepareFrame();
    }

    private Vector2f drawn() {
        return camera.getDrawnViewCenter(new Vector2f());
    }

    private static void assertVector(float x, float y, Vector2f actual) {
        assertEquals(x, actual.x, EPSILON, "x of " + actual);
        assertEquals(y, actual.y, EPSILON, "y of " + actual);
    }

    @Test
    void stuckToItsTargetTheCameraIsExactlyOnTheTargetDrawn() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        point.set(20f, 10f);
        tick(follow);
        drawnPoint.set(18f, 9.5f);
        frame(0.5f);
        assertTrue(camera.isDrawnPosition());
        assertVector(18f, 9.5f, drawn());
        assertVector(20f, 10f, camera.getViewCenter(new Vector2f()));
        assertVector(18f, 9.5f, camera.screenToWorld(240, 135, new Vector2f()));
        follow.unload();
        assertFalse(camera.isDrawnPosition(), "unloaded: the view of the position kept");
    }

    // At a steady speed the camera is ahead by the same gap: on the target drawn plus this gap, in the frames too. In
    // the air the height does not move between the ticks either
    @Test
    void aheadOfItsTargetTheCameraFollowsTheTargetDrawn() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target)
                .setLookahead(10f * time.fixedDeltaTime(), 0f).setLookaheadSmoothing(0f)
                .setVerticalLock(() -> false, 1f).snapToTarget();
        for (int i = 0; i < 2; ++i) {
            point.add(0.25f, -0.5f);
            tick(follow);
        }
        drawnPoint.set(15.3f, 7.7f);
        frame(0.2f);
        assertVector(15.3f + 2.5f, 8.4375f, drawn());
        follow.unload();
    }

    // Smoothed: the gap to the target changes at each tick, the camera goes from its last center shown to this one
    @Test
    void smoothedTheCameraGoesBetweenItsLastTwoCenters() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.2f)
                .snapToTarget();
        point.set(20f, 8.4375f);
        tick(follow);
        float shown1 = follow.getShownCenter(new Vector2f()).x;
        point.set(21f, 8.4375f);
        tick(follow);
        float shown2 = follow.getShownCenter(new Vector2f()).x;
        assertNotEquals(shown1 - 20f, shown2 - 21f, EPSILON);

        drawnPoint.set(20.25f, 8.4375f);
        frame(0.25f);
        assertEquals(shown1 + (shown2 - shown1) * 0.25f, drawn().x, EPSILON);
        follow.unload();
    }

    // Each axis on its own: stuck to its target in x while its gap changes in y (smoothed, then held by the edge of the
    // room), the camera stays exactly on the target drawn in x
    @Test
    void anAxisFollowsTheTargetDrawnWhateverTheOtherDoes() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0f, 0.2f)
                .snapToTarget();
        float shown1 = follow.getShownCenter(new Vector2f()).y;
        point.set(20f, 10f);
        tick(follow);
        float shown2 = follow.getShownCenter(new Vector2f()).y;
        drawnPoint.set(18f, 9f);
        frame(0.25f);
        assertVector(18f, shown1 + (shown2 - shown1) * 0.25f, drawn());

        follow.setSmoothing(0f).setBounds(0, 0, 100, 16.875f);
        point.set(22f, 7f);
        tick(follow);
        drawnPoint.set(20.5f, 9f);
        frame(0.25f);
        assertEquals(20.5f, drawn().x, EPSILON);
        follow.unload();
    }

    // To the pixel of the world, 16 per unit
    private static void toPixel(Vector2f point) {
        point.set(Math.round(point.x * 16f) / 16f, Math.round(point.y * 16f) / 16f);
    }

    // A run at a steady speed with jumps, smoothed, 165 frames per second, the view and the target on whole pixels: the
    // target drawn is rounded from the exact move, which the way between two rounded centers does not give. Once the
    // camera runs as fast as its target, the target does not move by a pixel in x on the screen
    @Test
    void aRunnerThatJumpsDoesNotTrembleOnTheScreen() {
        camera.setPixelSnap(EPixelSnap.ON);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.2f)
                .snapToTarget();
        float seconds = time.fixedDeltaTime();
        Vector2f start = new Vector2f(point), exact = new Vector2f(point), previous = new Vector2f();
        long frameNanos = 1_000_000_000L / 165, nextFrame = frameNanos;
        int warmUp = 60, jump = 40, moves = 0;
        float screenX = Float.NaN;
        for (int t = 1; t <= warmUp + 3 * jump; ++t) {
            now.set(t * tickNanos);
            MainUtilsAccess.time().tick(time);
            previous.set(exact);
            float inJump = t <= warmUp ? 0f : (float) ((t - warmUp) % jump) / jump;
            exact.set(start.x + 9.5f * t * seconds, start.y - 4f * 4f * inJump * (1f - inJump));
            point.set(exact);
            toPixel(point);
            follow.follow(seconds);
            for (; nextFrame < (t + 1) * tickNanos; nextFrame += frameNanos) {
                now.set(nextFrame);
                MainUtilsAccess.time().beginFrame(time, true);
                previous.lerp(exact, time.tickFraction(), drawnPoint);
                toPixel(drawnPoint);
                camera.prepareFrame();
                float x = Math.round(camera.worldToScreen(drawnPoint.x, drawnPoint.y, new Vector2f()).x);
                if (t > warmUp && x != screenX && !Float.isNaN(screenX))
                    ++moves;
                screenX = x;
            }
        }
        assertEquals(0, moves, "moves of the runner in x on the screen");
        follow.unload();
    }

    // 10 pixels per unit: no float holds these positions exactly, and the same gap in pixels is not the same float from
    // one tick to the next. The camera still follows exactly the target drawn
    @Test
    void theRoundingOfTheFloatsIsNotAChangeOfTheGap() {
        camera.setPixelsPerUnit(10f);
        camera.setPixelSnap(EPixelSnap.ON);
        point.set(10f, 10f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.2f)
                .snapToTarget();
        for (int t = 1; t <= 400; ++t) {
            point.x = Math.round(100f + 152f * time.fixedDeltaTime() * t) / 10f;
            tick(follow);
            // The camera first catches up with the speed of its target
            if (t <= 60)
                continue;
            // Not on the way between the last two centers: a camera that takes it is seen
            drawnPoint.set(point.x - 0.1f, point.y);
            frame(1f);
            float gap = follow.getShownCenter(new Vector2f()).x - point.x;
            assertEquals(drawnPoint.x + gap, drawn().x, 1e-3f, "x drawn at tick " + t);
        }
        follow.unload();
    }

    // Smoothed on a slowed world: between its last two centers by the time of that world, held where the last frame was
    // in its pause, as the world itself
    @Test
    void smoothedTheCameraIsDrawnByTheTimeOfItsClock() {
        Clock world = time.game().child();
        world.setScale(0.5f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.2f)
                .setClock(world).snapToTarget();
        float shown1 = follow.getShownCenter(new Vector2f()).x;
        point.set(20f, 8.4375f);
        now.addAndGet(tickNanos);
        MainUtilsAccess.time().tick(time);
        follow.postUpdate();
        float shown2 = follow.getShownCenter(new Vector2f()).x;
        assertTrue(shown2 > shown1);
        frame(0.25f);
        assertEquals(shown1 + (shown2 - shown1) * 0.25f, drawn().x, EPSILON);

        world.pause();
        frame(0.25f);
        assertEquals(shown1, drawn().x, EPSILON, "paused: the time of the world since its tick is no longer counted");
        now.addAndGet(tickNanos);
        MainUtilsAccess.time().tick(time);
        follow.postUpdate();
        frame(0.5f);
        assertEquals(shown1, drawn().x, EPSILON, "the same at every tick of the pause");
        follow.unload();
    }

    // A smoothed camera on a body in a slow motion of a step every few ticks: once it runs as fast as the body, the body
    // drawn stays at the same place on the screen. Without interpolation, the camera reads the position of the step
    @ParameterizedTest
    @ValueSource(floats = {0.5f, 0.25f, 0.8f, 0.3f})
    void smoothedInASlowMotionTheCameraDoesNotSwingAroundTheBody(float scale) {
        time.game().setScale(scale);
        try {
            ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16f);
            ArcadeBody body = world.createActor(0, 0, 1, 1).setGravityScale(0).setVelocity(10f, 0);
            FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(body.centerTarget())
                    .setSmoothing(0.15f).snapToTarget();
            Vector2f place = new Vector2f();
            float least = Float.POSITIVE_INFINITY, most = Float.NEGATIVE_INFINITY;
            for (int t = 1; t <= 300; ++t) {
                now.set(t * tickNanos);
                MainUtilsAccess.time().tick(time);
                world.step();
                follow.postUpdate();
                for (int f = 0; f < 4; ++f) {
                    now.set(t * tickNanos + f * tickNanos / 4);
                    MainUtilsAccess.time().beginFrame(time, true);
                    camera.prepareFrame();
                    float gap = drawn().x - body.drawPosition(place).x;
                    if (t > 200) {
                        least = Math.min(least, gap);
                        most = Math.max(most, gap);
                    }
                }
            }
            assertEquals(0f, (most - least) * 16f, 0.05f, "swing of the body on the screen, in pixels");

            MainUtilsAccess.time().beginFrame(time, false);
            now.addAndGet(tickNanos);
            MainUtilsAccess.time().tick(time);
            world.step();
            follow.postUpdate();
            assertEquals(body.x() + 0.5f, follow.getAim(place).x, EPSILON, "without interpolation: the last step");
            follow.unload();
        } finally {
            time.game().setScale(1f);
            MainUtilsAccess.time().beginFrame(time, true);
        }
    }

    // In its dead zone the camera stays still between two ticks, whether its target is drawn between them or not
    @Test
    void inItsDeadZoneTheCameraStaysStill() {
        ITarget2D lambda = out -> out.set(point);
        for (ITarget2D followed : new ITarget2D[] {lambda, target}) {
            point.set(15f, 8.4375f);
            FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(followed)
                    .setDeadZone(0.5f, 0.5f).snapToTarget();
            Vector2f still = follow.getShownCenter(new Vector2f());
            for (int t = 1; t <= 3; ++t) {
                point.set(15f + t, 8.4375f);
                drawnPoint.set(15f + t - 0.5f, 8.4375f);
                tick(follow);
                frame(0.5f);
                assertVector(still.x, still.y, drawn());
            }
            follow.unload();
        }
    }

    @Test
    void theBoundsAreKeptBetweenTwoTicks() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target)
                .setBounds(0, 0, 40, 16.875f).snapToTarget();
        point.set(24f, 8.4375f);
        tick(follow);
        drawnPoint.set(30f, 8.4375f);
        frame(0.5f);
        assertVector(25f, 8.4375f, drawn());
        follow.unload();
    }

    // A snap or a new target: drawn at once, never from the gap of the tick before
    @Test
    void aSnapOrANewTargetIsDrawnWithoutTrail() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.5f)
                .snapToTarget();
        point.set(25f, 8.4375f);
        tick(follow);
        point.set(5f, 8.4375f);
        drawnPoint.set(5f, 8.4375f);
        follow.snapToTarget();
        frame(0.5f);
        assertVector(5f, 8.4375f, drawn());

        Vector2f other = new Vector2f(40f, 8.4375f);
        follow.setTarget(other);
        frame(0.1f);
        assertFalse(camera.isDrawnPosition(), "the new target waits for its tick: the view of the tick");
        tick(follow);
        Vector2f shown = follow.getShownCenter(new Vector2f());
        frame(0.5f);
        assertVector(shown.x, shown.y, drawn());
        follow.unload();
    }

    @Test
    void withoutInterpolationTheViewIsThatOfTheTick() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        point.set(20f, 10f);
        tick(follow);
        drawnPoint.set(18f, 9.5f);
        MainUtilsAccess.time().beginFrame(time, false);
        camera.prepareFrame();
        assertFalse(camera.isDrawnPosition());
        assertVector(20f, 10f, drawn());

        follow.unload();
        assertNull(camera.getFrameHook(), "unloaded: the camera is no longer placed");
    }

    // Stuck and smoothed: placing the view of a frame allocates nothing
    @Test
    void placingAFrameAllocatesNothing() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        point.set(20f, 10f);
        tick(follow);
        frame(0.5f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                camera.prepareFrame();
        }, 2000);
        follow.setSmoothing(0.2f);
        point.set(22f, 10f);
        tick(follow);
        frame(0.5f);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                camera.prepareFrame();
        }, 2000);
        follow.unload();
    }
}
