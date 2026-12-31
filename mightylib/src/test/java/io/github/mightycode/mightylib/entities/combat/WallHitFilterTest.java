package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// HitFilters.NotThroughSolids in the combat of a world: a wall or a closed door between the attacker and the contact
class WallHitFilterTest {
    private static final float TICK = 0.25f;

    private final List<String> log = new ArrayList<>();
    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private final EntityWorld world = new EntityWorld();

    @BeforeEach
    void setUp() {
        world.combat().setFilter(HitFilters.DEFAULT.and(HitFilters.NotThroughSolids(physics)));
    }

    // At (x, 0), 8 x 8, a blow of 16 units at its right hit again at each update
    private Fighter attacker(float x) {
        Fighter fighter = new Fighter("attacker", log);
        fighter.setBox(x, 0, 8, 8);
        fighter.add(new Hitbox(8, 0, 16, 8)).setRepeat(true);
        world.add(fighter);
        return fighter;
    }

    private Fighter target(float x, float width) {
        Fighter fighter = new Fighter("target", log);
        fighter.setBox(x, 0, width, 8);
        fighter.add(new Hurtbox());
        world.add(fighter);
        return fighter;
    }

    @Test
    void aClosedDoorStopsTheBlowUntilItOpens() {
        ArcadeBody door = physics.createKinematic(12, -8, 2, 24);
        attacker(0);
        Fighter target = target(14, 8);
        world.update(TICK);
        assertEquals(0, target.received, "against the other side of the door");

        physics.remove(door);
        world.update(TICK);
        assertEquals(1, target.received);
    }

    @Test
    void aWallOfTheGrid() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(8, 4, 4);
        grid.set(3, 1, EArcadeCell.SOLID);
        physics.setGrid(grid);
        attacker(0);
        Fighter target = target(16, 8);
        world.update(TICK);
        assertEquals(0, target.received);

        grid.set(3, 1, EArcadeCell.EMPTY);
        world.update(TICK);
        assertEquals(1, target.received);
    }

    @Test
    void aLargeTargetIsHitWhereItComesOutOfTheWall() {
        // Its center is far behind the wall, its left side in front of it
        physics.createKinematic(24, -8, 4, 24);
        attacker(0);
        Fighter target = target(12, 60);
        world.update(TICK);
        assertEquals(1, target.received);
    }

    @Test
    void anAttackerHalfInAWallHitsWhatIsOutOfIt() {
        physics.createKinematic(-20, -8, 26, 24);
        attacker(0);
        Fighter target = target(10, 8);
        world.update(TICK);
        assertEquals(1, target.received);
    }

    @Test
    void theFiltersOfTheEngineStillCount() {
        Fighter attacker = attacker(0);
        attacker.component(Hitbox.class).setMask(0);
        Fighter target = target(10, 8);
        world.update(TICK);
        assertEquals(0, target.received);
        assertThrows(NullPointerException.class, () -> HitFilters.NotThroughSolids(null));
    }
}
