package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.registry.AchievementsSection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// What unlocks an achievement, in which order it is told, and what the game can read of it
@ExtendWith(BareEngineExtension.class)
class EngineAchievementsTest {
    private static final class Death {
        final boolean inBackflip;

        Death(boolean inBackflip) { this.inBackflip = inBackflip; }
    }

    private static final GameFact<Death> DIED = GameFact.of("game:died", Death.class);
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");
    private static final PlayerCounter FLIP_DEATHS = PlayerCounter.of("game:flip_deaths")
            .counts(DIED, death -> death.inBackflip);
    private static final Achievement SECRET = Achievement.of("game:secret");
    private static final Achievement ONE_WIN = Achievement.counted("game:one_win", WINS, 1);
    private static final Achievement TEN_WINS = Achievement.counted("game:ten_wins", WINS, 10);
    private static final Achievement BACKFLIP = Achievement.when("game:backflip", DIED, death -> death.inBackflip);
    private static final Achievement THREE_FLIPS = Achievement.counted("game:three_flips", FLIP_DEATHS, 3);

    @TempDir
    Path folder;

    private final List<Achievement> told = new ArrayList<>();

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    private EngineAchievements start(boolean strict, Consumer<AchievementsSection> register) {
        return TestAchievements.start(folder, new ManualExecutor(), strict,
                TestAchievements.plugin("game", register), TestAchievements.plugin("listener",
                        section -> section.onUnlocked(told::add)));
    }

    private EngineAchievements startAll() {
        return start(true, section -> section.register(SECRET, ONE_WIN, TEN_WINS, BACKFLIP, THREE_FLIPS));
    }

    @Test
    void theGameUnlocksAnAchievementOnce() {
        EngineAchievements achievements = startAll();
        assertFalse(achievements.isUnlocked(SECRET));
        assertEquals(Optional.empty(), achievements.unlockedAt(SECRET));
        assertEquals(0, achievements.progress(SECRET));

        achievements.unlock(SECRET);
        achievements.unlock(SECRET);
        assertEquals(List.of(SECRET), told);
        assertTrue(achievements.isUnlocked(SECRET));
        assertEquals(1, achievements.progress(SECRET));
        Duration age = Duration.between(achievements.unlockedAt(SECRET).orElseThrow(), Instant.now());
        assertTrue(age.toMinutes() < 1, age.toString());
    }

    // One call makes every goal of the counter advance
    @Test
    void aCounterUnlocksAtItsGoals() {
        EngineAchievements achievements = startAll();
        achievements.add(WINS, 7);
        assertEquals(List.of(ONE_WIN), told);
        assertEquals(0.7f, achievements.progress(TEN_WINS));
        achievements.add(WINS, 0);
        achievements.raise(WINS, 3);
        assertEquals(7, achievements.value(WINS));
        achievements.raise(WINS, 12);
        assertEquals(List.of(ONE_WIN, TEN_WINS), told);

        assertThrows(IllegalArgumentException.class, () -> achievements.add(WINS, -1));
        achievements.add(WINS, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, achievements.value(WINS));
    }

    @Test
    void aFactUnlocksInItsCase() {
        EngineAchievements achievements = startAll();
        achievements.tell(DIED, new Death(false));
        assertEquals(List.of(), told);
        achievements.tell(DIED, new Death(true));
        assertEquals(List.of(BACKFLIP), told);
        achievements.tell(DIED, new Death(true));
        // The counters first
        achievements.tell(DIED, new Death(true));
        assertEquals(List.of(BACKFLIP, THREE_FLIPS), told);
        assertEquals(3, achievements.value(FLIP_DEATHS));
        // Nothing waits for it
        achievements.tell(GameFact.of("game:jumped", String.class), "high");
    }

    // A training, a game with cheats: nothing happens, no condition of the game runs
    @Test
    void suspendedNothingCounts() {
        EngineAchievements achievements = start(true, section -> section.register(SECRET, TEN_WINS,
                Achievement.when("game:died", DIED, death -> fail("Called while suspended"))));
        achievements.setSuspended(true);
        assertTrue(achievements.isSuspended());
        achievements.unlock(SECRET);
        achievements.add(WINS, 10);
        achievements.raise(WINS, 10);
        achievements.tell(DIED, new Death(true));
        achievements.setSuspended(false);
        assertEquals(List.of(), told);
        assertEquals(0, achievements.value(WINS));
        assertFalse(achievements.isUnlocked(SECRET));
    }

    private static boolean Throw() { throw new UnsupportedOperationException("On purpose (test)"); }

