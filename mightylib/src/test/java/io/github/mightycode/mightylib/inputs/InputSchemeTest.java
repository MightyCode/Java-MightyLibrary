package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisInput;
import io.github.mightycode.mightylib.inputs.inputType.AxisOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputOnScheme;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The schemes of the keyboard: declared by the plugins, unknown ones refused, bindings on a scheme read without player
class InputSchemeTest {
    private static final InputScheme LEFT = InputScheme.of("game:left");
    private static final InputScheme RIGHT = InputScheme.of("game:right");
    private static final InputAction FIRE = InputAction.of("game:fire");
    private static final InputAxis MOVE = InputAxis.of("game:move");

    private static IPlugin plugin(String namespace, Consumer<EngineRegistry> register) {
        return new IPlugin() {
            @Override
            public String namespace() { return namespace; }

            @Override
            public void register(EngineRegistry registry) { register.accept(registry); }
        };
    }

    private static InputRegistry collect(Consumer<EngineRegistry> register) {
        return EngineRegistry.Collect(plugin(Identifier.ENGINE_NAMESPACE, registry -> {}),
                List.of(plugin("game", register))).inputs();
    }

    @Test
    void aSchemeIsItsIdentifier() {
        assertEquals(LEFT, InputScheme.of(Identifier.of("game", "left")));
        assertEquals(LEFT.hashCode(), InputScheme.of("game:left").hashCode());
        assertNotEquals(LEFT, RIGHT);
        assertEquals("mightylib:keyboard_mouse", InputScheme.KEYBOARD_MOUSE.toString());
    }

    // That of the engine first, then in the order of the plugin, which is not the alphabetical one
    @Test
    void thePluginsDeclareTheirSchemes() {
        InputRegistry registry = collect(game -> game.inputs().scheme(RIGHT, 1).scheme(LEFT).action(FIRE));
        assertEquals(List.of(InputScheme.KEYBOARD_MOUSE, RIGHT, LEFT), registry.getSchemes());
        assertTrue(registry.isDeclared(LEFT));
        assertEquals(List.of(LEFT), registry.matchSchemes("LEFT"));

        InputPlayers players = new InputPlayers(registry, null);
        assertEquals(0, players.playerOf(InputScheme.KEYBOARD_MOUSE));
        assertEquals(1, players.playerOf(RIGHT));
        assertEquals(InputPlayers.NO_PLAYER, players.playerOf(LEFT));
    }

    // A scheme and an action are not looked for in the same place
    @Test
    void anIdentifierCanBeASchemeAndAnAction() {
        InputRegistry registry = collect(game -> game.inputs().scheme(LEFT, 0).action(InputAction.of("game:left")));
        assertTrue(registry.isDeclared(LEFT));
        assertNotNull(registry.findAction("game:left"));
    }

    @Test
    void theWrongDeclarationsAreRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> collect(game -> game.inputs().scheme(InputScheme.of("other:left"), 0)));
        assertThrows(IllegalArgumentException.class, () -> collect(game -> game.inputs().scheme(LEFT, -1)));
        assertThrows(IllegalStateException.class, () -> collect(game -> game.inputs().scheme(LEFT, 0).scheme(LEFT, 1)));
        assertThrows(IllegalArgumentException.class, () -> new InputRegistry().declareScheme(LEFT, -2));
        assertThrows(IllegalStateException.class, () -> new InputRegistry().freeze().declareScheme(LEFT, 0));
        assertThrows(IllegalStateException.class, () -> new InputPlayers(new InputRegistry(), null));
    }

    // Like an action: a clear error at the reading and at the assignment, not a silent "never pressed"
    @Test
    void anUndeclaredSchemeIsAnError() {
        InputManager inputs = TestInputs.Manager(TestInputs.Registry(FIRE, LEFT));
        inputs.init(new ActionInput[]{
                new ActionInput(FIRE, new InputOnScheme(RIGHT, new InputSimple(GLFW.GLFW_KEY_ENTER, EInputType.Keyboard)))});

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> inputs.getState(FIRE));
        assertTrue(error.getMessage().contains("game:right"), error.getMessage());
        assertThrows(IllegalStateException.class, () -> inputs.players().assign(RIGHT, 0));
        assertThrows(IllegalStateException.class, () -> inputs.players().unassign(RIGHT));
        assertThrows(IllegalStateException.class, () -> inputs.players().playerOf(RIGHT));
    }

    // Without player, the keys of every scheme are read, even of one that nobody has
    @Test
    void withoutPlayerEverySchemeIsRead() {
        InputManager inputs = TestInputs.KeyboardManager(null, TestInputs.Registry(FIRE, MOVE, LEFT));
        inputs.init(new ActionInput[]{
                new ActionInput(FIRE, new InputOnScheme(LEFT, new InputSimple(GLFW.GLFW_KEY_SPACE, EInputType.Keyboard)))
        }, new AxisInput[]{
                new AxisInput(MOVE, new AxisOnScheme(LEFT, new AxisButtons(
                        new InputSimple(GLFW.GLFW_KEY_A, EInputType.Keyboard),
                        new InputSimple(GLFW.GLFW_KEY_D, EInputType.Keyboard))).scale(3))
        });

        inputs.getKeyboardManager().simulateKey(GLFW.GLFW_KEY_SPACE, 1);
        inputs.getKeyboardManager().simulateKey(GLFW.GLFW_KEY_D, 1);
        inputs.updateInputs();
        assertTrue(inputs.inputPressed(FIRE));
        assertTrue(inputs.getState(FIRE));
        assertEquals(1, inputs.getValue(FIRE));
        assertEquals(3, inputs.getAxis(MOVE));

        inputs.updateInputs();
        assertTrue(inputs.inputReleased(FIRE));
        assertEquals(0, inputs.getAxis(MOVE));
    }
}
