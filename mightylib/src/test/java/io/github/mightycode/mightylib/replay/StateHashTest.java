package io.github.mightycode.mightylib.replay;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The hash of a state: the same for the same values in the same order, another one for the smallest difference
class StateHashTest {
    @Test
    void theSameValuesTheSameHash() {
        assertEquals(new StateHash().add(1).add(2f).add("a").add(true).value(),
                new StateHash().add(1).add(2f).add("a").add(true).value());
    }

    @Test
    void theOrderTheSignAndTheMissingCount() {
        assertNotEquals(new StateHash().add(1).add(2).value(), new StateHash().add(2).add(1).value());
        assertNotEquals(new StateHash().add(0f).value(), new StateHash().add(-0f).value());
        assertNotEquals(new StateHash().add((String) null).value(), new StateHash().add("").value());
        assertNotEquals(new StateHash().add("ab").add("c").value(), new StateHash().add("a").add("bc").value());
        assertNotEquals(new StateHash().value(), new StateHash().add(0).value());
        float next = Math.nextUp(1f);
        assertNotEquals(new StateHash().add(1f).value(), new StateHash().add(next).value());
    }
}
