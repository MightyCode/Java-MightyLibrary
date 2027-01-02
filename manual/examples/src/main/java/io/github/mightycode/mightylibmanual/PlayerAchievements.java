package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.AchievementNotices;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

/**
 * The example of the guide "Achievements": those of a game of cards, what unlocks them, their notice and their list.
 */
public final class PlayerAchievements {
    private PlayerAchievements() {}

    // @start region=fact
    /** How a game of cards ended. */
    static final class GameEnd {
        final boolean won;
        final int cardsLeft;

        GameEnd(boolean won, int cardsLeft) {
            this.won = won;
            this.cardsLeft = cardsLeft;
        }
    }

    static final GameFact<GameEnd> GAME_OVER = GameFact.of("cards:game_over", GameEnd.class);
    // @end

    // @start region=declare
    // By your code, at the place where it happens
    static final Achievement BLUFF = Achievement.of("cards:bluff")
            .label("Poker face").description("Win a round with the worst hand");

    // By a counter that goes on from a game to the next
    static final PlayerCounter WINS = PlayerCounter.of("cards:wins").counts(GAME_OVER, end -> end.won);
    static final Achievement TEN_WINS = Achievement.counted("cards:ten_wins", WINS, 10)
            .label("Regular").description("Win ten games");
    static final Achievement HUNDRED_WINS = Achievement.counted("cards:hundred_wins", WINS, 100)
            .label("Master of the table").description("Win a hundred games");

    // By a fact, when it answers the condition
    static final Achievement EMPTY_HAND = Achievement.when("cards:empty_hand", GAME_OVER,
            end -> end.won && end.cardsLeft == 0)
            .label("Nothing left").description("Win without a card in hand").hidden();
    // @end

    // @start region=register
    static final class CardsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cards";
        }

        @Override
        public void register(EngineRegistry registry) {
            // In the order of the list; the counter comes with them
            registry.achievements().register(BLUFF, TEN_WINS, HUNDRED_WINS, EMPTY_HAND)
                    .onUnlocked(achievement -> Logger.Info("cards", "Unlocked: " + achievement.label()));
            lookOfTheGame(registry);
        }
    }
    // @end

    // @start region=look
    static void lookOfTheGame(EngineRegistry registry) {
        registry.services().replace(EngineServices.ACHIEVEMENT_NOTICES, engine -> new AchievementNotices(engine)
                .setTitle("New trophy").setCorner(EDirection.LeftDown).setSeconds(3));
        registry.screens().replace(AchievementsScreen.IDENTIFIER, AchievementsScreen.class,
                () -> new AchievementsScreen().setTitle("Trophies").setHiddenLabel("???"), "The trophies");
    }
    // @end

    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new CardsPlugin());
    }

    // @start region=unlock
    static void roundWon(Engine engine, boolean worstHand) {
        // Nothing when it is unlocked already
        if (worstHand)
            engine.achievements().unlock(BLUFF);
    }
    // @end

    // @start region=tell
    static void gameOver(Engine engine, boolean won, int cardsLeft) {
        engine.achievements().tell(GAME_OVER, new GameEnd(won, cardsLeft));
    }
    // @end

    // @start region=cheat
    // At each game the player starts or loads: its save says whether they cheated in it
    static void gameStarted(Engine engine, boolean cheated) {
        engine.achievements().setSuspended(cheated);
    }
    // @end

    // @start region=list
    static MenuScreen title() {
        MenuScreen menu = new MenuScreen().setTitle("Cards");
        return menu.add("Play")
                .addKeepingOpen("Trophies", () -> menu.stack().open(AchievementsScreen.IDENTIFIER));
    }
    // @end
}
