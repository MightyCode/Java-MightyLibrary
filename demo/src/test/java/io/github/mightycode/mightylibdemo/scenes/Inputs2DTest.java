package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.SchemeId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The compact line of an action in the zone actions of Inputs2D (held, released, simulated), the players of its zone
// players (bindings of the duel, devices, halves of the keyboard swapped) and its zone controls, without GL
class Inputs2DTest {
    private static Inputs2D.Followed jump() {
        return new Inputs2D.Followed(InputAction.of("demo:jump"));
    }

    @Test
    void anActionNeverPressedIsUp() {
        Inputs2D.Followed jump = jump();
        jump.tick(1, false, false, false);

        assertEquals("  demo:jump  up  ↓0 ↑0  0.00", jump.line(0f, false));
    }

    @Test
    void anActionHeldCountsItsTicksAndKeepsTheTickOfItsPress() {
        Inputs2D.Followed jump = jump();
        jump.tick(118, true, false, true);
        jump.tick(119, false, false, true);
        jump.tick(120, false, false, true);

        assertEquals("> demo:jump  held 3  ↓1@118 ↑0  1.00", jump.line(1f, false));
    }

    @Test
    void anActionReleasedIsUpAndKeepsTheTickOfItsRelease() {
        Inputs2D.Followed jump = jump();
        jump.tick(10, true, false, true);
        jump.tick(11, false, true, false);
        jump.tick(20, true, false, true);
        jump.tick(21, false, true, false);
        jump.tick(22, false, false, false);

        assertEquals("  demo:jump  up  ↓2@20 ↑2@21  0.00", jump.line(0f, false));
    }

    @Test
    void aSimulatedActionSaysSo() {
        Inputs2D.Followed jump = jump();
        jump.tick(5, true, false, true);

        assertEquals("> demo:jump  held 1  ↓1@5 ↑0  0.50  sim", jump.line(0.5f, true));
    }

    @Test
    void thePlayersSwapTheirHalvesOfTheKeyboard() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            InputPlayers players = engine.inputs().players();
            assertEquals("Player 0: keyboard_mouse, duel_left_side", Inputs2D.devices(players, 0));
            assertEquals("Player 1: duel_right_side", Inputs2D.devices(players, 1));

            Inputs2D.swapSides(players);
            assertEquals("Player 0: keyboard_mouse, duel_right_side", Inputs2D.devices(players, 0));
            assertEquals("Player 1: duel_left_side", Inputs2D.devices(players, 1));

            // A half that nobody has goes to the other player, who gives theirs to nobody
            players.unassign(SchemeId.DUEL_LEFT);
            Inputs2D.swapSides(players);
            assertEquals("Player 0: keyboard_mouse, duel_left_side", Inputs2D.devices(players, 0));
            assertEquals("Player 1: no device", Inputs2D.devices(players, 1));
            assertEquals("last used: keyboard_mouse", Inputs2D.lastDevice(engine.inputs().player(0)));
            assertEquals("last used: none", Inputs2D.lastDevice(engine.inputs().player(1)));
        }
    }

    @Test
    void anActionOfTheDuelIsFollowedForEachPlayer() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            Inputs2D.Followed first = new Inputs2D.Followed(ActionId.DUEL_FIRE);
            Inputs2D.Followed second = new Inputs2D.Followed(ActionId.DUEL_FIRE);
            engine.player(1).hold("duel_fire");
            engine.step();
            first.tick(1, engine.player(0).inputs());
            second.tick(1, engine.player(1).inputs());

            assertEquals("  demo:duel_fire  up  ↓0 ↑0  0.00", first.line(0f, false));
            assertEquals("> demo:duel_fire  held 1  ↓1@1 ↑0  1.00", second.line(1f, false));
        }
    }

    // The zone controls follows what the commands change
    @Test
    void theInputsOfThePlayerAreShown() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            ControlsText controls = new ControlsText(engine.engine().controls());
            assertEquals("Inputs of the player: keyboard / gamepad\nJump: key:SPACE / button:SOUTH\n"
                    + "Strike: key:X / button:WEST\nInteract: key:E, key:K (fixed) / button:NORTH\nLast change: none",
                    controls.text());

            CommandResult choice = engine.execute("input bind jump keyboard_mouse 1 key:X");
            assertTrue(choice.isSuccess(), choice.getMessage());
            assertEquals("X was Strike, which now has Space", choice.getMessage());
            assertEquals("Inputs of the player: keyboard / gamepad\nJump: key:X / button:SOUTH\n"
                    + "Strike: key:SPACE / button:WEST\nInteract: key:E, key:K (fixed) / button:NORTH\n"
                    + "Last change: Jump: key:X / button:SOUTH; Strike: key:SPACE / button:WEST", controls.text());

            assertTrue(engine.execute("input bind jump keyboard_mouse 1 key:J").isSuccess());
            assertTrue(controls.text().endsWith("Last change: Jump: key:J / button:SOUTH"), controls.text());
            // Nothing new
            assertTrue(controls.text().endsWith("Last change: Jump: key:J / button:SOUTH"), controls.text());
        }
    }

    // F1 opens the help of every scene, K always interacts, A moves the character that jumps
    @Test
    void theKeysOfOtherActionsAreRefused() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            for (String key : List.of("F1", "K", "A")) {
                CommandResult choice = engine.execute("input bind jump keyboard_mouse 1 key:" + key);
                assertFalse(choice.isSuccess(), key);
                assertEquals("FIXED", choice.getData().getString("status"), key);
            }
            assertTrue(engine.engine().controls().isDefault(ActionId.JUMP));
            // V splits the view of Scene3D, where nobody jumps
            assertTrue(engine.execute("input bind jump keyboard_mouse 1 key:V").isSuccess());
            assertTrue(engine.engine().controls().conflicts().isEmpty());
        }
    }

    @Test
    void anActionSimulatedForAnyPlayerIsMarkedWithoutPlayer() {
        try (TestEngine engine = MightyTest.headless(new DemoTestConfig().get()).start()) {
            assertFalse(Inputs2D.isSimulated(engine.inputs(), ActionId.DUEL_FIRE));
            engine.player(1).hold("duel_fire");
            engine.step();
            assertTrue(Inputs2D.isSimulated(engine.inputs(), ActionId.DUEL_FIRE));
        }
    }
}
