package io.github.mightycode.mightylib.scenes.screen;

// Where a screen is between not there (0) and there (1): its veil and its slide, each over its own duration. Nothing
// allocated
final class ScreenTransition {
    private static final class Part {
        float previous, now;

        void start(boolean leaving, float seconds) {
            // Nothing to show meanwhile. Otherwise from where it is: closed while it was opening
            if (seconds <= 0)
                now = leaving ? 0 : 1;
            previous = now;
        }

        void move(boolean leaving, float step, float seconds) {
            previous = now;
            if (seconds <= 0)
                now = leaving ? 0 : 1;
            else
                now = leaving ? Math.max(0, now - step / seconds) : Math.min(1, now + step / seconds);
        }

        float at(float fraction) { return previous + (now - previous) * fraction; }
    }

    private final Part veil = new Part(), slide = new Part();
    private boolean leaving;

    void open(float veilSeconds, float slideSeconds) { start(false, veilSeconds, slideSeconds); }

    void leave(float veilSeconds, float slideSeconds) { start(true, veilSeconds, slideSeconds); }

    private void start(boolean leaving, float veilSeconds, float slideSeconds) {
        this.leaving = leaving;
        veil.start(leaving, veilSeconds);
        slide.start(leaving, slideSeconds);
    }

    // At each tick
    void move(float seconds, float veilSeconds, float slideSeconds) {
        veil.move(leaving, seconds, veilSeconds);
        slide.move(leaving, seconds, slideSeconds);
    }

    boolean isOver() {
        float end = leaving ? 0 : 1;
        return veil.now == end && slide.now == end;
    }

    // fraction: where the frame is between the two last ticks (GameTime.tickFraction)
    float veil(float fraction) { return veil.at(fraction); }

    // Part of the way done, slowing down near the place of the screen
    float slide(float fraction) {
        float left = 1 - slide.at(fraction);
        return 1 - left * left * left;
    }
}