    @Test
    void aConditionThatThrowsDoesNotStopTheOthers() {
        Achievement broken = Achievement.when("game:broken", DIED, death -> Throw());
        EngineAchievements lenient = start(false, section -> section.register(broken, BACKFLIP));
        lenient.tell(DIED, new Death(true));
        assertEquals(List.of(BACKFLIP), told);
        assertFalse(lenient.isUnlocked(broken));
    }

    @Test
    void inStrictModeTheExceptionIsThrownAfterTheOthers() {
        Achievement broken = Achievement.when("game:broken", DIED, death -> Throw());
        EngineAchievements strict = start(true, section -> section.register(broken, BACKFLIP));
        assertThrows(UnsupportedOperationException.class, () -> strict.tell(DIED, new Death(true)));
        assertEquals(List.of(BACKFLIP), told);
        // Once: the next call does not throw it again
        strict.unlock(BACKFLIP);
    }

    @Test
    void aListenerThatThrowsDoesNotStopTheOthers() {
        EngineAchievements achievements = start(false, section -> section.register(SECRET)
                .onUnlocked(achievement -> Throw()));
        achievements.unlock(SECRET);
        assertEquals(List.of(SECRET), told);
        assertTrue(achievements.isUnlocked(SECRET));
    }

    // Two listeners: the second hears the first achievement before the one the first listener unlocks
    @Test
    void whatAListenerUnlocksIsToldAfter() {
        List<EngineAchievements> self = new ArrayList<>();
        EngineAchievements achievements = start(true, section -> section
                .register(SECRET, ONE_WIN, TEN_WINS, BACKFLIP).onUnlocked(achievement -> {
                    if (achievement.equals(BACKFLIP)) {
                        self.get(0).add(WINS, 1);
                        assertEquals(1, self.get(0).value(WINS));
                        self.get(0).unlock(SECRET);
                        self.get(0).unlock(SECRET);
                    }
                }));
        self.add(achievements);
        achievements.tell(DIED, new Death(true));
        assertEquals(List.of(BACKFLIP, ONE_WIN, SECRET), told);
    }

    // The goal of an update of the game is checked against what was counted before it
    @Test
    void anAchievementAddedLaterCountsThePast() {
        ManualExecutor workers = new ManualExecutor();
        EngineAchievements before = TestAchievements.start(folder, workers, true,
                TestAchievements.plugin("game", section -> section.register(ONE_WIN)));
        before.add(WINS, 1);
        before.add(WINS, 30);
        AchievementsAccess.achievements().writeCounters(before);
        workers.runAll();

        EngineAchievements after = startAll();
        assertEquals(List.of(TEN_WINS), told);
        assertTrue(after.isUnlocked(ONE_WIN));
        assertEquals(31, after.value(WINS));
    }

    @Test
    void theListIsTheOneOfTheRegistrations() {
        Achievement easier = Achievement.counted("game:ten_wins", PlayerCounter.of("game:wins"), 5).label("Easier");
        EngineAchievements achievements = TestAchievements.start(folder, new ManualExecutor(), true,
                TestAchievements.plugin("game", section -> section.register(ONE_WIN, TEN_WINS, SECRET)),
                TestAchievements.plugin("mod", section -> section.replace(easier)
                        .register(Achievement.of("mod:extra").hidden())));
        assertEquals(List.of("one_win", "Easier", "secret", "extra"), List.of(achievements.list().get(0).label(),
                achievements.list().get(1).label(), achievements.list().get(2).label(),
                achievements.list().get(3).label()));
        // Asked by the constant of the game, with the goal of the mod
        achievements.add(WINS, 5);
        assertTrue(achievements.isUnlocked(TEN_WINS));
    }

    @Test
    void mistakesAreRefused() throws InterruptedException {
        EngineAchievements achievements = start(true, section -> section.register(SECRET, BACKFLIP));
        assertThrows(IllegalStateException.class, () -> achievements.unlock(TEN_WINS));
        assertThrows(IllegalStateException.class, () -> achievements.isUnlocked(TEN_WINS));
        assertThrows(IllegalStateException.class, () -> achievements.add(WINS, 1));
        assertThrows(IllegalStateException.class, () -> achievements.value(WINS));
        assertThrows(NullPointerException.class, () -> achievements.tell(DIED, null));
        assertThrows(IllegalArgumentException.class,
                () -> achievements.tell(GameFact.of("game:died", String.class), "fall"));
        assertInstanceOf(IllegalStateException.class,
                MainThreadTestAccess.onOtherThreadOfTheEngine(() -> achievements.unlock(SECRET)));
    }
}
