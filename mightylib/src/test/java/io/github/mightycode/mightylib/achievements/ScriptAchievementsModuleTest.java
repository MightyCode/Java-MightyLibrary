package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.achievements.internal.ScriptAchievements;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The module achievements of the scripts: it unlocks, counts and reads, a wrong name is refused at its line
@ExtendWith(BareEngineExtension.class)
class ScriptAchievementsModuleTest {
    private static final PlayerCounter WINS = PlayerCounter.of("game:wins");
    private static final Achievement SECRET = Achievement.of("game:secret");
    private static final Achievement THREE_WINS = Achievement.counted("game:three_wins", WINS, 3);

    @TempDir
    Path folder;

    private EngineAchievements achievements;
    private LuaScriptService service;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        achievements = TestAchievements.start(folder, new ManualExecutor(), true,
                TestAchievements.plugin("game", section -> section.register(SECRET, THREE_WINS)));
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() { return Identifier.ENGINE_NAMESPACE; }

            @Override
            public void register(EngineRegistry registry) {
                ScriptAchievements.Register(registry.scripting(), () -> achievements);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
    }

    private void run(String source) {
        service.load("scripts/test.lua", source.getBytes(StandardCharsets.UTF_8));
    }

    private String refusal(String source) {
        return assertThrows(ScriptException.class, () -> run(source)).getMessage();
    }

    @Test
    void aScriptUnlocksCountsAndReads() {
        assertEquals("false", service.eval("achievements.isUnlocked('game:secret')"));
        run("achievements.unlock('game:secret')");
        assertTrue(achievements.isUnlocked(SECRET));
        assertEquals("true", service.eval("achievements.isUnlocked('game:secret')"));

        run("achievements.add('game:wins')\nachievements.add('game:wins', 1)");
        assertEquals("true", service.eval("math.type(achievements.value('game:wins')) == 'integer'"));
        assertEquals("2", service.eval("achievements.value('game:wins')"));
        assertFalse(achievements.isUnlocked(THREE_WINS));
        run("achievements.add('game:wins', 5)");
        assertTrue(achievements.isUnlocked(THREE_WINS));
    }

    @Test
    void aWrongCallIsRefusedAtItsLine() {
        String unknown = refusal("\nachievements.unlock('game:absent')");
        assertTrue(unknown.startsWith("scripts/test.lua:2:") && unknown.contains("no achievement ->game:absent<-")
                && unknown.contains("achievement list"), unknown);
        // An achievement is not a counter
        String counter = refusal("achievements.add('game:secret')");
        assertTrue(counter.contains("no counter ->game:secret<-"), counter);
        String negative = refusal("achievements.add('game:wins', -1)");
        assertTrue(negative.contains("only grows"), negative);
        assertEquals(0, achievements.value(WINS));
    }
}
