package io.github.mightycode.mightylib.achievements;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The order and the times of the notices, without drawing them
class AchievementNoticesTest {
    private static final Achievement FIRST = Achievement.of("notices:first");
    private static final Achievement SECOND = Achievement.of("notices:second");
    private static final float TICK = 0.125f;

    private final NoticeQueue queue = new NoticeQueue(1);

    private void ticks(int count) {
        for (int i = 0; i < count; ++i)
            queue.tick(TICK);
    }

    @Test
    void oneAtATimeForTheSameTime() {
        assertFalse(queue.tick(TICK), "nothing to announce");
        queue.add(FIRST);
        queue.add(SECOND);
        assertNull(queue.current());

        assertTrue(queue.tick(TICK));
        assertSame(FIRST, queue.current());
        ticks(7);
        assertSame(FIRST, queue.current());
        assertTrue(queue.tick(TICK));
        assertSame(SECOND, queue.current());
        ticks(7);
        assertSame(SECOND, queue.current());
        assertTrue(queue.tick(TICK));
        assertNull(queue.current());
        assertFalse(queue.tick(TICK));
    }

    @Test
    void aLongFrameDoesNotSkipANotice() {
        queue.add(FIRST);
        queue.tick(TICK);
        queue.tick(30);
        assertSame(FIRST, queue.current());
    }

    @Test
    void anotherTimeIsThatOfTheNextNotice() {
        queue.add(FIRST);
        queue.add(SECOND);
        queue.tick(TICK);
        queue.setSeconds(2 * TICK);
        ticks(7);
        assertSame(FIRST, queue.current());
        queue.tick(TICK);
        assertSame(SECOND, queue.current());
        ticks(2);
        assertNull(queue.current());
    }

    @Test
    void clearedItAnnouncesNothing() {
        queue.add(FIRST);
        queue.add(SECOND);
        queue.tick(TICK);
        queue.clear();
        assertNull(queue.current());
        assertFalse(queue.tick(TICK));
    }
}
