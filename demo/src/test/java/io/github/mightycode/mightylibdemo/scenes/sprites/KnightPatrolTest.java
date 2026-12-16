package io.github.mightycode.mightylibdemo.scenes.sprites;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The round of the knight of the zone aseprite: pause at a border, turn, walk to the other one, no move while attacking
class KnightPatrolTest {
    private static final float LEFT = 100;
    private static final float RIGHT = 300;
    private static final float SPEED = 100;
    private static final float PAUSE = 1;

    @Test
    void startsAtTheLeftBorderFacingItThenTurnsAfterItsPause() {
        KnightPatrol patrol = new KnightPatrol(LEFT, RIGHT, SPEED, PAUSE);
        assertEquals(LEFT, patrol.x());
        assertEquals(0, patrol.direction());
        assertTrue(patrol.isTurnedLeft());

        patrol.update(0.5f, false);
        assertTrue(patrol.isTurnedLeft(), "still in its pause");
        patrol.update(0.6f, false);
        assertFalse(patrol.isTurnedLeft(), "turned at the end of its pause");
        assertEquals(0, patrol.direction());
        assertEquals(LEFT, patrol.x());

        patrol.update(0.1f, false);
        assertEquals(1, patrol.direction());
        assertEquals(LEFT + 10, patrol.x(), 1e-4f);
    }

    @Test
    void walksToTheOtherBorderPausesThereAndComesBack() {
        KnightPatrol patrol = walking();
        for (int i = 0; i < 100; ++i) {
            patrol.update(0.3f, false);
            assertTrue(patrol.x() <= RIGHT, "x " + patrol.x());
            if (patrol.direction() == 0)
                break;
            assertEquals(1, patrol.direction());
        }
        assertEquals(RIGHT, patrol.x(), "stopped at the border");
        assertEquals(0, patrol.direction());
        assertFalse(patrol.isTurnedLeft(), "faces the border during its pause");

        patrol.update(PAUSE + 0.01f, false);
        assertTrue(patrol.isTurnedLeft());
        patrol.update(0.5f, false);
        assertEquals(-1, patrol.direction());
        assertEquals(RIGHT - 50, patrol.x(), 1e-4f);
    }

    @Test
    void aLongFrameStopsAtTheBorder() {
        KnightPatrol patrol = walking();
        patrol.update(100, false);
        assertEquals(RIGHT, patrol.x());
        assertEquals(0, patrol.direction());
    }

    @Test
    void noMoveNorTurnWhileAttacking() {
        KnightPatrol patrol = walking();
        float x = patrol.x();
        patrol.update(1, true);
        assertEquals(x, patrol.x());
        assertEquals(0, patrol.direction());
        assertFalse(patrol.isTurnedLeft());

        // The pause waits for the end of the attack too
        KnightPatrol pausing = new KnightPatrol(LEFT, RIGHT, SPEED, PAUSE);
        pausing.update(5, true);
        assertTrue(pausing.isTurnedLeft());
        pausing.update(PAUSE + 0.01f, false);
        assertFalse(pausing.isTurnedLeft());

        patrol.update(0.1f, false);
        assertEquals(1, patrol.direction(), "walks again after the attack");
        assertEquals(x + 10, patrol.x(), 1e-4f);
    }

    @Test
    void withoutPauseItTurnsAtTheBorder() {
        KnightPatrol patrol = new KnightPatrol(LEFT, RIGHT, SPEED, 0);
        patrol.update(0.1f, false);
        assertFalse(patrol.isTurnedLeft(), "turned at once at the left border");
        patrol.update(3, false);
        assertEquals(RIGHT, patrol.x());
        assertTrue(patrol.isTurnedLeft());
        assertEquals(-1, patrol.direction());
    }

    @Test
    void wrongValuesAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> new KnightPatrol(RIGHT, LEFT, SPEED, PAUSE));
        assertThrows(IllegalArgumentException.class, () -> new KnightPatrol(LEFT, RIGHT, 0, PAUSE));
        assertThrows(IllegalArgumentException.class, () -> new KnightPatrol(LEFT, RIGHT, SPEED, -1));
    }

    // After its first pause, walking right from LEFT
    private static KnightPatrol walking() {
        KnightPatrol patrol = new KnightPatrol(LEFT, RIGHT, SPEED, PAUSE);
        patrol.update(PAUSE + 0.01f, false);
        assertEquals(0, patrol.direction());
        assertFalse(patrol.isTurnedLeft());
        return patrol;
    }
}
