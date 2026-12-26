package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRouteMover;
import io.github.mightycode.mightylib.physics.route.ERouteMode;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.test.Allocations;
import io.github.mightycode.mightylib.test.TestCameras;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The acceptance of the basic 2D physics, the display at the pixel and the follow camera: the script of the scene of
// the crates played without GL, a camera of 480 x 270 in INTEGER at 16 pixels per unit following after each tick as
// in the scene; each rule checked at each tick of the phase it concerns
class CratesLevelTest {
    private static final float TICK = 1f / 60f;
    private static final int PPU = CratesLevel.PIXELS_PER_UNIT;

    private final CratesScript script = CratesLevel.script();
    private final CratesInput input = new CratesInput();
    private final List<CratesLevel> levels = new ArrayList<>();
    private final List<CratesCamera> cameras = new ArrayList<>();

    private CratesLevel level;
    private Camera2D camera;
    private CratesCamera crateCamera;

    // Called after each tick and its follow, with the step just played and its phase
    private interface TickCheck {
        void after(int step, String phase);
    }

    private void start() {
        level = new CratesLevel("crates-test", TICK);
        camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(PPU);
        crateCamera = new CratesCamera(level, camera);
        levels.add(level);
        cameras.add(crateCamera);
    }

    // The order of a tick of the scene: the level, then the camera (its postUpdate)
    private void tick(int step) {
        script.write(step, input);
        level.tick(input);
        crateCamera.update();
        crateCamera.follow().follow(TICK);
    }

    private void play(TickCheck check) {
        start();
        for (int step = 0; step < script.length(); ++step) {
            tick(step);
            check.after(step, script.phaseName(script.phaseIndex(step)));
        }
    }

    @AfterEach
    void unload() {
        for (CratesCamera each : cameras)
            each.unload();
        for (CratesLevel each : levels)
            each.unload();
    }

    private static int right(ArcadeBody body) {
        return body.pixelX() + body.pixelWidth();
    }

    private static int bottom(ArcadeBody body) {
        return body.pixelY() + body.pixelHeight();
    }

    private static String at(int step) {
        return " at the step " + step;
    }

    // ---- Platforms ----

    @Test
    void thePlatformsCarryTheirStacksWithoutGap() {
        int[][] gaps = new int[5][];
        boolean[] moved = new boolean[2];
        int[] first = new int[2];
        play((step, phase) -> {
            ArcadeBody[] crates = {level.horizontalStack[0], level.horizontalStack[1], level.horizontalStack[2],
                    level.verticalStack[0], level.verticalStack[1]};
            for (int i = 0; i < crates.length; ++i) {
                ArcadeBody platform = i < 3 ? level.horizontal.body() : level.vertical.body();
                int[] gap = {crates[i].pixelX() - platform.pixelX(), crates[i].pixelY() - platform.pixelY()};
                if (gaps[i] == null)
                    gaps[i] = gap;
                assertArrayEquals(gaps[i], gap, "gap of the crate " + i + " to its platform" + at(step));
            }
            if (step == 0) {
                first[0] = level.horizontal.body().pixelX();
                first[1] = level.vertical.body().pixelY();
            }
            moved[0] |= level.horizontal.body().pixelX() != first[0];
            moved[1] |= level.vertical.body().pixelY() != first[1];
        });
        assertTrue(moved[0] && moved[1], "both platforms moved");
        // On their platform, stacked: the gaps are those of a stack of crates of 16 pixels
        assertArrayEquals(new int[]{16, -16}, gaps[0]);
        assertArrayEquals(new int[]{16, -48}, gaps[2]);
        assertArrayEquals(new int[]{16, -32}, gaps[4]);
    }

    // ---- Push ----

