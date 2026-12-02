package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.Allocations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the page about tests: an update of the sparks moves them and allocates nothing
class SparksTest {
    @Test
    void theSparksFall() {
        Sparks sparks = new Sparks(10);
        for (int tick = 0; tick < 120; ++tick)
            sparks.update(1 / 60f);
        assertTrue(sparks.y(0) < 0, "fallen after two seconds: " + sparks.y(0));
    }

    // @start region=allocations
    @Test
    void anUpdateAllocatesNothing() {
        Sparks sparks = new Sparks(100);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                sparks.update(1 / 60f);
        }, 1000);
    }
    // @end
}
