package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// What is shown to the player for an action: by device, by model, by combination, and when it has to be made again. The
// keyboard of the test has no window, so the fixed names of the keys
class InputTextTest {
    private static final InputScheme LEFT = InputScheme.of("test_texts:left");
    private static final InputAction JUMP = InputAction.of("test_texts:jump");
    private static final InputAction MENU = InputAction.of("test_texts:menu");
    private static final InputAction PAD_ONLY = InputAction.of("test_texts:pad_only");
    private static final InputAction LEFT_ONLY = InputAction.of("test_texts:left_only");
    private static final InputAction FREE = InputAction.of("test_texts:free");
    private static final InputRegistry REGISTRY =
            TestInputs.Registry(LEFT, JUMP, MENU, PAD_ONLY, LEFT_ONLY, FREE);

    // An input written by a game, with or without a name
    private static final class Custom implements IAction {
        private final String text;

        private Custom(String text) {
            this.text = text;
        }

        @Override
        public boolean getState(IInputSource inputs) { return false; }

        @Override
        public boolean actionPressed(IInputSource inputs) { return false; }

        @Override
        public boolean actionReleased(IInputSource inputs) { return false; }

        @Override
        public String text(IInputNames names) { return text; }
    }

    // One that says nothing of its name
    private static final class Nameless implements IAction {
        @Override
        public boolean getState(IInputSource inputs) { return false; }

        @Override
        public boolean actionPressed(IInputSource inputs) { return false; }

        @Override
        public boolean actionReleased(IInputSource inputs) { return false; }
    }

    private GamepadManager gamepads;
    private InputManager inputs;