    @Test
    void theStackFollowsThePusherPixelForPixel() {
        int[] previous = new int[3];
        boolean[] touched = new boolean[1];
        int[] pushed = new int[1];
        play((step, phase) -> {
            ArcadeBody player = level.player;
            ArcadeBody bottom = level.pushedStack[0];
            ArcadeBody top = level.pushedStack[1];
            if (phase.equals("push")) {
                assertEquals(4, player.pixelX() - previous[0], "the player runs at 4 pixels per tick" + at(step));
                if (right(player) == bottom.pixelX())
                    touched[0] = true;
                if (touched[0]) {
                    assertEquals(bottom.pixelX(), right(player), "the crate stays against the pusher" + at(step));
                    assertEquals(bottom.pixelX() - previous[1], top.pixelX() - previous[2],
                            "the top crate moves by the pixels of the bottom one" + at(step));
                    assertEquals(bottom.pixelX(), top.pixelX(), "the stack stays aligned" + at(step));
                    assertEquals(bottom.pixelY() - 16, top.pixelY(), "the top crate stays on the bottom one" + at(step));
                    pushed[0] += bottom.pixelX() - previous[1];
                }
            }
            previous[0] = player.pixelX();
            previous[1] = bottom.pixelX();
            previous[2] = top.pixelX();
        });
        assertTrue(touched[0], "the player reached the stack");
        assertTrue(pushed[0] >= 64, "the stack was pushed by " + pushed[0] + " pixels");
    }

    @Test
    void theTopCrateAlonePushedFromTheStepFallsFromTheEdge() {
        int[] still = new int[6];
        int[] previousTop = new int[1];
        boolean[] pushed = new boolean[1];
        play((step, phase) -> {
            ArcadeBody[] others = {level.pushedStack[0], level.pushedStack[1], level.stepBottom};
            if (phase.equals("jump over") || phase.equals("push top")) {
                for (int i = 0; i < others.length; ++i) {
                    assertEquals(still[2 * i], others[i].pixelX(), "crate " + i + " does not move" + at(step));
                    assertEquals(still[2 * i + 1], others[i].pixelY(), "crate " + i + " does not move" + at(step));
                }
                ArcadeBody top = level.stepTop;
                boolean onTheBottomOne = bottom(top) == level.stepBottom.pixelY()
                        && top.pixelX() < right(level.stepBottom);
                if (top.pixelX() != previousTop[0] && onTheBottomOne) {
                    pushed[0] = true;
                    assertEquals(top.pixelX(), right(level.player), "the top crate stays against the pusher"
                            + at(step));
                }
            } else {
                for (int i = 0; i < others.length; ++i) {
                    still[2 * i] = others[i].pixelX();
                    still[2 * i + 1] = others[i].pixelY();
                }
            }
            previousTop[0] = level.stepTop.pixelX();

            if (step == script.phaseEnd("push top") - 1) {
                ArcadeBody top = level.stepTop;
                assertTrue(top.pixelX() >= right(level.stepBottom), "the top crate left the bottom one: " + top);
                assertEquals(bottom(level.stepBottom), bottom(top), "the top crate fell to the floor: " + top);
                assertTrue(top.isOnGround());
            }
        });
        assertTrue(pushed[0], "the top crate was pushed");
    }

    // ---- Player ----

    @Test
    void thePlayerJumpsThroughTheOneWayPlatformAndLandsOnIt() {
        // The one-way tiles of the row 18: their top at 288 pixels
        int platformTop = 18 * PPU;
        boolean[] below = new boolean[1];
        boolean[] through = new boolean[1];
        play((step, phase) -> {
            if (!phase.equals("one-way"))
                return;
            ArcadeBody player = level.player;
            if (bottom(player) > platformTop)
                below[0] = true;
            if (below[0] && bottom(player) < platformTop && player.velocityY() < 0)
                through[0] = true;
            if (step == script.phaseEnd("one-way") - 1) {
                assertEquals(platformTop, bottom(player), "the player stands on the one-way platform");
                assertTrue(player.isOnGround());
            }
        });
        assertTrue(below[0] && through[0], "the player went up through the one-way platform");
    }

