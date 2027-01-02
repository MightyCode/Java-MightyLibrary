package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.achievements.TestAchievements;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The command achievement (DEV) on the achievements of a game and of a mod
@ExtendWith(BareEngineExtension.class)
class AchievementGenComTest {
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");
    private static final Achievement SECRET = Achievement.of("game:secret").label("Behind the wall").hidden();
    private static final Achievement TEN_WINS = Achievement.counted("game:ten_wins", WINS, 10);
    private static final Achievement OTHER_SECRET = Achievement.of("mod:secret");

    @TempDir
    Path folder;

    private EngineAchievements achievements;
    private Commands commands;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        achievements = TestAchievements.start(folder, new ManualExecutor(), true,
                TestAchievements.plugin("game", section -> section.register(SECRET, TEN_WINS)),
                TestAchievements.plugin("mod", section -> section.register(OTHER_SECRET)));
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new AchievementGenCom(() -> achievements), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private CommandResult ok(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), result.getMessage());
        return result;
    }

    private String refused(String line) {
        CommandResult result = commands.execute(line);
        assertFalse(result.isSuccess(), result.getMessage());
        return result.getMessage();
    }

    @Test
    void listsTheAchievementsAndTheCounters() {
        achievements.add(WINS, 7);
        achievements.unlock(SECRET);
        CommandResult result = ok("achievement list");
        assertTrue(result.getMessage().startsWith("1 / 3 achievement(s)\ngame:secret: unlocked "), result.getMessage());
        assertTrue(result.getMessage().contains("game:ten_wins: locked (7 / 10)"), result.getMessage());
        JSONObject data = result.getData();
        assertEquals(1, data.getInt("unlocked"));
        assertEquals(achievements.unlockedAt(SECRET).orElseThrow().toString(),
                data.getJSONArray("achievements").getJSONObject(0).getString("unlockedAt"));
        JSONObject wins = data.getJSONArray("achievements").getJSONObject(1);
        assertEquals(0.7f, wins.getFloat("progress"));
        assertEquals("game", wins.getString("plugin"));
        assertFalse(wins.has("unlockedAt"));
        assertEquals(7, data.getJSONArray("counters").getJSONObject(0).getInt("value"));
    }

    @Test
    void unlocksAndCounts() {
        ok("achievement unlock game:secret");
        assertTrue(achievements.isUnlocked(SECRET));
        assertTrue(ok("achievement unlock game:secret").getMessage().startsWith("Already"));
        assertTrue(refused("achievement unlock secret").contains("mod:secret"), "both identifiers proposed");
        assertTrue(refused("achievement unlock nothing").contains("achievement list"));
        assertEquals("game:wins = 10", ok("achievement add wins 10").getMessage());
        assertTrue(achievements.isUnlocked(TEN_WINS));
        refused("achievement add wins -1");
        refused("achievement add ten_wins 1");
    }

    @Test
    void forgetsOneOrEverything() {
        achievements.add(WINS, 10);
        achievements.unlock(SECRET);
        assertTrue(ok("achievement reset ten_wins").getMessage().contains("reset game:wins too"));
        assertFalse(achievements.isUnlocked(TEN_WINS));
        assertEquals(10, achievements.value(WINS));
        ok("achievement reset wins");
        assertEquals(0, achievements.value(WINS));
        refused("achievement reset");
        refused("achievement reset wins --all");
        assertTrue(achievements.isUnlocked(SECRET));
        ok("achievement reset --all");
        assertFalse(achievements.isUnlocked(SECRET));
    }

    @Test
    void suspends() {
        ok("achievement suspend on");
        assertTrue(achievements.isSuspended());
        assertTrue(refused("achievement unlock game:secret").contains("suspend off"));
        refused("achievement add wins 1");
        ok("achievement suspend off");
        assertFalse(achievements.isSuspended());
        refused("achievement suspend perhaps");
    }

    // A cheat kept for the next runs: not for the player
    @Test
    void isOfTheDevelopment() {
        assertFalse(commands.execute("achievement list", ICommandSource.Named("player", ECommandLevel.CHEAT))
                .isSuccess());
    }
}