    @BeforeEach
    void setUp() {
        gamepads = TestInputs.Gamepads();
        inputs = TestInputs.KeyboardManager(gamepads, REGISTRY);
        inputs.init(new ActionInput[]{
                new ActionInput(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH), key(GLFW_KEY_UP),
                        stick(Gamepad.AXIS_LEFT_Y, InputGamepadAxis.NEGATIVE), on(LEFT, key(GLFW_KEY_W)))),
                new ActionInput(MENU, key(GLFW_KEY_TAB)),
                new ActionInput(PAD_ONLY, button(Gamepad.BUTTON_START)),
                new ActionInput(LEFT_ONLY, on(LEFT, key(GLFW_KEY_Q)))});
        tick();
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    private Gamepad gamepad(EGamepadType type) {
        Gamepad gamepad = gamepads.connectVirtual(type);
        tick();
        return gamepad;
    }

    private void use(Gamepad gamepad) {
        gamepad.simulateButton(Gamepad.BUTTON_NORTH, 1);
        tick();
    }

    private String textOf(IAction binding) {
        inputs.init(new ActionInput[]{new ActionInput(FREE, binding)});
        return inputs.text(FREE);
    }

    @Test
    void theFirstInputOfTheLastDeviceThenAllOfThem() {
        assertEquals("Space", inputs.text(JUMP));
        assertEquals(List.of("Space", "Up"), inputs.texts(JUMP));

        use(gamepad(EGamepadType.PS5));
        assertEquals("Cross", inputs.text(JUMP));
        assertEquals(List.of("Cross", "Left stick up"), inputs.texts(JUMP));
    }

    @Test
    void theModelOfTheGamepadNamesItsButtons() {
        Gamepad xbox = gamepad(EGamepadType.XBOX_ONE);
        Gamepad nintendo = gamepad(EGamepadType.SWITCH_PRO);
        use(xbox);
        assertEquals("A", inputs.text(JUMP));
        use(nintendo);
        assertEquals("B", inputs.text(JUMP));
        assertEquals("+", inputs.text(PAD_ONLY));

        // The one asked, whatever was used last
        assertEquals("A", inputs.text(JUMP, xbox));
        assertEquals("Menu", inputs.text(PAD_ONLY, xbox));
        assertEquals("Space", inputs.text(JUMP, InputScheme.KEYBOARD_MOUSE));
        assertEquals("W", inputs.text(JUMP, LEFT));
        assertEquals(List.of("A", "Left stick up"), inputs.texts(JUMP, xbox));
        assertEquals(List.of("Space", "Up"), inputs.texts(JUMP, InputScheme.KEYBOARD_MOUSE));
        assertEquals(List.of("W"), inputs.player(3).texts(JUMP, LEFT), "whoever has it");
        assertEquals(List.of(), inputs.texts(MENU, xbox));
        assertThrows(IllegalStateException.class, () -> inputs.texts(JUMP, InputScheme.of("test_texts:gone")));
    }

    // The command that lists the bindings names the buttons as the texts do, after a key too
    @Test
    void theNamesOfTheToolsAreThoseOfTheTexts() {
        Gamepad ps5 = gamepad(EGamepadType.PS5);
        Gamepad xbox = gamepad(EGamepadType.XBOX_ONE);
        use(ps5);
        use(xbox);
        inputs.getKeyboardManager().simulateKey(GLFW_KEY_SPACE, 1);
        tick();
        assertEquals("Menu", inputs.text(PAD_ONLY));
        assertEquals("Menu", inputs.names().button(Gamepad.BUTTON_START));
    }

    // Better the key than nothing: a menu with no button on the gamepad
    @Test
    void withoutInputOnTheLastDeviceThatOfAnotherOne() {
        use(gamepad(EGamepadType.PS5));
        assertEquals("Tab", inputs.text(MENU));
        assertEquals("Q", inputs.text(LEFT_ONLY));
        assertEquals(List.of(), inputs.texts(MENU), "those of the device only");

        assertEquals("", inputs.text(MENU, inputs.lastDevice()));
        assertEquals("", inputs.text(PAD_ONLY, InputScheme.KEYBOARD_MOUSE));
    }

    @Test
    void aGamepadButtonHasANameWithoutGamepad() {
        assertEquals("Start", inputs.text(PAD_ONLY));
        gamepad(EGamepadType.XBOX_ONE);
        assertEquals("Menu", inputs.text(PAD_ONLY));
    }

    // Each one has the names of their own devices
    @Test
    void aPlayerReadsTheirDevices() {
        inputs.players().assign(LEFT, 1);
        IPlayerInputs first = inputs.player(0);
        IPlayerInputs second = inputs.player(1);
        assertEquals("Space", first.text(JUMP));
        assertEquals("W", second.text(JUMP));
        assertEquals("", first.text(LEFT_ONLY), "a key of someone else");
        assertEquals("", second.text(MENU));

        Gamepad gamepad = gamepad(EGamepadType.PS5);
        gamepads.assignPlayer(gamepad, 1);
        use(gamepad);
        assertEquals("Cross", second.text(JUMP));
        assertEquals("Q", second.text(LEFT_ONLY));
        assertEquals("Space", first.text(JUMP));

        IPlayerInputs nobody = inputs.player(5);
        assertEquals(List.of(), nobody.texts(JUMP));
        assertEquals("", nobody.text(MENU));
    }

    // A key held with a gamepad button is of no group, but its key still belongs to a scheme
    @Test
    void aPlayerDoesNotReadTheMixedInputOfSomeoneElse() {
        inputs.players().assign(LEFT, 1);
        inputs.init(new ActionInput[]{
                new ActionInput(FREE, any(all(key(GLFW_KEY_ENTER), button(Gamepad.BUTTON_SOUTH)),
                        on(LEFT, all(key(GLFW_KEY_Q), button(Gamepad.BUTTON_SOUTH))))),
                new ActionInput(LEFT_ONLY, on(LEFT, new Custom("Shake"))),
                new ActionInput(MENU, new Custom("Shake"))});
        assertEquals("Enter + A", inputs.player(0).text(FREE));
        assertEquals("Q + A", inputs.player(1).text(FREE));
        assertEquals("", inputs.player(5).text(FREE));
        assertEquals("Enter + A", inputs.text(FREE));

        assertEquals("", inputs.player(0).text(LEFT_ONLY));
        assertEquals("Shake", inputs.player(1).text(LEFT_ONLY));
        assertEquals("Shake", inputs.player(1).text(MENU), "what it reads is not known");
    }

    // "No key" for some games: never pressed, so without name rather than an error
    @Test
    void aCodeNoDeviceHasHasNoName() {
        assertEquals("", textOf(key(0)));
        assertEquals(1, inputs.bindings(FREE).others().size(), "it has no text of Bindings.format either");
        assertEquals("", textOf(mouse(MouseManager.MOUSE_BUTTONS)));
        assertEquals("E", textOf(any(key(GLFW_KEY_UNKNOWN), key(GLFW_KEY_E))));
        assertEquals("", textOf(all(key(GLFW_KEY_E), key(0))));
    }

    @Test
    void inputsHeldTogetherAreNamedTogether() {
        assertEquals("Left Shift + Tab",
                textOf(all(any(key(GLFW_KEY_LEFT_SHIFT), key(GLFW_KEY_RIGHT_SHIFT)), key(GLFW_KEY_TAB))));
        assertEquals("Left Control + Left Alt + Left click",
                textOf(all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_LEFT_ALT), mouse(GLFW_MOUSE_BUTTON_LEFT))));
        // Of no device: the last resort
        assertEquals("A + Start", textOf(all(key(GLFW_KEY_A), button(Gamepad.BUTTON_START))));
        assertEquals("", textOf(all(key(GLFW_KEY_A), new Nameless())));
    }

    @Test
    void theButtonsOfTheMouseHaveAName() {
        assertEquals("Right click", textOf(mouse(GLFW_MOUSE_BUTTON_RIGHT)));
        assertEquals("Middle click", textOf(mouse(GLFW_MOUSE_BUTTON_MIDDLE)));
        assertEquals("Mouse 4", textOf(mouse(GLFW_MOUSE_BUTTON_4)));
    }

    @Test
    void anInputOfAGameTellsItsOwnName() {
        assertEquals("Shake", textOf(new Custom("Shake")));
        assertEquals("Shake", textOf(any(new Nameless(), new Custom("Shake"))));
        assertEquals("E", textOf(any(new Custom("Shake"), key(GLFW_KEY_E))));
        assertEquals("", textOf(new Nameless()));
        assertEquals("", textOf(new InputSimple(GLFW_KEY_A, EInputType.None)));
    }

    @Test
    void anActionNotBoundHasNoTextAnUnknownOneIsAnError() {
        assertEquals("", inputs.text(FREE));
        assertEquals("", inputs.text(FREE, LEFT));
        assertEquals(List.of(), inputs.texts(FREE));
        InputAction unknown = InputAction.of("test_texts:unknown");
        assertThrows(IllegalStateException.class, () -> inputs.text(unknown));
        assertThrows(IllegalStateException.class, () -> inputs.text(unknown, LEFT));
        assertThrows(IllegalStateException.class, () -> inputs.texts(unknown));
        assertThrows(IllegalStateException.class, () -> inputs.text(JUMP, InputScheme.of("test_texts:unknown")));
    }

    @Test
    void withoutWindowTheNamesAreTheFixedOnes() {
        InputManager headless = TestInputs.Manager(REGISTRY);
        headless.init(new ActionInput[]{new ActionInput(JUMP, key(GLFW_KEY_W)),
                new ActionInput(PAD_ONLY, button(Gamepad.BUTTON_LEFT_SHOULDER))});
        headless.updateInputs();
        assertEquals("W", headless.text(JUMP));
        assertEquals("Left bumper", headless.text(PAD_ONLY));
        assertEquals(InputScheme.KEYBOARD_MOUSE, headless.lastDevice());
    }

    @Test
    void theTextIsReadUnderAFocus() {
        inputs.focus().request(this);
        assertEquals("Space", inputs.text(JUMP));
    }

    // The game makes its texts again when the version changes, and only then
    @Test
    void theVersionChangesWithWhatTheTextsAreMadeOf() {
        IPlayerInputs first = inputs.player(0);
        int[] seen = {first.textsVersion()};
        Gamepad gamepad = gamepad(EGamepadType.PS5);
        assertChanged(first, seen, true, "a gamepad came");
        tick();
        assertChanged(first, seen, false, "nothing");

        use(gamepad);
        assertChanged(first, seen, true, "the gamepad is used");
        use(gamepad);
        assertChanged(first, seen, false, "used again");
        first.simulatePress(JUMP, 1);
        tick();
        assertChanged(first, seen, false, "a simulated action");
        inputs.getKeyboardManager().simulateKey(GLFW_KEY_SPACE, 1);
        tick();
        assertChanged(first, seen, true, "the keyboard is used");

        inputs.players().assign(LEFT, 0);
        assertChanged(first, seen, true, "another scheme");
        inputs.bindDefaults(true);
        assertChanged(first, seen, true, "other bindings");

        gamepads.disconnectVirtual(gamepad);
        tick();
        assertChanged(first, seen, true, "the gamepad left");
        assertSame(gamepad, gamepad(EGamepadType.SWITCH_PRO), "the slot of the first one");
        assertChanged(first, seen, true, "another model");
    }

    private static void assertChanged(IInputs inputs, int[] seen, boolean changed, String what) {
        int version = inputs.textsVersion();
        assertEquals(changed, version != seen[0], what);
        assertEquals(version, inputs.textsVersion(), "asked twice: " + what);
        seen[0] = version;
    }
}
