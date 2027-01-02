package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;

/**
 * The achievements of Greenhouse2D, in any of the greenhouses of the player. The rules of the game
 * ({@link GreenhouseLevel}) know nothing of them: the scene tells what happened.
 */
public final class GreenhouseAchievements {
    private GreenhouseAchievements() {}

    /** A season is over, with its greenhouse as it was left. */
    public static final GameFact<GreenhouseLevel> SEASON_OVER = GameFact.of("greenhouse:season_over",
            GreenhouseLevel.class);
    /** The orders delivered in all the seasons. */
    public static final PlayerCounter ORDERS = PlayerCounter.of("greenhouse:orders_delivered");

    public static final Achievement FIRST_ORDER = Achievement.of("greenhouse:first_order").label("First delivery")
            .description("Deliver an order").icon("container");
    public static final Achievement ORDERS_10 = Achievement.counted("greenhouse:orders_10", ORDERS, 10)
            .label("Regular customers").description("Deliver 10 orders in all").icon("container");
    public static final Achievement ORDERS_50 = Achievement.counted("greenhouse:orders_50", ORDERS, 50)
            .label("Talk of the town").description("Deliver 50 orders in all").icon("container2");
    public static final Achievement GREEN_THUMB = Achievement.when("greenhouse:green_thumb", SEASON_OVER,
            level -> level.isGoalReached() && level.count(EBedState.WITHERED) == 0).label("Green thumb")
            .description("Reach the goal of a season, no withered plant left in the beds").icon("hexagon");

    static void Register(EngineRegistry registry) {
        registry.achievements().register(FIRST_ORDER, ORDERS_10, ORDERS_50, GREEN_THUMB);
    }
}
