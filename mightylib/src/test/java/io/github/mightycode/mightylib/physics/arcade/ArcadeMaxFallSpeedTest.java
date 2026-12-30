package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.room;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The fastest fall of an actor: its speed downward bounded at each step, after the gravity
class ArcadeMaxFallSpeedTest {
    private static final float GRAVITY = 600;

    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGravity(0, GRAVITY);
    }

    @Test
    void theFallReachesTheLimitAndKeepsIt() {
        ArcadeWorld2D world = world();
        ArcadeBody limited = world.createActor(0, 0, 8, 8).setMaxFallSpeed(60);
        ArcadeBody free = world.createActor(50, 0, 8, 8);
        // 10 more per step: under the limit, the same fall as without it
        steps(world, 5, TICK);
        assertEquals(50, limited.velocityY(), 1e-3f);
        assertEquals(free.pixelY(), limited.pixelY());

        steps(world, 5, TICK);
        assertEquals(60, limited.velocityY());
        assertEquals(100, free.velocityY(), 1e-3f);
        for (int i = 0; i < 20; ++i) {
            int y = limited.pixelY();
            world.step(TICK);
            assertEquals(60, limited.velocityY());
            assertEquals(y + 1, limited.pixelY(), "one pixel per step, the gravity of the step included");
        }
    }

    @Test
    void aFasterSpeedGivenByTheGameIsBroughtBack() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(0, 0, 8, 8).setMaxFallSpeed(60).setVelocityY(600);
        world.step(TICK);
        assertEquals(60, body.velocityY());
        assertEquals(1, body.pixelY());

        body.impulse(0, 300);
        world.step(TICK);
        assertEquals(60, body.velocityY());
        assertEquals(2, body.pixelY());
    }

    @Test
    void theRiseAndTheSpeedAlongXAreNotLimited() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(0, 0, 8, 8).setMaxFallSpeed(60).setVelocity(600, -610);
        world.step(TICK);
        assertEquals(-600, body.velocityY(), 1e-3f);
        assertEquals(-10, body.pixelY());
        assertEquals(600, body.velocityX());
        assertEquals(10, body.pixelX());
    }

    @Test
    void theLimitChangesInPlay() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(0, 0, 8, 8).setMaxFallSpeed(60);
        steps(world, 20, TICK);
        body.setMaxFallSpeed(30);
        world.step(TICK);
        assertEquals(30, body.velocityY());

        body.setMaxFallSpeed(Float.POSITIVE_INFINITY);
        steps(world, 10, TICK);
        assertEquals(130, body.velocityY(), 1e-3f);

        // Held in the air, as against a wall
        body.setMaxFallSpeed(0);
        int y = body.pixelY();
        steps(world, 10, TICK);
        assertEquals(0, body.velocityY());
        assertEquals(y, body.pixelY(), 1);
    }

    @Test
    void theLandingIsAtTheLimit() {
        List<Float> speeds = new ArrayList<>();
        ArcadeWorld2D world = world().setGrid(room()).setListener(new IArcadeListener() {
            @Override
            public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
                assertEquals(EArcadeSide.BOTTOM, side);
                speeds.add(speed);
            }
        });
        ArcadeBody body = world.createActor(32, 20, 8, 8).setMaxFallSpeed(60);
        steps(world, 180, TICK);
        assertTrue(body.isOnGround());
        assertEquals(152, body.pixelY());
        assertEquals(60f, speeds.get(0));
    }

    @Test
    void settings() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(0, 0, 8, 8);
        assertEquals(Float.POSITIVE_INFINITY, body.maxFallSpeed());
        assertFalse(described(world).has("maxFallSpeed"), "none: absent of the command physics");
        body.setMaxFallSpeed(12.5f);
        assertEquals(12.5f, body.maxFallSpeed());
        assertEquals(12.5f, described(world).getFloat("maxFallSpeed"));
        assertThrows(IllegalArgumentException.class, () -> body.setMaxFallSpeed(-1));
        assertThrows(IllegalArgumentException.class, () -> body.setMaxFallSpeed(Float.NaN));
        assertThrows(IllegalStateException.class, () -> world.createKinematic(0, 0, 1, 1).setMaxFallSpeed(1));
        assertEquals(12.5f, body.maxFallSpeed(), "a refused value changes nothing");
    }

    private static JSONObject described(ArcadeWorld2D world) {
        return PhysicsAccess.arcadeWorld().describeBodies(world).getJSONObject(0);
    }
}
