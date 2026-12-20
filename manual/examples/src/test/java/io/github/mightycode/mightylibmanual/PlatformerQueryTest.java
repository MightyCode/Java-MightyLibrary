package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The queries of the page about the arcade physics: a door that waits until nothing stands in it, a crate put down
// only where it fits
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
