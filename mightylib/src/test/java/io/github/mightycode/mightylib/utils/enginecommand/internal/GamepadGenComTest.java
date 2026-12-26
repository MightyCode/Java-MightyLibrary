package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.inputs.EGamepadBackend;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.Views;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The command gamepad on virtual gamepads of an engine without real ones: the data of each branch and its errors
@ExtendWith(BareEngineExtension.class)
class GamepadGenComTest {
    private Commands commands;
    private Views.Scope scope;
    private GamepadManager manager;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.currentOrNull();
        // No native library of SDL in the tests
        engine.config().setGamepadBackend(EGamepadBackend.NONE);
        scope = Views.enter(engine);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new GamepadGenCom(), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        manager = engine.contexts().getGamepadManager();
    }

    @AfterEach
    void tearDown() {
        manager.unload();
        scope.close();
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    private void fails(String line, String part) {
        CommandResult result = commands.execute(line);
        assertFalse(result.isSuccess(), line);
        assertTrue(result.getMessage().contains(part), result.getMessage());
    }

    // A virtual gamepad of the given model, connected at the next tick
    private int connect(String type) {
        int id = run("gamepad connect --type " + type).getData().getInt("id");
        manager.updateInputs();
        return id;
    }

    @Test
    void listGivesTheSourceAndTheVirtualGamepad() {
        int id = connect("ps5");
        JSONObject data = run("gamepad list").getData();
        assertEquals("none", data.getString("source"));
        assertEquals(1, data.getJSONArray("gamepads").length());
        JSONObject gamepad = data.getJSONArray("gamepads").getJSONObject(0);
        assertEquals(id, gamepad.getInt("id"));
        assertEquals("PS5", gamepad.getString("type"));
        assertEquals("CROSS", gamepad.getJSONObject("labels").getString("SOUTH"));
        assertTrue(gamepad.getBoolean("light"));
        assertTrue(gamepad.has("rumbleOutput"));
        assertTrue(gamepad.has("touchpads"));
    }

    @Test
    void listSaysWhoLostTheirGamepad() {
        connect("ps5");
        int id = connect("ps5");
        assertTrue(run("gamepad").getData().getJSONArray("lostPlayers").isEmpty());
        run("gamepad disconnect " + id);
        manager.updateInputs();
        CommandResult result = run("gamepad");
        assertEquals("[1]", result.getData().getJSONArray("lostPlayers").toString());
        assertTrue(result.getMessage().contains("lost their gamepad: player 1"), result.getMessage());
    }

    @Test
    void rumbleGivesItsHandleAndPlaysFromTheNextTick() {
        int id = connect("xbox_one");
        JSONObject data = run("gamepad " + id + " rumble --fade 0.5 0.3 1 2").getData();
        assertEquals(id, data.getInt("id"));
        assertTrue(data.getInt("handle") > 0);
        assertEquals(0.5, data.getDouble("fade"), 1e-6);
        assertEquals(1, data.getDouble("high"), 1e-6);

        data = run("gamepad " + id + " triggers 1 0 0.5").getData();
        assertTrue(data.getInt("handle") > 0);
        assertEquals(1, data.getDouble("left"), 1e-6);

        assertEquals(id, run("gamepad " + id + " rumble stop").getData().getInt("id"));
        assertTrue(run("gamepad rumble pause").getData().getBoolean("rumblePaused"));
        assertFalse(run("gamepad rumble resume").getData().getBoolean("rumblePaused"));
        assertEquals(0.5, run("gamepad rumble scale 0.5").getData().getDouble("scale"), 1e-6);
        assertEquals(0.5f, manager.getRumbleScale(), 1e-6f);
        assertEquals(0.25, run("gamepad rumble scale 0.25 1").getData().getDouble("scale"), 1e-6);
        assertEquals(0.25f, manager.getRumbleScale(1), 1e-6f);
        assertEquals(0.5f, manager.getRumbleScale(), 1e-6f);
    }

    @Test
    void sensorsLightAndTouchAreDescribed() {
        int id = connect("ps5");
        assertTrue(run("gamepad " + id + " sensors on").getData().getBoolean("sensors"));
        assertTrue(manager.getGamepad(id).isSensorsEnabled());

        JSONObject gyro = run("gamepad " + id + " gyro 0 1 0 5").getData();
        assertEquals("gyro", gyro.getString("sensor"));
        assertEquals(5, gyro.getInt("ticks"));
        assertEquals("[0,1,0]", gyro.getJSONArray("value").toString());

        JSONObject light = run("gamepad " + id + " led 1 0 0.5").getData();
        assertEquals("[1,0,0.5]", light.getJSONArray("color").toString());

        JSONObject touch = run("gamepad " + id + " touch 0 1 0.25 0.75 3").getData();
        assertEquals(1, touch.getInt("finger"));
        assertEquals(3, touch.getInt("ticks"));
    }

    @Test
    void buttonsAxesAndPlayersAreDescribed() {
        int id = connect("switch_pro");
        JSONObject button = run("gamepad " + id + " button SOUTH 2").getData();
        assertEquals("SOUTH", button.getString("button"));
        assertEquals(2, button.getInt("ticks"));
        assertEquals(0, run("gamepad " + id + " release SOUTH").getData().getInt("ticks"));

        JSONObject axis = run("gamepad " + id + " axis LEFT_X 0.5").getData();
        assertEquals("LEFT_X", axis.getString("axis"));
        assertEquals(0.5, axis.getDouble("value"), 1e-6);

        assertEquals(3, run("gamepad assign " + id + " 3").getData().getInt("player"));
        assertEquals(Gamepad.NO_PLAYER, run("gamepad unassign " + id).getData().getInt("player"));
        assertFalse(run("gamepad autoassign off").getData().getBoolean("autoAssign"));
    }

    @Test
    void mistakesAreErrorsOfTheCommand() {
        int id = connect("virtual");
        fails("gamepad 3 rumble 1 1 1", "No connected gamepad 3");
        fails("gamepad " + id + " button JUMP", "JUMP");
        fails("gamepad " + id + " button CROSS", "CROSS");
        fails("gamepad 3 led 1 1 1", "No connected gamepad 3");
    }
}