    @Test
    void theKnockbackPushesThePlayerWithoutSteering() {
        int start = script.phaseStart("knockback") + 1;
        int ticks = CratesLevel.KNOCKBACK_TICKS.get();
        int[] previous = new int[1];
        play((step, phase) -> {
            ArcadeBody player = level.player;
            // Facing left (the tick before), thrown to the right; the run of the player does not steer meanwhile
            if (step >= start && step <= start + ticks) {
                assertEquals(CratesLevel.KNOCKBACK_X, player.velocityX(), 0f, "speed of the knockback" + at(step));
                assertTrue(player.pixelX() > previous[0], "thrown to the right" + at(step));
            }
            if (step == start)
                assertEquals(CratesLevel.KNOCKBACK_Y + CratesLevel.GRAVITY * TICK, player.velocityY(), 1e-4f,
                        "thrown upward");
            if (step == start + ticks + 1)
                assertEquals(0f, player.velocityX(), 0f, "the player steers again");
            previous[0] = player.pixelX();
        });
    }

    // ---- Carry ----

    @Test
    void theCarriedCrateMovesWithItsCarrierPixelForPixel() {
        int pickUp = script.phaseStart("pick up");
        int dropped = script.phaseStart("drop");
        int[] moved = new int[1];
        int[] previous = new int[1];
        play((step, phase) -> {
            ArcadeBody player = level.player;
            if (step >= pickUp && step < dropped) {
                ArcadeBody crate = level.carryCrate;
                assertSame(crate, level.carried(), "the crate is carried" + at(step));
                assertFalse(crate.isInWorld(), "a crate carried is out of the world");
                // Centered above the head: 2 pixels on the left of a player of 12 pixels, its height above it
                assertEquals(player.pixelX() - 2, crate.pixelX(), "x of the crate carried" + at(step));
                assertEquals(player.pixelY() - 16, crate.pixelY(), "y of the crate carried" + at(step));
                if (step > pickUp)
                    moved[0] += player.pixelX() - previous[0];
            }
            if (step == dropped) {
                assertNull(level.carried(), "dropped");
                assertTrue(level.carryCrate.isInWorld(), "back in the world");
            }
            previous[0] = player.pixelX();
        });
        assertTrue(moved[0] >= 160, "the crate was carried over " + moved[0] + " pixels");
    }

    // ---- Camera ----

    // Where the view of the tick puts a point of the world, in virtual pixels of the screen
    private Vector2f onScreen(float x, float y, Vector2f out) {
        Vector3f screen = camera.getViewMatrix().transformPosition(new Vector3f(x, y, 0f));
        return out.set(screen.x * PPU, screen.y * PPU);
    }

    @Test
    void theCameraShowsTheCarriedCrateOnWholePixelsWithoutLagNorJitter() {
        int pickUp = script.phaseStart("pick up") + 1;
        int dropped = script.phaseStart("drop");
        Vector2f screen = new Vector2f();
        Vector2f aim = new Vector2f();
        float[] previous = new float[2];
        int[] lastChange = {-1};
        int[] runningForward = new int[1];
        play((step, phase) -> {
            if (step < pickUp || step >= dropped)
                return;
            ArcadeBody crate = level.carryCrate;
            float x = (crate.pixelX() + 8f) / PPU;
            float y = (crate.pixelY() + 8f) / PPU;

            // Followed with the position of this tick: the point aimed is the crate now, a unit above
            crateCamera.follow().getAim(aim);
            assertEquals(x, aim.x, 0f, "x aimed" + at(step));
            assertEquals(y + CratesCamera.OFFSET_Y, aim.y, 0f, "y aimed" + at(step));

            onScreen(x, y, screen);
            assertEquals(Math.round(screen.x), screen.x, 1e-3f, "x on a whole pixel" + at(step) + ": " + screen.x);
            assertEquals(Math.round(screen.y), screen.y, 1e-3f, "y on a whole pixel" + at(step) + ": " + screen.y);
            if (step > pickUp) {
                assertEquals(previous[1], screen.y, 0f, "the crate keeps its height on the screen" + at(step));
                if (phase.equals("carry")) {
                    assertTrue(screen.x >= previous[0], "the crate carried forward never goes back on the screen"
                            + at(step) + ": " + previous[0] + " then " + screen.x);
                    if (screen.x > previous[0])
                        ++runningForward[0];
                } else if (phase.equals("stop")) {
                    // Stopped: the camera catches up, the crate goes to its place on the screen, then stays
                    assertTrue(screen.x <= previous[0], "the crate stopped goes one way on the screen" + at(step)
                            + ": " + previous[0] + " then " + screen.x);
                }
                if (screen.x != previous[0])
                    lastChange[0] = step;
            }
            previous[0] = screen.x;
            previous[1] = screen.y;
        });
        assertTrue(runningForward[0] > 0, "the crate moved on the screen while carried");
        assertTrue(lastChange[0] < dropped - 30, "the crate stopped still on the screen for half a second at least: "
                + "last move at the step " + lastChange[0]);
    }

