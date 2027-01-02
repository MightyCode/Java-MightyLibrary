package io.github.mightycode.mightylib.registry;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.GameFact;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// What the plugins declare of the achievements: their namespaces, their counters, the ones of a mod
class AchievementsSectionTest {
    private static final GameFact<String> DIED = GameFact.of("game:died", String.class);
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");
    private static final PlayerCounter DEATHS = PlayerCounter.of("game:deaths").counts(DIED);
    private static final Achievement SECRET = Achievement.of("game:secret");
    private static final Achievement WINNER = Achievement.counted("game:winner", WINS, 10);

    private static IPlugin plugin(String namespace, Consumer<AchievementsSection> register) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { register.accept(registry.achievements()); }
        };
    }

    private static Registrations collect(IPlugin... plugins) {
        return EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, section -> {}), List.of(plugins));
    }

    private static List<String> names(Registrations registrations) {
        return registrations.achievements().stream().map(Object::toString).collect(Collectors.toList());
    }

    @Test
    void anAchievementIsDeclaredWithItsCounter() {
        Registrations registrations = collect(plugin("game", section -> section.register(SECRET, WINNER)
                .register(Achievement.counted("game:champion", WINS, 100)).counter(DEATHS)));
        assertEquals(List.of("game:secret (plugin game)", "game:winner (plugin game)", "game:champion (plugin game)"),
                names(registrations));
        assertEquals(List.of(WINS, DEATHS), registrations.counters());
    }

    @Test
    void anIdentifierIsOfItsPluginAndTakenOnce() {
        assertThrows(IllegalArgumentException.class, () -> collect(plugin("mod", section -> section.register(SECRET))));
        assertThrows(IllegalArgumentException.class, () -> collect(plugin("mod", section -> section.counter(WINS))));
        assertThrows(IllegalStateException.class,
                () -> collect(plugin("game", section -> section.register(SECRET, SECRET))));
    }

    // Two lambdas can't be compared: the same text written twice is another counter
    @Test
    void twoDifferentCountersOfTheSameNameAreRefused() {
        PlayerCounter again = PlayerCounter.of("game:deaths").counts(DIED);
        assertThrows(IllegalStateException.class,
                () -> collect(plugin("game", section -> section.counter(DEATHS).counter(again))));
        assertThrows(IllegalStateException.class, () -> collect(plugin("game", section -> section.counter(DEATHS)
                .register(Achievement.counted("game:dead", PlayerCounter.of("game:deaths"), 3)))));
        // The same one
        collect(plugin("game", section -> section.counter(DEATHS).counter(DEATHS).counter(WINS)
                .counter(PlayerCounter.of("game:wins"))));
    }

    @Test
    void aModWaitsForTheCounterAndTheFactOfTheGame() {
        IPlugin mod = plugin("mod", section -> section.register(
                Achievement.counted("mod:fifty", PlayerCounter.of("game:wins"), 50),
                Achievement.when("mod:fell", GameFact.of("game:died", String.class), "fall"::equals)));
        Registrations registrations = collect(plugin("game", section -> section.register(WINNER)), mod);
        assertEquals(List.of(WINS), registrations.counters());
        assertSame(WINS, registrations.counters().get(0));
        assertEquals(3, registrations.achievements().size());

        // Declared by no one: it would never move
        String refusal = assertThrows(IllegalStateException.class, () -> collect(mod)).getMessage();
        assertTrue(refusal.contains("mod:fifty") && refusal.contains("game:wins"), refusal);
    }

    @Test
    void aFactIsToldWithOneClass() {
        Achievement wrong = Achievement.when("mod:fell", GameFact.of("game:died", Integer.class));
        assertThrows(IllegalArgumentException.class, () -> collect(
                plugin("game", section -> section.counter(DEATHS)), plugin("mod", section -> section.register(wrong))));
    }

    @Test
    void aLaterPluginReplacesAnAchievement() {
        Achievement easier = Achievement.counted("game:winner", WINS, 5);
        IPlugin mod = plugin("mod", section -> section.replace(easier));
        Registrations registrations = collect(plugin("game", section -> section.register(WINNER, SECRET)), mod);
        assertEquals(List.of("game:winner (plugin mod)", "game:secret (plugin game)"), names(registrations));
        assertSame(easier, registrations.achievements().get(0).achievement());
        assertThrows(IllegalStateException.class, () -> collect(mod));
    }

    @Test
    void theListenersAreInTheOrderOfThePlugins() {
        Registrations registrations = collect(plugin("game", section -> section.onUnlocked(achievement -> {})),
                plugin("first", section -> {}),
                plugin("platform", section -> section.onUnlocked(achievement -> {}).onUnlocked(achievement -> {})));
        assertEquals(List.of("game", "platform"), List.copyOf(registrations.unlockListeners().keySet()));
        assertEquals(2, registrations.unlockListeners().get("platform").size());
    }
}
