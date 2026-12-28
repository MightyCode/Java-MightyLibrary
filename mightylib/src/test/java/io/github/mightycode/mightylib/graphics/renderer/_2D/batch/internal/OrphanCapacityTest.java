package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The size of the buffers orphaned at each upload: steady, grown at once, brought back after a while
class OrphanCapacityTest {
    private static final long INITIAL = 1024;
    private static final long HUGE = 1024 * 1024;

    private final OrphanCapacity capacity = new OrphanCapacity(INITIAL);

    private void upload(int times, long bytes) {
        for (int i = 0; i < times; ++i)
            capacity.next(bytes);
    }

    @Test
    void anUploadThatDoesNotFitAtLeastDoublesIt() {
        assertEquals(INITIAL, capacity.next(INITIAL));
        assertEquals(2 * INITIAL, capacity.next(INITIAL + 1));
        assertEquals(HUGE, capacity.next(HUGE));
    }

    // Regression: one huge upload was allocated again at each later one, until the end of the context
    @Test
    void aHugeUploadIsForgottenAfterAWindowOfSmallOnes() {
        capacity.next(HUGE);
        upload(OrphanCapacity.WINDOW - 1, 3000);
        assertEquals(HUGE, capacity.bytes());
        assertEquals(6000, capacity.next(10), "twice the largest of the window");
        upload(OrphanCapacity.WINDOW, 10);
        assertEquals(INITIAL, capacity.bytes(), "never below the first size");
    }

    @Test
    void aLargeUploadThatComesBackKeepsIt() {
        capacity.next(HUGE);
        for (int i = 0; i < 10; ++i) {
            upload(OrphanCapacity.WINDOW - 1, 10);
            assertEquals(HUGE, capacity.next(HUGE));
        }
    }

    @Test
    void uploadsOfAQuarterOfItKeepIt() {
        capacity.next(HUGE);
        upload(3 * OrphanCapacity.WINDOW, HUGE / 4);
        assertEquals(HUGE, capacity.bytes());
    }
}
