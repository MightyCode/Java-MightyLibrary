package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

// The command time: the state of the clocks, pause, tick by tick, scale, freeze; on a manual source of 1 / 60 s ticks
@ExtendWith(BareEngineExtension.class)
class TimeGenComTest {
    private static final long TICK_NANOS = 1_000_000_000L / 60;

    private final AtomicLong source = new AtomicLong();
    private Commands commands;
    private GameTime time;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, source::get);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new TimeGenCom(() -> time), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    // The time of the game of the engine is shared by the tests of the thread: back to its defaults
    @AfterEach
    void tearDown() {
        Clock game = time.game();
        game.resumeAll();
        game.setScale(1);
        while (game.isFrozen())
            tick();
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    private void tick() {
        source.addAndGet(TICK_NANOS);
        MainUtilsAccess.time().tick(time);
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    @Test
    void describesTheClocks() {
        tick();
        CommandResult result = run("time");
        assertTrue(result.getMessage().startsWith("real 0.017 s, game 0.017 s, scale 1, cap "), result.getMessage());
        JSONObject data = result.getData();
        assertEquals(time.realTime(), data.getDouble("realTime"), 1e-9);
        assertEquals(1, data.getDouble("scale"));
        assertFalse(data.getBoolean("paused"));
        assertEquals(time.maxGameDelta(), data.getDouble("maxDelta"), 1e-6);
    }

    @Test
    void pausesThenResumesTheGameOnly() {
        assertEquals("Game paused", run("time pause").getMessage());
        tick();
        assertEquals(0f, time.deltaTime());
        assertTrue(time.realDeltaTime() > 0);
        CommandResult state = run("time");
        assertTrue(state.getMessage().contains(", paused by mightylib:console,"), state.getMessage());
        assertEquals("[\"mightylib:console\"]", state.getData().getJSONArray("pauses").toString());

        assertEquals("Game resumed", run("time resume").getMessage());
        tick();
        assertTrue(time.deltaTime() > 0);
    }

    // The pause of the game (its menu) and the one of the console: each lifts its own, unless all is asked
    @Test
    void resumesItsOwnPauseUnlessAllAreAsked() {
        Clock game = time.game();
        game.pause();
        run("time pause");
        game.resume();
        assertTrue(game.isPaused());

        game.pause();
        assertEquals("Still paused by mightylib:default (time resume all lifts every pause)",
                run("time resume").getMessage());
        assertTrue(game.isPaused());
        assertEquals("Game resumed", run("time resume all").getMessage());
        assertFalse(game.isPaused());
    }

    @Test
    void stepsTickByTickOnlyInAPause() {
        CommandResult refused = commands.execute("time step");
        assertFalse(refused.isSuccess());
        assertEquals("The game is not paused: time pause first", refused.getMessage());

        run("time pause");
        assertEquals("3 ticks to step", run("time step 3").getMessage());
        assertEquals(3, run("time").getData().getInt("stepsLeft"));
        for (int i = 0; i < 5; ++i)
            tick();
        assertEquals(3 * time.fixedDeltaTime(), time.currentTime(), 1e-6);
        assertEquals("1 tick to step", run("time step").getMessage());
    }

    @Test
    void scalesTheGameAndRefusesANegativeScale() {
        assertEquals("Scale of the game: 0.5", run("time scale 0.5").getMessage());
        assertEquals(0.5f, time.game().scale());
        tick();
        assertEquals(time.realDeltaTime() / 2, time.deltaTime(), 1e-6);
        assertFalse(commands.execute("time scale -1").isSuccess());
        assertEquals(0.5f, time.game().scale());
    }

    @Test
    void freezesForRealSeconds() {
        assertEquals("Game frozen for 0.05 s", run("time freeze 0.05").getMessage());
        assertTrue(run("time").getMessage().contains(", frozen 0.050 s"));
        tick();
        tick();
        tick();
        assertEquals(0, time.currentTime());
        tick();
        assertTrue(time.deltaTime() > 0);
        assertFalse(commands.execute("time freeze -1").isSuccess());
    }
}
