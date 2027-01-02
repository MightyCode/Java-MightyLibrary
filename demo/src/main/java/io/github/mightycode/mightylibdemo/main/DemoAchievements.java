package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.registry.EngineRegistry;

/**
 * The achievements of the demo, as a game declares its own: one of each form (SaveSlots2D, zone achievements). Kept in
 * achievements/ of the folder of the player.
 */
public final class DemoAchievements {
    private DemoAchievements() {}

    /** A die rolled, with the side it shows. */
    public static final GameFact<Integer> ROLLED = GameFact.of("demo:rolled", Integer.class);
    public static final PlayerCounter JUMPS = PlayerCounter.of("demo:jumps");

    // Unlocked by the code of the game
    public static final Achievement FIRST_JUMP = Achievement.of("demo:first_jump").label("Off the ground")
            .description("Jump once").icon("throwEarth");
    // The same counter at three goals
    public static final Achievement JUMPS_5 = jumps(5, "Hopper");
    public static final Achievement JUMPS_20 = jumps(20, "Jumper");
    public static final Achievement JUMPS_50 = jumps(50, "Kangaroo");
    // By a fact of the game, that knows nothing of them
    public static final Achievement LUCKY = Achievement.when("demo:lucky", ROLLED, side -> side == 6).label("Lucky")
            .description("Roll a six").icon("hexagon");
    public static final Achievement UNLUCKY = Achievement.when("demo:unlucky", ROLLED, side -> side == 1)
            .label("It happens").description("Roll a one").hidden();

    private static Achievement jumps(int goal, String label) {
        return Achievement.counted("demo:jumps_" + goal, JUMPS, goal).label(label)
                .description("Jump " + goal + " times").icon("throwEarth");
    }

    static void Register(EngineRegistry registry) {
        registry.achievements().register(FIRST_JUMP, JUMPS_5, JUMPS_20, JUMPS_50, LUCKY, UNLUCKY);
    }
}
