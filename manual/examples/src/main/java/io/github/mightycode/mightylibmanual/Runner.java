package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;

/**
 * The example of the page about tweakable values: a runner whose speed is a tweakable value, read where it is used.
 */
// @start region=runner
public final class Runner {
    // One line: identifier in the namespace of the game, default of the code, bounds, description
    static final FloatTweak SPEED = Tweaks.floatValue("manual:runner.speed", 15f)
            .range(0f, 40f)
            .describe("Run speed, tiles per second");

    private float x;

    public void update(float seconds) {
        // Read at each use: a value changed in game is seen at the next update
        x += SPEED.get() * seconds;
    }

    public float x() {
        return x;
    }
}
// @end
