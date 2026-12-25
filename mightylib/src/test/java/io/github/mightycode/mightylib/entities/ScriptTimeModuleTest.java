package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.sounds.ISoundService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The module time of the engine from a script (declared/scripts/time/timekeeper.lua): the clocks read, the game paused
 * (with a name or not) and slowed down, a freeze on a hit (a signal), a negative scale or duration refused at the line of the script.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptTimeModuleTest {
    private static final EngineScriptModules.ISounds NO_SOUND = new EngineScriptModules.ISounds() {
        @Override
        public ISoundService service() {
            return null;
        }

        @Override
        public SoundData find(String name) {
            return null;
        }
    };

    private ScriptedWorldFixture fixture;
    private Entity keeper;
    private Clock game;

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared",
                registry -> EngineScriptModules.Register(registry.scripting(), () -> null, NO_SOUND, () -> null));
        keeper = fixture.scripted("time/timekeeper", 0, 0, 8, 8, MapProperties.EMPTY);
        game = Engine.current().time().game();
    }

    // The time of the game of the engine is shared by the tests of the thread: back to its defaults
    @AfterEach
    void tearDown() {
        game.resumeAll();
        game.setScale(1);
        game.unfreeze();
        fixture.close();
    }

    private IScriptCall call(String function) {
        return fixture.call(keeper, function);
    }

    private void invoke(IScriptCall call) {
        assertTrue(call.invoke(), fixture.errors());
    }

    @Test
    void aScriptReadsTheClocksOfItsEngine() {
        GameTime time = Engine.current().time();
        IScriptCall read = call("read");
        assertTrue(read.invoke(6), fixture.errors());
        assertEquals(time.currentTime(), read.number(0), 1e-9);
        assertEquals(time.deltaTime(), read.number(1), 1e-6);
        assertEquals(time.realTime(), read.number(2), 1e-9);
        assertEquals(1, read.number(3));
        assertFalse(read.bool(4));
        assertFalse(read.bool(5));
    }

    @Test
    void aScriptPausesAndSlowsDownTheGame() {
        invoke(call("pauseGame"));
        assertTrue(game.isPaused());
        IScriptCall read = call("read");
        assertTrue(read.invoke(6), fixture.errors());
        assertTrue(read.bool(4));
        invoke(call("resumeGame"));
        assertFalse(game.isPaused());

        invoke(call("slow").arg(0.5));
        assertEquals(0.5f, game.scale());
    }

    // A dialog of a script over the menu of the game: each lifts its own pause
    @Test
    void aScriptPausesByAName() {
        game.pause();
        invoke(call("pauseGame").arg("game:dialog"));
        assertTrue(game.isPausedBy(Identifier.of("game", "dialog")));
        invoke(call("resumeGame"));
        IScriptCall paused = call("pausedBy").arg("game:dialog");
        assertTrue(paused.invoke(1), fixture.errors());
        assertTrue(paused.bool(0));
        paused = call("pausedBy").arg("game:menu");
        assertTrue(paused.invoke(1), fixture.errors());
        assertFalse(paused.bool(0));
        invoke(call("resumeGame").arg("game:dialog"));
        assertFalse(game.isPaused());
    }

    @Test
    void aPauseWhoseNameIsNoIdentifierIsRefusedAtTheLine() {
        assertFalse(call("pauseGame").arg("dialog").invoke());
        assertTrue(fixture.errors().contains("time.pause: the name ->dialog<-"), fixture.errors());
        assertTrue(fixture.errors().contains("timekeeper.lua:9"), fixture.errors());
        assertFalse(game.isPaused());
    }

    // A hit stop: the script of the entity hit freezes the game
    @Test
    void aHitFreezesTheGameFromAScript() {
        fixture.world.signals().send(keeper, "hit", null, null);
        fixture.world.update(0.1f);
        assertTrue(game.isFrozen());
        assertEquals(0.1f, game.freezeLeft(), 1e-6);
    }

    @Test
    void aNegativeScaleOrDurationIsRefusedAtTheLine() {
        assertFalse(call("slow").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("time.setScale"), fixture.errors());
        assertFalse(call("freezeFor").arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("time.freeze"), fixture.errors());
        assertEquals(1f, game.scale());
        assertFalse(game.isFrozen());
    }

    // Beyond a float (the clock reads floats): refused at the line, not an infinite scale or freeze
    @Test
    void aScaleOrDurationOutOfFloatIsRefusedAtTheLine() {
        for (double value : new double[]{1e39, Double.POSITIVE_INFINITY}) {
            assertFalse(call("slow").arg(value).invoke());
            assertTrue(fixture.errors().contains("time.setScale"), fixture.errors());
            assertFalse(call("freezeFor").arg(value).invoke());
            assertTrue(fixture.errors().contains("time.freeze"), fixture.errors());
        }
        assertEquals(1f, game.scale());
        assertFalse(game.isFrozen());
    }
}
