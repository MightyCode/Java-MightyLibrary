package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeRayHit;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArcadeZone;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The queries of the page about the arcade physics: a door that waits until nothing stands in it, a crate put down
// only where it fits, a laser stopped by what it touches; its zone: an exit that only the player takes
class PlatformerQueryTest {
    @Test
    void theDoorClosesOnNothing() {
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        List<ArcadeBody> found = new ArrayList<>();
        // The player stands from 3 to 3.75 across, on the floor
        assertFalse(Platformer.doorCanClose(world, 3, Platformer.ROWS - 4f, found));
        assertEquals(List.of(player), found);
        assertTrue(Platformer.doorCanClose(world, 5, Platformer.ROWS - 4f, found));
        assertTrue(found.isEmpty());
    }

    @Test
    void theLaserStopsAtWhatItTouches() {
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        float y = Platformer.ROWS - 1.5f;
        ArcadeBody turret = world.createKinematic(1, y - 0.5f, 1, 1);
        ArcadeRayHit hit = new ArcadeRayHit();
        // The player stands from 3 to 3.75 across, on the floor
        assertEquals(1, Platformer.shootLaser(world, turret, 2, y, hit), 1e-4f);
        assertEquals(4, player.velocityX(), 1e-4f);
        // The step of the floor from 44 across: a tile, no body
        assertEquals(6, Platformer.shootLaser(world, turret, 38, y, hit), 1e-4f);
        assertNull(hit.body());
        // Nothing on the way
        assertEquals(12, Platformer.shootLaser(world, turret, 2, 5, hit), 1e-4f);
    }

    @Test
    void theExitIsTakenOnceByThePlayerOnly() {
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        ArcadeBody crate = world.createActor(Platformer.COLUMNS - 2f, Platformer.ROWS - 2f, 1, 1);
        int[] left = {0};
        ArcadeZone exit = Platformer.createExit(world, player, () -> ++left[0]);
        world.step(1 / 60f);
        assertEquals(List.of(crate), exit.bodies());
        assertEquals(0, left[0]);
        player.setPosition(Platformer.COLUMNS - 3f, Platformer.ROWS - 2.5f);
        world.step(1 / 60f);
        world.step(1 / 60f);
        assertTrue(exit.contains(player));
        assertEquals(1, left[0], "once, however long it stays");
    }

    @Test
    void theCrateIsPutDownWhereItFits() {
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        ArcadeBody crate = world.createActor(10, Platformer.ROWS - 2f, 1, 1).setPushable(true);
        world.remove(crate);
        List<ArcadeBody> found = new ArrayList<>();
        // In the floor, on the player: refused, out of the world still
        assertFalse(Platformer.putDown(world, crate, 10, Platformer.ROWS - 1.5f, found));
        assertFalse(Platformer.putDown(world, crate, player.x(), Platformer.ROWS - 2f, found));
        assertFalse(crate.isInWorld());
        // On the floor, away from the player
        assertTrue(Platformer.putDown(world, crate, 10, Platformer.ROWS - 2f, found));
        assertTrue(crate.isInWorld());
    }
}
