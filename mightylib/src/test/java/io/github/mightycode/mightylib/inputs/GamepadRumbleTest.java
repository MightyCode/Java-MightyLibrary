package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The rumble effects combined by the engine: time of the engine (ticks of 0.1 s here), scale, pause, focus, sendings
class GamepadRumbleTest {
    private static final float TICK = 0.1f;
    private static final float EPSILON = 1e-5f;

    private FakeGamepadSource source;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        source = new FakeGamepadSource();
        manager = new GamepadManager(source);
        manager.init();
    }

    private void tick() {
        manager.updateInputs(TICK, true);
    }

    private Gamepad virtualGamepad() {
        Gamepad gamepad = manager.connectVirtual();
        tick();
        return gamepad;
    }

    // A real pad of the fake source that can rumble, triggers included
    private Gamepad realGamepad() {
        source.capabilities.put(0, IGamepadSource.CAP_RUMBLE | IGamepadSource.CAP_TRIGGER_RUMBLE);
        source.plug(0, true);
        tick();
        source.rumbles.clear();
        return manager.getGamepad(0);
    }

    @Test
    void eachMotorTakesTheStrongestEffect() {
        Gamepad gamepad = virtualGamepad();
        int purr = gamepad.rumble(0.2f, 0.6f, 10);
        int impact = gamepad.rumble(0.9f, 0.1f, 0.3f);
        assertNotEquals(0, purr);
        assertNotEquals(purr, impact);
        // From the next tick
        assertEquals(0, gamepad.getRumbleLow());

        tick();
        assertEquals(0.9f, gamepad.getRumbleLow(), EPSILON);
        assertEquals(0.6f, gamepad.getRumbleHigh(), EPSILON);
        assertEquals(0, gamepad.getRumbleLeftTrigger());
    }

    @Test
    void anEffectEndsAtItsDurationToTheTick() {
        Gamepad gamepad = virtualGamepad();
        int handle = gamepad.rumble(1, 1, 0.3f);
        // 0.3 s of ticks of 0.1 s: three ticks
        for (int i = 0; i < 3; ++i) {
            tick();
            assertEquals(1, gamepad.getRumbleLow(), EPSILON, "tick " + i);
        }
        tick();
        assertEquals(0, gamepad.getRumbleLow());
        assertFalse(gamepad.isRumbling(handle));
        assertFalse(gamepad.stopRumble(handle), "Already ended");
    }

    @Test
    void theFadeIsLinearOverTheLastSeconds() {
        Gamepad gamepad = virtualGamepad();
        gamepad.rumble(0.8f, 0.4f, 1, 0.4f);
        // Elapsed 0, then 0.1... 0.6: full until 0.6 s, then 0.4 s of fade
        for (int i = 0; i < 7; ++i)
            tick();
        assertEquals(0.8f, gamepad.getRumbleLow(), EPSILON);
        tick();
        // 0.3 s left of 0.4: three quarters
        assertEquals(0.6f, gamepad.getRumbleLow(), EPSILON);
        assertEquals(0.3f, gamepad.getRumbleHigh(), EPSILON);
        tick();
        assertEquals(0.4f, gamepad.getRumbleLow(), EPSILON);
    }

    @Test
    void oneHandleStopsAloneOrAllAtOnce() {
        Gamepad gamepad = virtualGamepad();
        int strong = gamepad.rumble(1, 0, 10);
        int weak = gamepad.rumble(0.3f, 0, 10);
        int triggers = gamepad.rumbleTriggers(0.5f, 0.7f, 10);

        assertTrue(gamepad.stopRumble(strong));
        tick();
        assertEquals(0.3f, gamepad.getRumbleLow(), EPSILON);
        assertEquals(0.7f, gamepad.getRumbleRightTrigger(), EPSILON);
        assertTrue(gamepad.isRumbling(weak));

        gamepad.stopRumble();
        tick();
        assertEquals(0, gamepad.getRumbleLow());
        assertEquals(0, gamepad.getRumbleLeftTrigger());
        assertFalse(gamepad.isRumbling(triggers));
        assertFalse(gamepad.stopRumble(0));
    }

    @Test
    void aFullTableReplacesTheEffectThatEndsTheSoonest() {
        Gamepad gamepad = virtualGamepad();
        int soonest = gamepad.rumble(1, 0, 0.5f);
        for (int i = 1; i < GamepadRumble.MAX_EFFECTS; ++i)
            gamepad.rumble(0.1f, 0, 5 + i);

        int added = gamepad.rumble(0.2f, 0, 1);
        assertNotEquals(0, added);
        assertFalse(gamepad.isRumbling(soonest));
        assertTrue(gamepad.isRumbling(added));
        tick();
        assertEquals(0.2f, gamepad.getRumbleLow(), EPSILON);
    }

    @Test
    void theScaleAppliesToEveryOutput() {
        Gamepad gamepad = virtualGamepad();
        gamepad.rumble(0.8f, 1, 10);
        manager.setRumbleScale(0.5f);
        tick();
        assertEquals(0.4f, gamepad.getRumbleLow(), EPSILON);
        assertEquals(0.5f, gamepad.getRumbleHigh(), EPSILON);

        manager.setRumbleScale(0);
        tick();
        assertEquals(0, gamepad.getRumbleHigh());
        // The effect still plays: back with the scale
        manager.setRumbleScale(1);
        tick();
        assertEquals(1, gamepad.getRumbleHigh(), EPSILON);

        assertThrows(IllegalArgumentException.class, () -> manager.setRumbleScale(1.5f));
        assertThrows(IllegalArgumentException.class, () -> manager.setRumbleScale(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> manager.setRumbleScale(Float.NaN));
        assertEquals(1, manager.getRumbleScale());
    }

    // One player wants less rumble than the other, on any pad; the scale of every rumble counts too
    @Test
    void aPlayerHasTheirOwnScale() {
        Gamepad first = virtualGamepad();
        Gamepad second = virtualGamepad();
        assertEquals(1, second.getPlayer());
        manager.setRumbleScale(1, 0.5f);
        first.rumble(0.8f, 0, 10);
        second.rumble(0.8f, 0, 10);
        tick();
        assertEquals(0.8f, first.getRumbleLow(), EPSILON);
        assertEquals(0.4f, second.getRumbleLow(), EPSILON);
        manager.setRumbleScale(0.5f);
        tick();
        assertEquals(0.4f, first.getRumbleLow(), EPSILON);
        assertEquals(0.2f, second.getRumbleLow(), EPSILON);

        assertEquals(0.5f, manager.getRumbleScale(1));
        assertEquals(1, manager.getRumbleScale(0));
        assertThrows(IllegalArgumentException.class, () -> manager.setRumbleScale(-1, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> manager.setRumbleScale(0, 2f));
    }

    @Test
    void invalidEffectsAreRefused() {
        Gamepad gamepad = virtualGamepad();
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumble(1.2f, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumble(0, -0.1f, 1));
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumble(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumble(0, 0, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumble(0, 0, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> gamepad.rumbleTriggers(0, 0, 1, -1));
    }

    @Test
    void thePauseSilencesAndFreezesTheTime() {
        Gamepad gamepad = virtualGamepad();
        int handle = gamepad.rumble(1, 1, 0.2f);
        tick();
        manager.pauseRumble();
        assertTrue(manager.isRumblePaused());
        for (int i = 0; i < 10; ++i) {
            tick();
            assertEquals(0, gamepad.getRumbleLow());
        }
        assertTrue(gamepad.isRumbling(handle), "Its time stopped");

        manager.resumeRumble();
        tick();
        assertEquals(1, gamepad.getRumbleLow(), EPSILON);
        tick();
        assertEquals(0, gamepad.getRumbleLow());
    }

    // The pause of the time of the game pauses the rumble by itself, without lifting the pause asked by the game
    @Test
    void thePauseOfTheGameSilencesAndKeepsThePauseOfTheGameItself() {
        Gamepad gamepad = virtualGamepad();
        int handle = gamepad.rumble(1, 1, 0.2f);
        tick();
        manager.followGameTime(true);
        assertTrue(manager.isRumblePausedByGame());
        assertFalse(manager.isRumblePaused());
        for (int i = 0; i < 5; ++i) {
            tick();
            assertEquals(0, gamepad.getRumbleLow());
        }
        assertTrue(gamepad.isRumbling(handle), "its time stopped");

        // Paused by the game during the pause of its time: still paused when the time resumes
        manager.pauseRumble();
        manager.followGameTime(false);
        tick();
        assertEquals(0, gamepad.getRumbleLow());

        manager.resumeRumble();
        tick();
        assertEquals(1, gamepad.getRumbleLow(), EPSILON);
    }

    @Test
    void withoutFocusTheOutputIsZeroAndTheTimeGoesOn() {
        Gamepad gamepad = virtualGamepad();
        gamepad.rumble(1, 1, 0.5f);
        tick();
        manager.updateInputs(TICK, false);
        assertEquals(0, gamepad.getRumbleLow());

        manager.updateInputs(TICK, true);
        assertEquals(1, gamepad.getRumbleLow(), EPSILON);
        // 0.5 s: its time went on while silent
        tick();
        tick();
        assertEquals(1, gamepad.getRumbleLow(), EPSILON);
        tick();
        assertEquals(0, gamepad.getRumbleLow());
    }

    @Test
    void aDisconnectionEndsTheEffects() {
        Gamepad gamepad = realGamepad();
        int handle = gamepad.rumble(1, 1, 10);
        tick();
        source.unplug(0);
        tick();
        assertFalse(gamepad.isRumbling(handle));
        assertEquals(0, gamepad.getRumbleLow());

        source.rumbles.clear();
        source.plug(0, true);
        tick();
        assertEquals(0, gamepad.getRumbleLow());
        assertTrue(source.rumbles.isEmpty(), "Nothing plays when it comes back");
        // Refused while disconnected
        source.unplug(0);
        tick();
        assertEquals(0, gamepad.rumble(1, 1, 1));
    }

    @Test
    void aPadThatCannotRumbleRefusesTheEffect() {
        source.plug(0, true);
        tick();
        Gamepad gamepad = manager.getGamepad(0);
        assertFalse(gamepad.canRumble());
        assertEquals(0, gamepad.rumble(1, 1, 1));
        assertEquals(0, gamepad.rumbleTriggers(1, 1, 1));
        tick();
        assertTrue(source.rumbles.isEmpty());
    }

    @Test
    void theRumbleIsSentWhenItChangesAndAgainEveryHalfSecond() {
        Gamepad gamepad = realGamepad();
        gamepad.rumble(0.5f, 1, 2);
        tick();
        // Duration given to the pad: the resend interval and a tick, so that a frozen loop stops it
        assertEquals(List.of("0 motors 0.5 1.0 600"), source.rumbles);

        source.rumbles.clear();
        for (int i = 0; i < 4; ++i)
            tick();
        assertTrue(source.rumbles.isEmpty(), "Unchanged: not sent again before 0.5 s");
        tick();
        assertEquals(List.of("0 motors 0.5 1.0 600"), source.rumbles);

        source.rumbles.clear();
        gamepad.rumbleTriggers(0, 0.25f, 0.1f);
        tick();
        assertEquals(List.of("0 triggers 0.0 0.25 600"), source.rumbles);
        source.rumbles.clear();
        tick();
        assertEquals(List.of("0 triggers 0.0 0.0 600"), source.rumbles, "Its end is sent");
    }

    @Test
    void unloadSendsZeroToThePadsThatRumble() {
        Gamepad gamepad = realGamepad();
        gamepad.rumble(1, 1, 10);
        gamepad.rumbleTriggers(1, 0, 10);
        tick();
        source.rumbles.clear();

        manager.unload();
        assertEquals(List.of("0 motors 0.0 0.0 1", "0 triggers 0.0 0.0 1"), source.rumbles);
    }

    @Test
    void theConvenienceOfAPlayerAndOfEveryPlayer() {
        Gamepad first = virtualGamepad();
        Gamepad second = virtualGamepad();
        Gamepad withoutPlayer = virtualGamepad();
        manager.unassignPlayer(withoutPlayer);

        assertTrue(manager.rumble(1, 0.5f, 0, 1));
        tick();
        assertEquals(0, first.getRumbleLow());
        assertEquals(0.5f, second.getRumbleLow(), EPSILON);

        assertTrue(manager.rumbleTriggers(GamepadManager.ANY_PLAYER, 1, 0, 1));
        tick();
        assertEquals(1, first.getRumbleLeftTrigger(), EPSILON);
        assertEquals(1, second.getRumbleLeftTrigger(), EPSILON);
        assertEquals(0, withoutPlayer.getRumbleLeftTrigger(), "Only the pads of the players");

        manager.stopRumble(GamepadManager.ANY_PLAYER);
        tick();
        assertEquals(0, second.getRumbleLow());
        assertFalse(manager.rumble(7, 1, 1, 1), "No pad for this player");
    }

    @Test
    void neitherAnEffectNorTheRumbleOfATickAllocates() {
        Gamepad gamepad = virtualGamepad();
        // The rumble part of the tick only: the simulated buttons of updateInputs are another matter
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                gamepad.rumble(0.5f, 0.5f, 0.05f, 0.02f);
                manager.updateRumble(0.016f, true);
            }
        }, gamepad::stopRumble, 4000);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 30, 50, 60, 90, 100, 120, 240, 1000})
    void anEffectOfAWholeNumberOfTicksEndsAtItsLastTick(int tps) {
        float delta = (float) (Math.round(1e9 / tps) / 1e9);
        GamepadRumble rumble = new GamepadRumble();
        int handle = rumble.add(false, 1, 1, 1, 0);
        // Its time starts at the tick after the one it is asked in
        rumble.advance(delta);
        for (int i = 1; i < tps; ++i)
            rumble.advance(delta);
        assertTrue(rumble.isPlaying(handle));
        rumble.advance(delta);
        assertFalse(rumble.isPlaying(handle));
    }
}