    // ---- Press ----

    @Test
    void thePressCrushesItsCrate() {
        play((step, phase) -> {});
        assertEquals(List.of(level.pressCrate), level.crushed(), "the crate of the press only");
        assertFalse(level.pressCrate.isInWorld(), "a crushed crate is taken out");
    }

    // ---- Sandbox ----

    @Test
    void aPlatformAddedStartsWhereItIsPut() {
        start();
        // A quarter of the period of the platforms (4 s): a path counted from the start would be halfway
        for (int step = 0; step < 60; ++step)
            tick(step);

        level.addPlatform(10, 4);
        List<ArcadeBody> bodies = level.world().bodies();
        ArcadeBody platform = bodies.get(bodies.size() - 1);
        assertEquals("platform", platform.name());
        input.clear();
        level.tick(input);
        assertEquals(10 * PPU, platform.pixelX(), "the platform did not jump at its first step");
        assertEquals(4 * PPU, platform.pixelY());
    }

    @Test
    void thePlatformsOfTheRoomOfRoutesCarryTheirCrates() {
        start();
        input.clear();
        List<ArcadeRouteMover> routes = level.routes();
        List<ArcadeBody> bodies = level.world().bodies();
        ArcadeRouteMover once = null;
        for (int step = 0; step < 900; ++step) {
            level.tick(input);
            for (ArcadeRouteMover route : routes) {
                ArcadeBody platform = route.body();
                // Each crate is created just after its platform
                ArcadeBody crate = bodies.get(bodies.indexOf(platform) + 1);
                assertEquals(platform.pixelY(), crate.pixelY() + crate.pixelHeight(),
                        "no gap under the crate of " + platform.name() + " at " + step);
                assertTrue(right(crate) > platform.pixelX() && crate.pixelX() < right(platform),
                        "the crate stays on " + platform.name() + " at " + step);
                if (route.follower().mode() == ERouteMode.ONCE)
                    once = route;
            }
        }
        assertNotNull(once);
        assertFalse(once.follower().isRunning(), "the route done once stopped at its end");
        assertEquals(once.follower().route().length(), once.follower().progress(), 1e-3f);
        level.relaunchOnce();
        level.tick(input);
        assertTrue(once.follower().isRunning());
        assertTrue(once.follower().progress() < once.follower().route().length(), "on its way back");
    }

    // ---- Whole ----

    @Test
    void theScriptIsDeterministic() {
        int[] first = positions();
        int[] second = positions();
        assertArrayEquals(first, second);
    }

    // The pixel positions of every body at each tick, and the view of the camera
    private int[] positions() {
        List<Integer> positions = new ArrayList<>();
        play((step, phase) -> {
            List<ArcadeBody> bodies = level.world().bodies();
            for (int i = 0; i < bodies.size(); ++i) {
                positions.add(bodies.get(i).pixelX());
                positions.add(bodies.get(i).pixelY());
            }
            positions.add(Float.floatToIntBits(camera.getViewMatrix().m30()));
            positions.add(Float.floatToIntBits(camera.getViewMatrix().m31()));
        });
        assertNotEquals(0, positions.size());
        return positions.stream().mapToInt(Integer::intValue).toArray();
    }

    @Test
    void aTickAllocatesNothing() {
        start();
        int[] step = new int[1];
        List<ArcadeRouteMover> movers = level.movers;
        // The script then the sandbox without command: the platforms, the stone and the camera keep moving. The points
        // reached are forgotten at each tick, as by a game that reads them: kept, their lists would still grow (up to
        // 256 points) during the measured passes
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                tick(step[0]++);
                for (int m = 0; m < movers.size(); ++m)
                    movers.get(m).clearReached();
            }
        }, 500);
    }
}
