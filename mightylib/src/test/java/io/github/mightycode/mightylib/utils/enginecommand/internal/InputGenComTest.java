package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.inputs.ActionInputs;
import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.IInputSource;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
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
import java.util.List;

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
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction STRIKE = InputAction.of("game:strike");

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
                    .action(JUMP, any(key(GLFW_KEY_J), key(GLFW_KEY_K), button(Gamepad.BUTTON_NORTH)))
                    .remappable(JUMP, "Jump").impose(JUMP, key(GLFW_KEY_K))
                    .action(STRIKE, key(GLFW_KEY_L)).remappable(STRIKE, "Strike")
                    .set(ActionSet.of("game:on_foot"), JUMP, STRIKE)
                    .action(InputAction.of("game:map")).remappable(InputAction.of("game:map"), "Map")
                    .action(InputAction.of("game:free"));
        }
    };

    @TempDir
    private Path resources;
    private Engine engine;
    private Views.Scope scope;
    private Commands commands;

    @BeforeEach
    void setUp() { start(GAME); }

    private void start(IPlugin... plugins) {
        EngineConfig config = new EngineConfig().setLogLevel(ELogLevel.ERROR)
                .setPlayerDataFolder(resources.resolve("player").toString());
        for (IPlugin plugin : plugins)
            config.addPlugin(plugin);
        engine = HeadlessEngineTestAccess.start(config, resources, false);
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
        assertTrue(result.getMessage().contains("mightylib:menu/previous (mightylib:menus): [mightylib:keyboard_mouse]"
                + " (key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB (Left Shift + Tab)"), result.getMessage());
        assertFalse(result.getMessage().contains("game:free"), "not bound");
    }

    @Test
    void bindingsOfAnActionThePlayerCanChange() {
        assertEquals("game:jump (remappable; game:on_foot): [mightylib:keyboard_mouse] key:J (J), key:K (K, imposed)"
                + " [gamepads] button:NORTH (Y)", run("input bindings jump").getMessage());
        run("input bind jump gamepads 1 button:WEST");
        CommandResult result = run("input bindings jump");
        assertTrue(result.getMessage().startsWith("game:jump (remappable, changed; game:on_foot):"),
                result.getMessage());

        JSONObject jump = result.getData().getJSONArray("actions").getJSONObject(0);
        assertTrue(jump.getBoolean("remappable"));
        assertTrue(jump.getBoolean("changed"));
        assertEquals("[\"game:on_foot\"]", jump.getJSONArray("sets").toString());
        JSONArray keys = jump.getJSONObject("schemes").getJSONArray("mightylib:keyboard_mouse");
        assertFalse(keys.getJSONObject(0).getBoolean("imposed"));
        assertTrue(keys.getJSONObject(1).getBoolean("imposed"));

        JSONObject fire = run("input bindings fire").getData().getJSONArray("actions").getJSONObject(0);
        assertFalse(fire.getBoolean("remappable"));
        assertFalse(fire.getBoolean("changed"));
        assertTrue(fire.getJSONArray("sets").isEmpty());
    }

    @Test
    void aChoiceExchangesTheInputsOfTwoActions() {
        CommandResult result = run("input bind jump keyboard_mouse 1 key:L");
        assertEquals("L was Strike, which now has J", result.getMessage());
        JSONObject data = result.getData();
        assertEquals("DONE", data.getString("status"));
        assertEquals("game:jump", data.getString("action"));
        assertEquals("mightylib:keyboard_mouse", data.getString("group"));
        assertEquals("[\"key:L\"]", data.getJSONArray("inputs").toString());
        assertEquals(1, data.getJSONArray("others").length());
        JSONObject other = data.getJSONArray("others").getJSONObject(0);
        assertEquals("game:strike", other.getString("action"));
        assertEquals("mightylib:keyboard_mouse", other.getString("group"));
        assertEquals("key:J", other.getString("input"));

        // At once in the inputs of the engine
        assertEquals("L", engine.inputs().text(JUMP));
        assertEquals("J", engine.inputs().text(STRIKE));
        assertEquals("UNCHANGED", run("input bind jump keyboard_mouse 1 key:L").getData().getString("status"));
    }

    // A game that gives the gamepad of each player a group of its own
    @Test
    void anInputIsThatOfThePlayerOfAGamepad() {
        tearDown();
        start(GAME, new IPlugin() {
            @Override
            public String namespace() { return "duel"; }

            @Override
            public void register(EngineRegistry registry) {
                registry.inputs().gamepad(0, "Left player").gamepad(1, "Right player");
            }
        });
        assertEquals("gamepads/1", run("input bind jump gamepads/1 1 button:WEST").getData().getString("group"));
        CommandResult result = run("input bindings jump");
        assertTrue(result.getMessage().endsWith("[gamepads] button:NORTH (Y) [gamepads/1] button:WEST (X)"),
                result.getMessage());
        JSONObject jump = result.getData().getJSONArray("actions").getJSONObject(0);
        assertEquals("button:WEST", jump.getJSONArray("gamepads/1").getJSONObject(0).getString("input"));
        assertFalse(jump.has("gamepads/0"));
        fails("input bind jump gamepads 1 button:WEST", "gamepads/0, gamepads/1");
        fails("input bind jump gamepads/2 1 button:WEST", "gamepads/0, gamepads/1");
    }

    // The number after the last one adds an input, that unbind takes back
    @Test
    void anInputIsAddedAndRemoved() {
        run("input bind jump gamepads 2 button:WEST");
        CommandResult removed = run("input unbind jump gamepads 1");
        assertEquals("[\"button:WEST\"]", removed.getData().getJSONArray("inputs").toString());
        CommandResult refused = commands.execute("input unbind jump gamepads 1");
        assertFalse(refused.isSuccess());
        assertEquals("ONLY_INPUT", refused.getData().getString("status"));

        // An action the game binds to nothing
        run("input bind map keyboard_mouse 1 key:M");
        assertEquals("M", engine.inputs().text(InputAction.of("game:map")));
        run("input unbind map keyboard_mouse 1");
        assertEquals("game:map (remappable): no input", run("input bindings map").getMessage());
    }

    @Test
    void aRefusedChoiceSaysWhy() {
        CommandResult result = commands.execute("input bind jump keyboard_mouse 1 key:W");
        assertFalse(result.isSuccess());
        assertEquals("FIXED", result.getData().getString("status"));
        assertEquals("game:menu/up", result.getData().getJSONArray("others").getJSONObject(0).getString("action"));
        assertEquals("key:W", result.getData().getJSONArray("others").getJSONObject(0).getString("input"));
        assertEquals("W is always Up", result.getMessage());

        fails("input bind fire left 1 key:X", "game:fire");
        fails("input bind nothing gamepads 1 button:WEST", "Unknown action ->nothing<-");
        fails("input bind jump middle 1 key:X", "Unknown scheme ->middle<-");
        fails("input bind jump left 1 key:X", "game:left");
        fails("input bind jump keyboard_mouse 3 key:X", "has 1 input(s)");
        fails("input unbind jump keyboard_mouse 2", "has 1 input(s)");
        fails("input bind jump gamepads 1 key:X", "gamepads");
        fails("input bind jump gamepads 1 nothing", "nothing");
        assertTrue(engine.controls().isDefault(JUMP));
    }

    @Test
    void theInputsOfTheGameComeBack() {
        run("input bind jump keyboard_mouse 1 key:L");
        run("input bind jump gamepads 1 button:WEST");
        assertEquals("DONE", run("input reset jump").getData().getString("status"));
        assertEquals("J", engine.inputs().text(JUMP));
        assertEquals("L", engine.inputs().text(STRIKE));

        run("input bind strike keyboard_mouse 1 key:X");
        assertEquals("Every action has its default inputs again", run("input reset").getMessage());
        assertEquals("L", engine.inputs().text(STRIKE));
        fails("input reset fire", "game:fire");
    }

    @Test
    void theConflictsAreListed() {
        CommandResult none = run("input conflicts");
        assertEquals("No conflict", none.getMessage());
        assertTrue(none.getData().getJSONArray("conflicts").isEmpty());

        // Without the rules of a choice
        InputGroup keyboard = InputGroup.of(InputScheme.KEYBOARD_MOUSE);
        engine.options().set(engine.controls().option(STRIKE),
                ActionInputs.NONE.with(keyboard, List.of(key(GLFW_KEY_J))));
        CommandResult result = run("input conflicts");
        assertTrue(result.getMessage().startsWith("key:J: "), result.getMessage());
        JSONObject conflict = result.getData().getJSONArray("conflicts").getJSONObject(0);
        assertEquals("key:J", conflict.getString("input"));
        assertEquals(2, conflict.getJSONArray("uses").length());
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
