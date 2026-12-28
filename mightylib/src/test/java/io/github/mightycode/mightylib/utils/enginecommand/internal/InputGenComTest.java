package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.*;

// The command input on the actions of a game in an engine without window: their bindings, the last device
class InputGenComTest {
    private static final InputScheme LEFT = InputScheme.of("game:left");

    // An input of the game, that the engine cannot describe
    private static final class Custom implements IAction {
        @Override
        public boolean getState(IInputSource inputs) { return false; }

        @Override
        public boolean actionPressed(IInputSource inputs) { return false; }

        @Override
        public boolean actionReleased(IInputSource inputs) { return false; }
    }

    private static final IPlugin GAME = new IPlugin() {
        @Override
        public String namespace() { return "game"; }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs().scheme(LEFT, 1)
                    .action(InputAction.of("game:fire"), any(on(LEFT, key(GLFW_KEY_SPACE)), key(GLFW_KEY_ENTER),
                            button(Gamepad.BUTTON_SOUTH), new Custom()))
                    // The same path as an action of the engine
                    .action(InputAction.of("game:menu/up"), key(GLFW_KEY_W))
                    .action(InputAction.of("game:free"));
        }
    };

    @TempDir
    private Path resources;
    private Engine engine;
    private Views.Scope scope;
    private Commands commands;

    @BeforeEach
    void setUp() {
        engine = HeadlessEngineTestAccess.start(new EngineConfig().setLogLevel(ELogLevel.ERROR)
                .setPlayerDataFolder(resources.resolve("player").toString()).addPlugin(GAME), resources, false);
        assertNotNull(engine);
        scope = Views.enter(engine);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new InputGenCom(), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    @AfterEach
    void tearDown() {
        scope.close();
        HeadlessEngineTestAccess.shutdown(engine);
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

    @Test
    void bindingsOfAnAction() {
        CommandResult result = run("input bindings fire");
        assertEquals("game:fire: [game:left] key:SPACE (Space) [mightylib:keyboard_mouse] key:ENTER (Enter)"
                + " [gamepads] button:SOUTH (A) [others] without name", result.getMessage());

        JSONArray actions = result.getData().getJSONArray("actions");
        assertEquals(1, actions.length());
        JSONObject fire = actions.getJSONObject(0);
        assertEquals("game:fire", fire.getString("id"));
        JSONObject schemes = fire.getJSONObject("schemes");
        assertEquals(2, schemes.length());
        assertEquals("key:SPACE", schemes.getJSONArray("game:left").getJSONObject(0).getString("input"));
        assertEquals("key:ENTER",
                schemes.getJSONArray("mightylib:keyboard_mouse").getJSONObject(0).getString("input"));
        assertEquals("Enter",
                schemes.getJSONArray("mightylib:keyboard_mouse").getJSONObject(0).getString("label"));
        assertEquals("button:SOUTH", fire.getJSONArray("gamepads").getJSONObject(0).getString("input"));
        assertEquals(1, fire.getJSONArray("others").length());
        assertFalse(fire.getJSONArray("others").getJSONObject(0).has("input"));
        assertEquals("", fire.getJSONArray("others").getJSONObject(0).getString("label"));
    }

    // One line per bound action, in the order of the identifiers
    @Test
    void bindingsOfEveryAction() {
        CommandResult result = run("input bindings");
        JSONArray actions = result.getData().getJSONArray("actions");
        String[] lines = result.getMessage().split("\n");
        assertEquals(engine.inputs().getActions().size(), actions.length());
        assertEquals(actions.length(), lines.length);
        assertTrue(lines[0].startsWith("game:fire:"), lines[0]);
        assertTrue(result.getMessage().contains("mightylib:menu/previous: [mightylib:keyboard_mouse]"
                + " (key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB (Left Shift + Tab)"), result.getMessage());
        assertFalse(result.getMessage().contains("game:free"), "not bound");
    }

    // Of the readings without player, then of each player
    @Test
    void theStateGivesTheLastDevice() {
        JSONObject data = run("input state").getData();
        assertEquals("mightylib:keyboard_mouse", data.getString("lastDevice"));
        JSONObject players = data.getJSONObject("players");
        assertEquals("game:left", players.getJSONObject("1").getString("lastDevice"));
        engine.inputs().player(4);
        players = run("input state").getData().getJSONObject("players");
        assertTrue(players.getJSONObject("4").isNull("lastDevice"));
    }

    @Test
    void anUnknownOrAmbiguousActionIsRefused() {
        fails("input bindings nothing", "Unknown action ->nothing<-");
        fails("input bindings menu/up", "Ambiguous action ->menu/up<-");
        assertEquals("game:menu/up: [mightylib:keyboard_mouse] key:W (W)",
                run("input bindings game:menu/up").getMessage());
    }
}
