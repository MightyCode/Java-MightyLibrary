package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;

/**
 * The example of the page about tweakable values: a platform that goes back and forth, with a value of its own, two
 * monitors that show its state and a button that puts it back at its start.
 */
// @start region=platform
public final class MovingPlatform implements AutoCloseable {
    // Made on the main thread of the engine: platform, then platform#2 for a second platform alive
    private final TweakGroup tweaks = Tweaks.group("platform");
    private final FloatTweak speed = tweaks.floatValue("speed", 2f)
            .range(0f, 10f)
            .describe("Tiles per second");
    private float x;
    private float direction = 1f;
    private int turns;

    public MovingPlatform() {
        // Read only when a debug tool shows them: nothing to pay in the game otherwise
        tweaks.watchFloat("x", () -> x).describe("Position, tiles from the start");
        tweaks.watchInt("turns", () -> turns);
        // Pressed in the debug window, the web page or by "tweak press platform.restart"
        tweaks.button("restart", this::restart).describe("Back at the start");
    }

    public void update(float seconds) {
        x += direction * speed.get() * seconds;
        if (x > 4f || x < 0f) {
            direction = -direction;
            ++turns;
        }
    }

    private void restart() {
        x = 0f;
        direction = 1f;
        turns = 0;
    }

    public float x() {
        return x;
    }

    // At the end of the object (the unload of its scene): its entries leave the tools
    @Override
    public void close() {
        tweaks.close();
    }
}
// @end
