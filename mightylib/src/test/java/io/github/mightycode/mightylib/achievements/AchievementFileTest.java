package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.registry.AchievementsSection;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The files of the achievements: what comes back at the next run, what a damaged or later one becomes
@ExtendWith(BareEngineExtension.class)
class AchievementFileTest {
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");
    private static final Achievement SECRET = Achievement.of("game:secret");
    private static final Achievement TEN_WINS = Achievement.counted("game:ten_wins", WINS, 10);
    private static final String FILE = "achievements/game.json";
    private static final String DATE = "2026-05-06T07:08:09Z";

    @TempDir
    Path folder;

    private final ManualExecutor workers = new ManualExecutor();

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
    }

    // As a new run of the engine: only the files remain from the previous one
    private EngineAchievements start(Consumer<AchievementsSection> register) {
        runAll();
        return TestAchievements.start(folder, workers, true, TestAchievements.plugin("game", register));
    }

    private EngineAchievements start() { return start(section -> section.register(SECRET, TEN_WINS)); }

    // The writes, then what their end posts to the main thread
    private void runAll() {
        workers.runAll();
        MainThreadTestAccess.processAll();
        workers.runAll();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private JSONObject read(String path) throws IOException {
        runAll();
        return new JSONObject(Files.readString(folder.resolve(path)));
    }

    private static void assertSimilar(String expected, JSONObject actual) {
        assertTrue(new JSONObject(expected).similar(actual), actual.toString());
    }

    @Test
    void whatThePlayerHasComesBackAtTheNextRun() throws IOException {
        EngineAchievements first = start();
        runAll();
        assertFalse(Files.exists(folder.resolve("achievements")), "nothing written for a player who has nothing");
        first.add(WINS, 7);
        first.unlock(SECRET);
        Instant date = first.unlockedAt(SECRET).orElseThrow();
        assertSimilar("{\"format\": 1, \"unlocked\": {\"secret\": \"" + date + "\"}, \"counters\": {\"wins\": 7}}",
                read(FILE));

        EngineAchievements next = start();
        assertEquals(date, next.unlockedAt(SECRET).orElseThrow());
        assertEquals(7, next.value(WINS));
        assertFalse(next.isUnlocked(TEN_WINS));
    }

    // A counter may move at each tick
    @Test
    void theCountersAloneAreWrittenFromTimeToTime() throws IOException {
        EngineAchievements achievements = start();
        AchievementsAccess.achievements().tick(achievements, 100);
        achievements.add(WINS, 2);
        AchievementsAccess.achievements().tick(achievements, 9);
        runAll();
        assertFalse(Files.exists(folder.resolve(FILE)));
        AchievementsAccess.achievements().tick(achievements, 1.5f);
        assertEquals(2, read(FILE).getJSONObject("counters").getInt("wins"));

        achievements.add(WINS, 1);
        AchievementsAccess.achievements().tick(achievements, 9);
        assertEquals(2, read(FILE).getJSONObject("counters").getInt("wins"));
        AchievementsAccess.achievements().writeCounters(achievements);
        assertEquals(3, read(FILE).getJSONObject("counters").getInt("wins"));
    }

    @Test
    void theEntriesOfAModRemovedStay() throws IOException {
        write(FILE, "{\"format\": 1, \"unlocked\": {\"gone\": \"" + DATE + "\"}, \"counters\": {\"old\": 4}}");
        write("achievements/mod.json", "{\"format\": 1, \"unlocked\": {\"extra\": \"" + DATE + "\"}}");
        EngineAchievements achievements = start();
        achievements.add(WINS, 1);
        achievements.unlock(SECRET);
        JSONObject content = read(FILE);
        assertEquals(DATE, content.getJSONObject("unlocked").getString("gone"));
        assertEquals(4, content.getJSONObject("counters").getInt("old"));
        assertTrue(Files.readString(folder.resolve("achievements/mod.json")).contains("extra"));
    }

    @Test
    void anEntryOfTheWrongTypeIsLeftAside() throws IOException {
        write(FILE, "{\"unlocked\": {\"secret\": \"yesterday\", \"ten_wins\": true}, \"counters\": {\"wins\": \"many\"}}");
        EngineAchievements achievements = start();
        assertFalse(achievements.isUnlocked(SECRET));
        assertFalse(achievements.isUnlocked(TEN_WINS));
        assertEquals(0, achievements.value(WINS));
        achievements.unlock(SECRET);
        JSONObject content = read(FILE);
        assertEquals("many", content.getJSONObject("counters").getString("wins"));
        assertEquals(achievements.unlockedAt(SECRET).orElseThrow().toString(),
                content.getJSONObject("unlocked").getString("secret"));
        write(FILE, "{\"unlocked\": 3, \"counters\": {\"wins\": -2}}");
        EngineAchievements next = start();
        assertEquals(0, next.value(WINS));
        assertFalse(next.isUnlocked(SECRET));
    }

    @Test
    void aDamagedFileGivesTheVersionBefore() throws IOException {
        EngineAchievements first = start();
        first.unlock(SECRET);
        runAll();
        first.add(WINS, 10);
        runAll();
        write(FILE, "{\"unlocked\": {\"sec");
        EngineAchievements next = start();
        assertTrue(next.isUnlocked(SECRET));
        assertFalse(next.isUnlocked(TEN_WINS));
    }

    @Test
    void aFileAndItsCopyDamagedAreKeptAside() throws IOException {
        write(FILE, "damaged");
        write(FILE + ".bak", "damaged too");
        EngineAchievements achievements = start();
        assertFalse(achievements.isUnlocked(SECRET));
        achievements.unlock(SECRET);
        assertTrue(read(FILE).getJSONObject("unlocked").has("secret"));
        assertEquals("damaged", Files.readString(folder.resolve(FILE + ".invalid")));
    }

    @Test
    void aFileOfALaterFormatIsNeverWritten() throws IOException {
        String later = "{\"format\": 2, \"unlocked\": [\"secret\"]}";
        write(FILE, later);
        EngineAchievements achievements = start();
        achievements.unlock(SECRET);
        achievements.add(WINS, 1);
        AchievementsAccess.achievements().writeCounters(achievements);
        // For this run
        assertTrue(achievements.isUnlocked(SECRET));
        runAll();
        assertEquals(later, Files.readString(folder.resolve(FILE)));
    }

    @Test
    void aRenamedOneTakesWhatWasKept() throws IOException {
        write(FILE, "{\"unlocked\": {\"old_secret\": \"" + DATE + "\"}, \"counters\": {\"victories\": 4, \"wins2\": 9}}");
        PlayerCounter renamed = PlayerCounter.of("game:wins").formerly("game:wins_never", "game:victories",
                "game:wins2");
        EngineAchievements achievements = start(section -> section.counter(renamed)
                .register(SECRET.formerly("game:old_secret")));
        assertEquals(Instant.parse(DATE), achievements.unlockedAt(SECRET).orElseThrow());
        assertEquals(4, achievements.value(WINS));
        assertSimilar("{\"format\": 1, \"unlocked\": {\"secret\": \"" + DATE + "\"}, \"counters\": {\"wins\": 4}}",
                read(FILE));
    }

    // Its own file first, then the other one lets it go
    @Test
    void oneMovedFromAnotherNamespaceIsNeverLost() throws IOException {
        write("achievements/old.json", "{\"unlocked\": {\"secret\": \"" + DATE + "\", \"other\": \"" + DATE + "\"}}");
        EngineAchievements achievements = TestAchievements.start(folder, workers, true,
                TestAchievements.plugin("game", section -> section.register(SECRET.formerly("old:secret"))));
        assertTrue(achievements.isUnlocked(SECRET));
        assertTrue(Files.readString(folder.resolve("achievements/old.json")).contains("secret"));
        assertTrue(read(FILE).getJSONObject("unlocked").has("secret"));
        assertEquals(Set.of("other"), read("achievements/old.json").getJSONObject("unlocked").keySet());
    }

    @Test
    void anAchievementStillDeclaredIsNotTaken() {
        EngineAchievements first = start();
        first.unlock(SECRET);
        Achievement other = Achievement.of("game:other").formerly("game:secret");
        EngineAchievements next = start(section -> section.register(SECRET, other));
        assertTrue(next.isUnlocked(SECRET));
        assertFalse(next.isUnlocked(other));
    }

    @Test
    void theResetOfTheDevelopmentIsWritten() throws IOException {
        EngineAchievements achievements = start();
        achievements.add(WINS, 10);
        achievements.unlock(SECRET);
        AchievementsAccess.achievements().reset(achievements, TEN_WINS);
        AchievementsAccess.achievements().reset(achievements, WINS);
        assertFalse(achievements.isUnlocked(TEN_WINS));
        JSONObject content = read(FILE);
        assertEquals(Set.of("secret"), content.getJSONObject("unlocked").keySet());
        assertTrue(content.getJSONObject("counters").isEmpty());
    }

    // What a replay unlocks is neither told nor written, and its state leaves with it
    @Test
    void theStateOfAReplayLeavesNothing() throws IOException {
        EngineAchievements achievements = start();
        achievements.add(WINS, 3);
        JSONObject recorded = new JSONObject("{\"counters\": {\"game:wins\": 9}, \"suspended\": false}");
        JSONObject real = AchievementsAccess.achievements().replace(achievements, recorded);
        assertEquals(9, achievements.value(WINS));
        achievements.add(WINS, 1);
        achievements.unlock(SECRET);
        achievements.setSuspended(true);
        assertTrue(achievements.isUnlocked(TEN_WINS));
        AchievementsAccess.achievements().tick(achievements, 100);
        AchievementsAccess.achievements().writeCounters(achievements);

        AchievementsAccess.achievements().restore(achievements, real);
        assertEquals(3, achievements.value(WINS));
        assertFalse(achievements.isUnlocked(SECRET));
        assertFalse(achievements.isUnlocked(TEN_WINS));
        assertFalse(achievements.isSuspended());
        assertSimilar("{\"format\": 1, \"unlocked\": {}, \"counters\": {\"wins\": 3}}", read(FILE));
    }
}
