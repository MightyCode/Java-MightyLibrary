package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.internal.ScreenGenCom;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The screens by name: opened by their identifier, listed and driven by the command screen
class ScreenRegistryTest {
    private static final Identifier OPTIONS = Identifier.parse("game:options");

    private static final class Options extends Screen {}
    private static final class Bag extends Screen {}

    private FakeScreenHost host;
    private ScreenStack stack;
    // What the command is given: null while the scene loads
    private ScreenStack ofScene;
    private Commands commands;

    @BeforeEach
    void setUp() {
        host = new FakeScreenHost(TestInputs.Manager(TestInputs.Registry(MenuActions.BACK, MenuActions.PAUSE)));
        host.registry.declare(OPTIONS, Options.class, Options::new, "The options")
                .declare(Identifier.parse("game:bag"), Bag.class, () -> {
                    Bag bag = new Bag();
                    bag.setPausesGame(false).setHidesBelow(true);
                    return bag;
                }, "The bag")
                .declare(Identifier.parse("mod:bag"), Bag.class, () -> null, "The bag of the mod")
                .freeze();
        stack = ofScene = new ScreenStack(host);
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new ScreenGenCom(() -> ofScene, () -> host.registry, false),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    private void assertRefused(String line, String reason) {
        CommandResult result = commands.execute(line);
        assertFalse(result.isSuccess(), line);
        assertTrue(result.getMessage().contains(reason), result.getMessage());
    }

    @Test
    void aScreenIsOpenedByItsIdentifier() {
        Screen first = stack.open(OPTIONS);
        Screen second = stack.open(OPTIONS);
        stack.update();
        assertInstanceOf(Options.class, first);
        assertNotSame(first, second);
        assertEquals(OPTIONS, first.identifier());
        assertNull(new Options().identifier());
        assertThrows(IllegalArgumentException.class, () -> stack.open(Identifier.parse("game:unknown")));
        assertThrows(NullPointerException.class, () -> stack.open(Identifier.parse("mod:bag")));
    }

    @Test
    void theTextsOfAMenuAreRead() {
        MenuScreen menu = new MenuScreen();
        assertEquals("", menu.title());
        assertEquals("", menu.message());
        menu.setTitle("Pause").setMessage("Gamepad unplugged");
        assertEquals("Pause", menu.title());
        assertEquals("Gamepad unplugged", menu.message());
    }

    @Test
    void thePauseIsOneOfThem() {
        assertThrows(IllegalArgumentException.class, () -> stack.setPauseScreen(Identifier.parse("game:unknown")));
        stack.setPauseScreen(OPTIONS).setPausesOnFocusLost(true);
        stack.update();
        host.focused = false;
        stack.update();
        assertEquals(OPTIONS, stack.top().identifier());
    }

    @Test
    void namesAndDeclarations() {
        ScreenRegistry registry = host.registry;
        assertEquals("game:options", registry.match("Options").get(0).toString());
        assertEquals("The options", registry.require(OPTIONS).description());
        assertSame(Options.class, registry.require(OPTIONS).type());
        assertEquals(2, registry.match("bag").size());
        assertEquals(List.of("game:bag", "mod:bag", "options"), registry.completions());
        assertEquals(3, registry.entries().size());
        assertThrows(IllegalStateException.class,
                () -> registry.declare(Identifier.parse("game:late"), Bag.class, Bag::new, "Late"));
        ScreenRegistry open = new ScreenRegistry().declare(OPTIONS, Options.class, Options::new, "The options");
        assertThrows(IllegalArgumentException.class,
                () -> open.declare(OPTIONS, Options.class, Options::new, "Again"));
        assertThrows(IllegalArgumentException.class,
                () -> open.declare(Identifier.parse("game:a"), Bag.class, Bag::new, ""));
    }

    @Test
    void theCommandListsTheStackFromTheTop() {
        assertEquals("No screen is open", run("screen").getMessage());
        stack.open(new Options());
        run("screen open game:bag");
        stack.update();
        CommandResult result = run("screen");
        assertEquals("2 screens\ngame:bag, hides those below\nOptions, pauses the game", result.getMessage());
        JSONArray screens = result.getData().getJSONArray("screens");
        JSONObject bag = screens.getJSONObject(0);
        assertEquals("game:bag", bag.getString("id"));
        assertTrue(bag.getBoolean("launched"));
        assertFalse(bag.getBoolean("pausesGame"));
        assertTrue(screens.getJSONObject(1).isNull("id"));
    }

    @Test
    void theCommandOpensAndCloses() {
        assertRefused("screen close", "No screen is open");
        assertRefused("screen close all", "No screen is open");
        assertRefused("screen open unknown", "Unknown screen");
        assertRefused("screen open bag", "game:bag, mod:bag");
        assertRefused("screen open mod:bag", "Can't open mod:bag");

        run("screen open options");
        run("screen open options");
        run("screen open options");
        stack.update();
        run("screen close");
        stack.update();
        assertEquals(2, stack.screens().size());
        assertEquals("Closing 2 screens", run("screen close all").getMessage());
        stack.update();
        assertTrue(stack.isEmpty());

        ofScene = null;
        assertRefused("screen", "still loading");
        assertRefused("screen open options", "still loading");
    }
}
