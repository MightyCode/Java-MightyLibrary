package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisSum;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.TestControls.plugin;
import static io.github.mightycode.mightylib.inputs.TestControls.texts;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.parse;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The rules of the inputs a player chooses, one by one, without window; then thousands of choices at random
@ExtendWith(BareEngineExtension.class)
class ControlsTest {
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction STRIKE = InputAction.of("game:strike");
    private static final InputAction MAP = InputAction.of("game:map");
    private static final InputAction HORN = InputAction.of("game:horn");
    private static final InputAction HELP = InputAction.of("game:help");
    private static final ActionSet ON_FOOT = ActionSet.of("game:on_foot");
    private static final ActionSet DRIVING = ActionSet.of("game:driving");

    // F1 is fixed, the map has no gamepad button, the horn shares nothing with the actions on foot
    private static final IPlugin GAME = plugin("game", inputs -> inputs
            .action(JUMP, any(key(GLFW_KEY_SPACE), key(GLFW_KEY_J), button(Gamepad.BUTTON_SOUTH)))
            .action(STRIKE, any(key(GLFW_KEY_F), button(Gamepad.BUTTON_WEST)))
            .action(MAP, key(GLFW_KEY_M))
            .action(HORN, any(key(GLFW_KEY_H), button(Gamepad.BUTTON_NORTH)))
            .action(HELP, key(GLFW_KEY_F1))
            .set(ON_FOOT, JUMP, STRIKE, MAP).set(DRIVING, HORN)
            .remappable(JUMP, "Jump").remappable(STRIKE, "Strike").remappable(MAP, "Map").remappable(HORN, "Horn"));

    @TempDir
    Path folder;

    private final ManualExecutor workers = new ManualExecutor();
    private Registrations registrations;
    private EngineOptions options;
    private Controls controls;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        start(GAME);
    }

    private void start(IPlugin... plugins) {
        registrations = TestControls.collect(plugins);
        options = TestControls.options(registrations, folder, workers);
        controls = new Controls(registrations.inputs(), options);
    }

    private void startWith(Consumer<InputsSection> settings) { start(GAME, plugin("mod", settings)); }

    private ControlChange choose(InputAction action, InputGroup group, int index, String entry) {
        return controls.choose(action, group, index, parse(entry));
    }

    private void assertKeys(InputAction action, String... entries) {
        assertEquals(List.of(entries), texts(controls.entries(action, KEYBOARD)), action.toString());
    }

    private void assertButtons(InputAction action, String... entries) {
        assertEquals(List.of(entries), texts(controls.entries(action, GAMEPADS)), action.toString());
    }

    private static void assertDone(ControlChange change, InputAction... others) {
        assertEquals(EControlStatus.DONE, change.status(), change.toString());
        assertTrue(change.isDone());
        assertOthers(change, others);
    }

    private static void assertOthers(ControlChange change, InputAction... others) {
        List<InputAction> actions = new ArrayList<>();
        for (ControlUse use : change.others())
            actions.add(use.action());
        // Null for an axis
        assertEquals(Arrays.asList(others), actions);
    }

    // Nothing changed, neither in the values nor in the file
    private void assertRefused(EControlStatus status, ControlChange change, InputAction... others) {
        assertEquals(status, change.status(), change.toString());
        assertFalse(change.isDone());
        assertOthers(change, others);
        for (InputAction action : controls.actions())
            assertTrue(controls.isDefault(action), action.toString());
    }

    // ---- What is read ----

    @Test
    void theActionsOpenToThePlayerAreListed() {
        assertEquals(List.of(JUMP, STRIKE, MAP, HORN), controls.actions());
        assertTrue(controls.isRemappable(JUMP));
        assertFalse(controls.isRemappable(HELP));
        assertEquals("Jump", controls.label(JUMP));
        assertEquals("Help", controls.label(HELP));
        assertEquals("Controls", controls.page(JUMP));
        assertEquals(ControlType.option(JUMP), controls.option(JUMP));
        assertEquals("Jump", controls.option(JUMP).label());

        // Gamepads even without default there; a fixed action is imposed as a whole
        assertEquals(List.of(KEYBOARD, GAMEPADS), controls.groups(MAP));
        assertTrue(controls.entries(MAP, GAMEPADS).isEmpty());
        assertTrue(controls.entries(HELP, KEYBOARD).isEmpty());
        assertEquals(List.of("key:F1"), texts(controls.imposed(HELP, KEYBOARD)));
        assertTrue(controls.imposed(JUMP, KEYBOARD).isEmpty());
        assertTrue(controls.isDefault(HELP));
    }

    @Test
    void theReadingsAreTheSameUntilAChange() {
        assertSame(controls.entries(JUMP, KEYBOARD), controls.entries(JUMP, KEYBOARD));
        assertSame(controls.conflicts(), controls.conflicts());
        assertSame(controls.bindings(JUMP), controls.bindings(JUMP));
        List<IAction> entries = controls.entries(JUMP, KEYBOARD);
        assertThrows(UnsupportedOperationException.class, () -> entries.remove(0));
    }

    @Test
    void aMistakeOfTheCodeIsAnError() {
        InputGroup other = InputGroup.of(InputScheme.of("game:left"));
        assertThrows(IllegalStateException.class, () -> controls.label(InputAction.of("game:unknown")));
        assertThrows(IllegalArgumentException.class, () -> controls.page(HELP));
        assertThrows(IllegalArgumentException.class, () -> choose(HELP, KEYBOARD, 0, "key:A"));
        assertThrows(IllegalArgumentException.class, () -> controls.reset(HELP));
        assertThrows(IllegalArgumentException.class, () -> controls.entries(JUMP, other));
        assertThrows(IllegalArgumentException.class, () -> choose(JUMP, other, 0, "key:A"));
        assertThrows(IllegalArgumentException.class, () -> choose(JUMP, KEYBOARD, 0, "button:SOUTH"));
        assertThrows(IllegalArgumentException.class,
                () -> controls.choose(JUMP, KEYBOARD, 0, any(key(GLFW_KEY_A), key(GLFW_KEY_B))));
        assertThrows(IndexOutOfBoundsException.class, () -> choose(JUMP, KEYBOARD, 3, "key:A"));
        assertThrows(IndexOutOfBoundsException.class, () -> choose(JUMP, KEYBOARD, -1, "key:A"));
        assertThrows(IndexOutOfBoundsException.class, () -> controls.remove(JUMP, KEYBOARD, 2));
    }

    // ---- A choice ----

    @Test
    void aFreeInputReplacesOneOrIsAdded() {
        assertDone(choose(JUMP, KEYBOARD, 0, "key:X"));
        assertKeys(JUMP, "key:X", "key:J");
        assertDone(choose(JUMP, KEYBOARD, 2, "key:LEFT_CONTROL+key:S"));
        assertKeys(JUMP, "key:X", "key:J", "key:LEFT_CONTROL+key:S");
        assertDone(choose(MAP, GAMEPADS, 0, "button:BACK"));
        assertButtons(MAP, "button:BACK");
        assertFalse(controls.isDefault(JUMP));
        assertTrue(controls.isDefault(JUMP, GAMEPADS));
        // Only the groups changed are kept
        assertEquals(List.of(KEYBOARD), List.copyOf(options.get(controls.option(JUMP)).groups()));
    }

    @Test
    void aCheckChangesNothing() {
        ControlChange change = controls.check(STRIKE, KEYBOARD, 0, key(GLFW_KEY_SPACE));
        assertDone(change, JUMP);
        assertEquals("key:F", texts(List.of(change.others().get(0).entry())).get(0));
        assertKeys(STRIKE, "key:F");
        assertKeys(JUMP, "key:SPACE", "key:J");
    }

    @Test
    void theOtherActionGetsTheInputLeftInTheSamePlace() {
        ControlChange change = choose(STRIKE, KEYBOARD, 0, "key:J");
        assertDone(change, JUMP);
        assertKeys(STRIKE, "key:J");
        assertKeys(JUMP, "key:SPACE", "key:F");
        assertEquals(KEYBOARD, change.others().get(0).group());
        assertTrue(controls.conflicts().isEmpty());

        // Back to exactly the defaults: nothing is kept
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:F"), JUMP);
        assertSame(ActionInputs.NONE, options.get(controls.option(STRIKE)));
        assertTrue(controls.isDefault(JUMP));
    }

    // Nothing to give in exchange: it loses the input, unless it is its last one there
    @Test
    void anEmptyPlaceTakesTheInputOfTheOther() {
        ControlChange change = choose(STRIKE, KEYBOARD, 1, "key:SPACE");
        assertDone(change, JUMP);
        assertNull(change.others().get(0).entry());
        assertKeys(STRIKE, "key:F", "key:SPACE");
        assertKeys(JUMP, "key:J");
        controls.resetAll();

        assertRefused(EControlStatus.ONLY_INPUT, choose(STRIKE, KEYBOARD, 1, "key:M"), MAP);
        // It keeps a button, but not for the player at the keyboard
        assertRefused(EControlStatus.ONLY_INPUT, choose(STRIKE, GAMEPADS, 1, "button:SOUTH"), JUMP);
    }

    // A group where the game gives nothing can be empty again
    @Test
    void anInputAddedByThePlayerCanBeLost() {
        assertDone(choose(MAP, GAMEPADS, 0, "button:BACK"));
        assertDone(choose(STRIKE, GAMEPADS, 1, "button:BACK"), MAP);
        assertButtons(MAP);
        assertDone(choose(MAP, GAMEPADS, 0, "button:DPAD_UP"));
        assertDone(controls.remove(MAP, GAMEPADS, 0));
        assertTrue(controls.isDefault(MAP));
    }

    @Test
    void anInputOfTheSameActionChangesPlace() {
        assertDone(choose(JUMP, KEYBOARD, 0, "key:J"));
        assertKeys(JUMP, "key:J", "key:SPACE");
        assertEquals(EControlStatus.UNCHANGED, choose(JUMP, KEYBOARD, 0, "key:J").status());
        assertEquals(EControlStatus.UNCHANGED, choose(JUMP, KEYBOARD, 2, "key:SPACE").status());
        assertKeys(JUMP, "key:J", "key:SPACE");
    }

    @Test
    void anActionKeepsAnInputInEachGroup() {
        assertDone(controls.remove(JUMP, KEYBOARD, 0));
        assertKeys(JUMP, "key:J");
        controls.resetAll();
        assertRefused(EControlStatus.ONLY_INPUT, controls.remove(MAP, KEYBOARD, 0));
        assertRefused(EControlStatus.ONLY_INPUT, controls.remove(JUMP, GAMEPADS, 0));
    }

    // ---- The actions that meet ----

    @Test
    void theActionsOfOtherSetsDoNotMeet() {
        assertDone(choose(HORN, KEYBOARD, 0, "key:SPACE"));
        assertKeys(JUMP, "key:SPACE", "key:J");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void anActionWithoutSetMeetsEveryone() {
        startWith(inputs -> inputs.remappable(HELP, "Help"));
        assertDone(choose(HELP, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertDone(choose(HELP, KEYBOARD, 0, "key:H"), HORN);
        assertKeys(HORN, "key:SPACE");
        assertKeys(JUMP, "key:F1", "key:J");
    }

    // Enter validates the menus and jumps, Escape pauses at any time
    @Test
    void theMenusOnlyMeetWhatIsPutInThem() {
        startWith(inputs -> inputs.remappable(HELP, "Help").set(ActionSet.MENUS, MAP));
        assertDone(choose(JUMP, KEYBOARD, 0, "key:ENTER"));
        assertDone(choose(HELP, KEYBOARD, 0, "key:TAB"));
        assertEquals(EControlStatus.FIXED, choose(MAP, KEYBOARD, 0, "key:PAGE_UP").status());
        ControlChange pause = choose(JUMP, KEYBOARD, 0, "key:ESCAPE");
        assertEquals(EControlStatus.FIXED, pause.status());
        assertOthers(pause, MenuActions.PAUSE);
        assertEquals(EControlStatus.FIXED, choose(HORN, GAMEPADS, 0, "button:START").status());
    }

    // The player opens the pause menu with another key; the menus have Escape too, as in the defaults
    @Test
    void anActionOfTheEngineIsOpened() {
        startWith(inputs -> inputs.remappable(MenuActions.PAUSE, "Pause"));
        assertDone(choose(MenuActions.PAUSE, KEYBOARD, 0, "key:P"));
        assertDone(choose(MenuActions.PAUSE, KEYBOARD, 0, "key:ESCAPE"));
        assertTrue(controls.isDefault(MenuActions.PAUSE));
        // It meets the menus
        assertEquals(EControlStatus.FIXED, choose(MenuActions.PAUSE, KEYBOARD, 0, "key:ENTER").status());
        assertDone(choose(MenuActions.PAUSE, KEYBOARD, 0, "key:M"), MAP);
        assertKeys(MAP, "key:ESCAPE");
    }

    @Test
    void whatIsSharedByDefaultStaysAllowed() {
        startWith(inputs -> inputs.replace(MAP, any(key(GLFW_KEY_M), key(GLFW_KEY_SPACE))));
        assertTrue(controls.conflicts().isEmpty());
        assertDone(choose(JUMP, KEYBOARD, 0, "key:X"));
        assertKeys(MAP, "key:M", "key:SPACE");
        assertDone(choose(JUMP, KEYBOARD, 0, "key:SPACE"));
        assertKeys(MAP, "key:M", "key:SPACE");
        assertTrue(controls.isDefault(JUMP));
        assertDone(choose(JUMP, KEYBOARD, 0, "key:X"));
        assertDone(controls.reset(JUMP));
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void anAxisKeepsItsInputs() {
        startWith(inputs -> inputs.axis(InputAxis.of("mod:look"), new AxisSum(new AxisGamepad(Gamepad.AXIS_RIGHT_X),
                        new AxisButtons(key(GLFW_KEY_Q), key(GLFW_KEY_E))))
                // It follows the actions
                .axis(InputAxis.of("mod:move"), new AxisButtons(STRIKE, HORN)));
        for (String stick : List.of("axis:RIGHT_X:POSITIVE", "axis:RIGHT_X:NEGATIVE")) {
            ControlChange change = choose(JUMP, GAMEPADS, 0, stick);
            assertRefused(EControlStatus.FIXED, change, (InputAction) null);
            assertEquals("mod:look", change.others().get(0).axis().toString());
            assertEquals("Look", change.others().get(0).name());
        }
        assertEquals(EControlStatus.FIXED, choose(JUMP, KEYBOARD, 0, "key:E").status());
        assertDone(choose(JUMP, GAMEPADS, 0, "axis:RIGHT_Y:POSITIVE"));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
    }

    @Test
    void theSetsOfAnAxisCount() {
        start(GAME, plugin("mod", inputs -> inputs.axis(InputAxis.of("mod:wheel"), new AxisGamepad(Gamepad.AXIS_LEFT_X))
                .set(DRIVING, InputAxis.of("mod:wheel"))));
        assertDone(choose(JUMP, GAMEPADS, 0, "axis:LEFT_X:POSITIVE"));
        assertEquals(EControlStatus.FIXED, choose(HORN, GAMEPADS, 0, "axis:LEFT_X:POSITIVE").status());
    }

    // ---- The rules ----

    @Test
    void aSharedInputIsThatOfBoth() {
        startWith(inputs -> inputs.onConflict(EConflictRule.SHARE, MAP));
        ControlChange change = choose(STRIKE, KEYBOARD, 0, "key:M");
        assertDone(change, MAP);
        assertEquals(List.of("key:M"), texts(List.of(change.others().get(0).entry())));
        assertKeys(STRIKE, "key:M");
        assertKeys(MAP, "key:M");
        assertTrue(controls.conflicts().isEmpty());
        // The rule is that of the action that has the input: the strike swaps
        assertDone(choose(MAP, KEYBOARD, 0, "key:X"));
        assertDone(choose(MAP, KEYBOARD, 0, "key:M"), STRIKE);
        assertKeys(STRIKE, "key:X");
    }

    @Test
    void aRefusedInputStays() {
        startWith(inputs -> inputs.onConflict(EConflictRule.REFUSE).onConflict(EConflictRule.SWAP, JUMP));
        assertRefused(EControlStatus.REFUSED, choose(STRIKE, KEYBOARD, 0, "key:M"), MAP);
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
    }

    // The rule of all of them is not for what the player cannot change
    @Test
    void aFixedActionSharesOnlyWhenItIsNamed() {
        startWith(inputs -> inputs.onConflict(EConflictRule.SHARE));
        assertRefused(EControlStatus.FIXED, choose(STRIKE, KEYBOARD, 0, "key:F1"), HELP);
        startWith(inputs -> inputs.onConflict(EConflictRule.SHARE, HELP));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:F1"), HELP);
        // The tools of the engine, for a player without console
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:F5"), EngineActions.RELOAD_TEXTURE);
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:F2"), EngineActions.DETACH_CONSOLE);
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void oneRefusalAmongSeveralRefusesAll() {
        Consumer<InputsSection> shared = inputs -> inputs.replace(MAP, any(key(GLFW_KEY_M), key(GLFW_KEY_SPACE)));
        startWith(shared.andThen(inputs -> inputs.onConflict(EConflictRule.REFUSE, MAP)));
        assertRefused(EControlStatus.REFUSED, choose(STRIKE, KEYBOARD, 0, "key:SPACE"), MAP);

        startWith(shared.andThen(inputs -> inputs.onConflict(EConflictRule.SHARE, MAP)));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP, MAP);
        assertKeys(JUMP, "key:F", "key:J");
        assertKeys(MAP, "key:M", "key:SPACE");

        // Both would get F
        controls.resetAll();
        startWith(shared);
        assertRefused(EControlStatus.NO_SWAP, choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
    }

    // No cascade: the input given back does not go to a third action
    @Test
    void anImpossibleExchangeIsRefused() {
        startWith(inputs -> inputs.forbid(JUMP, key(GLFW_KEY_F)));
        assertRefused(EControlStatus.NO_SWAP, choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);

        // The horn has its key too: free for the map, not for the driver
        startWith(inputs -> inputs.set(DRIVING, JUMP).replace(HORN, any(key(GLFW_KEY_H), key(GLFW_KEY_F))));
        assertRefused(EControlStatus.NO_SWAP, choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:M"), MAP);
    }

    // ---- Forbidden and imposed ----

    @Test
    void aForbiddenInputIsNotChosen() {
        startWith(inputs -> inputs.forbid(key(GLFW_KEY_F12)).forbid(JUMP, key(GLFW_KEY_B))
                .forbid(STRIKE, key(GLFW_KEY_F)));
        assertRefused(EControlStatus.FORBIDDEN, choose(JUMP, KEYBOARD, 0, "key:F12"));
        assertRefused(EControlStatus.FORBIDDEN, choose(JUMP, KEYBOARD, 0, "key:LEFT_CONTROL+key:F12"));
        assertRefused(EControlStatus.FORBIDDEN, choose(JUMP, KEYBOARD, 0, "key:B"));
        assertRefused(EControlStatus.FORBIDDEN, choose(JUMP, GAMEPADS, 0, "button:GUIDE"));
        assertRefused(EControlStatus.FORBIDDEN, choose(JUMP, KEYBOARD, 0, "key:LEFT_SUPER"));

        // A default of the action is allowed to it
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:B"));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:F"));
        assertTrue(controls.isDefault(STRIKE));
    }

    @Test
    void anImposedInputNeverChanges() {
        startWith(inputs -> inputs.impose(JUMP, key(GLFW_KEY_SPACE)));
        assertKeys(JUMP, "key:J");
        assertEquals(List.of("key:SPACE"), texts(controls.imposed(JUMP, KEYBOARD)));
        assertRefused(EControlStatus.FIXED, choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertRefused(EControlStatus.UNCHANGED, choose(JUMP, KEYBOARD, 0, "key:SPACE"));
        assertEquals("key:SPACE", texts(controls.bindings(JUMP).entries(KEYBOARD)).get(0));

        // The choice of the player is named first
        assertDone(choose(JUMP, KEYBOARD, 0, "key:X"));
        assertEquals(List.of("key:X", "key:SPACE"), texts(controls.bindings(JUMP).entries(KEYBOARD)));
        // It counts in the minimum
        assertDone(controls.remove(JUMP, KEYBOARD, 0));
        assertKeys(JUMP);
        assertEquals(List.of("key:SPACE"), texts(controls.bindings(JUMP).entries(KEYBOARD)));
        assertTrue(options.get(controls.option(JUMP)).isChanged(KEYBOARD));
        assertDone(choose(JUMP, KEYBOARD, 0, "key:J"));
        assertTrue(controls.isDefault(JUMP));
        assertDone(choose(STRIKE, KEYBOARD, 1, "key:J"), JUMP);
    }

    @Test
    void anImposedInputIsSharedWhenItsActionIs() {
        startWith(inputs -> inputs.impose(JUMP, key(GLFW_KEY_SPACE)).onConflict(EConflictRule.SHARE, JUMP));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertTrue(controls.conflicts().isEmpty());
    }

    // ---- The axes used as buttons ----

    @Test
    void theThresholdIsThatOfTheAction() {
        startWith(inputs -> inputs.replace(STRIKE, any(key(GLFW_KEY_F),
                new InputGamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, InputGamepadAxis.POSITIVE, 0.35f))));
        assertDone(choose(STRIKE, GAMEPADS, 0, "axis:LEFT_TRIGGER:POSITIVE:0.9"));
        assertButtons(STRIKE, "axis:LEFT_TRIGGER:POSITIVE:0.35");
        assertDone(choose(JUMP, GAMEPADS, 0, "axis:RIGHT_TRIGGER:POSITIVE"));
        assertButtons(JUMP, "axis:RIGHT_TRIGGER:POSITIVE");
        // Received in exchange too
        assertDone(choose(JUMP, GAMEPADS, 0, "axis:LEFT_TRIGGER:POSITIVE"), STRIKE);
        assertButtons(STRIKE, "axis:RIGHT_TRIGGER:POSITIVE:0.35");
        assertTrue(controls.isDefault(STRIKE));
        assertEquals(EControlStatus.UNCHANGED,
                choose(JUMP, GAMEPADS, 0, "axis:LEFT_TRIGGER:POSITIVE:0.2").status());
    }

    // ---- The defaults given back ----

    @Test
    void aResetFollowsTheRulesOfAChoice() {
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertDone(controls.reset(STRIKE), JUMP);
        assertTrue(controls.isDefault(STRIKE));
        assertTrue(controls.isDefault(JUMP));
        assertEquals(EControlStatus.UNCHANGED, controls.reset(STRIKE).status());

        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
        assertDone(choose(JUMP, KEYBOARD, 2, "key:F"));
        assertDone(choose(JUMP, GAMEPADS, 0, "button:EAST"));
        ControlChange change = controls.reset(STRIKE, KEYBOARD);
        assertDone(change, JUMP);
        assertKeys(JUMP, "key:SPACE", "key:J", "key:X");
        assertDone(controls.reset(JUMP, KEYBOARD));
        assertButtons(JUMP, "button:EAST");
        assertDone(controls.reset(JUMP));
        assertTrue(controls.isDefault(JUMP));
    }

    @Test
    void aResetCanBeRefused() {
        startWith(inputs -> inputs.onConflict(EConflictRule.REFUSE, MAP));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
        assertDone(choose(MAP, KEYBOARD, 0, "key:F"));
        ControlChange change = controls.reset(STRIKE);
        assertEquals(EControlStatus.REFUSED, change.status());
        assertKeys(STRIKE, "key:X");
        assertDone(controls.resetAll());
        assertKeys(STRIKE, "key:F");
        assertKeys(MAP, "key:M");
        assertEquals(EControlStatus.UNCHANGED, controls.resetAll().status());
    }

    // ---- The defaults of several actions ----

    private static List<IAction> keys(int... keys) {
        List<IAction> entries = new ArrayList<>();
        for (int key : keys)
            entries.add(key(key));
        return entries;
    }

    private void setKeys(InputAction action, int... keys) {
        options.set(controls.option(action), ActionInputs.NONE.with(KEYBOARD, keys(keys)));
    }

    @Test
    void severalActionsExchangeTheirDefaultsBack() {
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        ControlChange change = controls.reset(List.of(STRIKE, JUMP));
        assertDone(change);
        assertMessage("These actions have their default inputs again", change);
        assertTrue(controls.isDefault(STRIKE) && controls.isDefault(JUMP));
        change = controls.reset(List.of(STRIKE, JUMP));
        assertEquals(EControlStatus.UNCHANGED, change.status());
        assertMessage("These actions already have their default inputs", change);
        assertEquals(EControlStatus.UNCHANGED, controls.reset(List.of()).status());
        assertThrows(IllegalArgumentException.class, () -> controls.reset(List.of(JUMP, HELP)));
    }

    // Each has the default of the next one, and lets none go by its rule
    @Test
    void aCycleOfRefusalsIsGivenBack() {
        startWith(inputs -> inputs.replace(JUMP, key(GLFW_KEY_SPACE)).onConflict(EConflictRule.REFUSE));
        setKeys(JUMP, GLFW_KEY_F);
        setKeys(STRIKE, GLFW_KEY_M);
        setKeys(MAP, GLFW_KEY_SPACE);
        assertEquals(EControlStatus.REFUSED, controls.reset(JUMP).status());
        assertDone(controls.reset(List.of(JUMP, STRIKE, MAP)));
        for (InputAction action : controls.actions())
            assertTrue(controls.isDefault(action), action.toString());
    }

    // One by one, each would take the last input of the other
    @Test
    void actionsThatLeaveNothingToEachOtherAreGivenBack() {
        startWith(inputs -> inputs.replace(JUMP, any(key(GLFW_KEY_A), key(GLFW_KEY_B)))
                .replace(STRIKE, any(key(GLFW_KEY_C), key(GLFW_KEY_D))));
        setKeys(JUMP, GLFW_KEY_D);
        setKeys(STRIKE, GLFW_KEY_B);
        assertEquals(EControlStatus.ONLY_INPUT, controls.reset(JUMP).status());
        assertEquals(EControlStatus.ONLY_INPUT, controls.reset(STRIKE).status());
        assertDone(controls.reset(List.of(JUMP, STRIKE)));
        assertTrue(controls.isDefault(JUMP) && controls.isDefault(STRIKE));
    }

    // The map has the default of the strike, and gets what is left once both are back
    @Test
    void anActionApartFollowsTheExchanges() {
        startWith(inputs -> inputs.replace(JUMP, key(GLFW_KEY_SPACE)));
        setKeys(JUMP, GLFW_KEY_X);
        setKeys(STRIKE, GLFW_KEY_SPACE);
        setKeys(MAP, GLFW_KEY_F);
        ControlChange change = controls.reset(List.of(STRIKE, JUMP));
        assertDone(change, MAP);
        assertMessage("F was Map, which now has X", change);
        assertKeys(MAP, "key:X");
        assertTrue(controls.isDefault(JUMP) && controls.isDefault(STRIKE));
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void anActionApartThatRefusesKeepsItsInput() {
        startWith(inputs -> inputs.onConflict(EConflictRule.REFUSE, MAP));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
        assertDone(choose(STRIKE, GAMEPADS, 0, "button:EAST"));
        assertDone(choose(MAP, KEYBOARD, 0, "key:F"));
        assertDone(choose(JUMP, KEYBOARD, 0, "key:Y"));
        ControlChange change = controls.reset(List.of(STRIKE, JUMP));
        assertDone(change, MAP);
        assertMessage("F is already Map", change);
        assertTrue(controls.isDefault(JUMP));
        assertKeys(STRIKE, "key:X");
        assertButtons(STRIKE, "button:WEST");

        change = controls.reset(List.of(STRIKE, JUMP));
        assertEquals(EControlStatus.REFUSED, change.status());
        assertOthers(change, MAP);
        assertMessage("F is already Map", change);
    }

    @Test
    void anActionApartThatSharesKeepsItsInput() {
        startWith(inputs -> inputs.onConflict(EConflictRule.SHARE, MAP));
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
        assertDone(choose(MAP, KEYBOARD, 0, "key:F"));
        ControlChange change = controls.reset(List.of(STRIKE, JUMP));
        assertDone(change, MAP);
        assertMessage("F is also Map", change);
        assertTrue(controls.isDefault(STRIKE));
        assertKeys(MAP, "key:F");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void theDefaultsOfSeveralActionsAreWrittenOnce() {
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:SPACE"), JUMP);
        int version = options.version();
        int[] versions = new int[1];
        options.set(controls.option(HORN), ActionInputs.NONE.with(KEYBOARD, keys(GLFW_KEY_Z)));
        versions[0] = options.version() - version;
        controls.reset(controls.actions());
        // As for three values set together
        assertEquals(version + versions[0] + 3 * versions[0], options.version());
        assertMessage("Every action already has its default inputs", controls.reset(controls.actions()));
    }

    @Test
    void theNumberOfSlotsIsThatOfTheLastPlugin() {
        assertEquals(2, controls.slots());
        start(GAME, plugin("mod", inputs -> inputs.slots(3)), plugin("other", inputs -> inputs.slots(1)));
        assertEquals(1, controls.slots());
        assertDone(choose(JUMP, KEYBOARD, 2, "key:X"));
        assertThrows(IllegalArgumentException.class, () -> startWith(inputs -> inputs.slots(0)));
    }

    // ---- Two halves of a keyboard ----

    private static final InputScheme LEFT = InputScheme.of("duel:left");
    private static final InputScheme RIGHT = InputScheme.of("duel:right");
    private static final InputGroup LEFT_GROUP = InputGroup.of(LEFT);
    private static final InputGroup RIGHT_GROUP = InputGroup.of(RIGHT);
    private static final InputAction FIRE = InputAction.of("duel:fire");
    private static final InputAction TURBO = InputAction.of("duel:turbo");
    private static final InputAction START = InputAction.of("duel:start");

    private static final IPlugin DUEL = plugin("duel", inputs -> inputs
            .scheme(LEFT, 0, "Left side").scheme(RIGHT, 1, "Right side")
            .action(FIRE, any(on(LEFT, key(GLFW_KEY_SPACE)), on(RIGHT, key(GLFW_KEY_ENTER))))
            .action(TURBO, any(on(LEFT, key(GLFW_KEY_Q)), on(RIGHT, key(GLFW_KEY_M))))
            .action(START, any(on(LEFT, key(GLFW_KEY_T)), on(RIGHT, key(GLFW_KEY_T))))
            .remappable(FIRE, "Fire").remappable(TURBO, "Turbo").remappable(START, "Start")
            .set(ActionSet.of("duel:duel"), FIRE, TURBO, START));

    private void assertHalves(InputAction action, String left, String right) {
        assertEquals(List.of(left), texts(controls.entries(action, LEFT_GROUP)));
        assertEquals(List.of(right), texts(controls.entries(action, RIGHT_GROUP)));
    }

    // One keyboard: a key taken from the other player leaves them the former one
    @Test
    void theSchemesAreComparedTogether() {
        start(DUEL);
        assertEquals("Left side", controls.groups(FIRE).get(0).label());
        assertDone(choose(TURBO, LEFT_GROUP, 0, "key:ENTER"), FIRE);
        assertHalves(TURBO, "key:ENTER", "key:M");
        assertHalves(FIRE, "key:SPACE", "key:Q");
        controls.resetAll();

        ControlChange change = choose(FIRE, LEFT_GROUP, 0, "key:ENTER");
        assertDone(change, FIRE);
        assertHalves(FIRE, "key:ENTER", "key:SPACE");
        assertEquals(RIGHT_GROUP, change.others().get(0).group());
        assertEquals("Right side", change.others().get(0).group().label());
        assertDone(controls.reset(FIRE, LEFT_GROUP), FIRE);
        assertTrue(controls.isDefault(FIRE));
        assertDone(choose(FIRE, LEFT_GROUP, 0, "key:ENTER"), FIRE);
        assertDone(controls.reset(FIRE));
        assertTrue(controls.isDefault(FIRE));

        assertRefused(EControlStatus.ONLY_INPUT, choose(FIRE, LEFT_GROUP, 1, "key:ENTER"), FIRE);
    }

    // The two halves start with the same key
    @Test
    void theHalvesShareTheirDefaults() {
        start(DUEL);
        assertDone(choose(START, LEFT_GROUP, 0, "key:X"));
        assertHalves(START, "key:X", "key:T");
        assertDone(choose(START, LEFT_GROUP, 0, "key:T"));
        assertTrue(controls.isDefault(START));
        assertTrue(controls.conflicts().isEmpty());
        // The other half still has it
        assertRefused(EControlStatus.NO_SWAP, choose(START, LEFT_GROUP, 0, "key:Q"), TURBO);
    }

    // Both halves ask for the key at once: it is taken once
    @Test
    void bothHalvesTakeBackTheSameKey() {
        start(DUEL);
        assertDone(choose(START, LEFT_GROUP, 0, "key:X"));
        assertDone(choose(START, RIGHT_GROUP, 0, "key:Y"));
        assertDone(choose(TURBO, LEFT_GROUP, 0, "key:T"));
        assertDone(controls.reset(START), TURBO);
        assertTrue(controls.isDefault(START));
        assertHalves(TURBO, "key:X", "key:M");
    }

    // The key imposed to a player is not one for the other
    // Enter only goes back from a half to the other: the turbo gets K, that the action really leaves
    @Test
    void aResetOfBothHalvesGivesWhatTheyLeave() {
        start(DUEL);
        assertDone(choose(FIRE, LEFT_GROUP, 0, "key:ENTER"), FIRE);
        assertDone(choose(FIRE, RIGHT_GROUP, 0, "key:K"));
        assertDone(choose(TURBO, LEFT_GROUP, 0, "key:SPACE"));
        assertHalves(FIRE, "key:ENTER", "key:K");
        assertDone(controls.reset(FIRE), TURBO);
        assertTrue(controls.isDefault(FIRE));
        assertHalves(TURBO, "key:K", "key:M");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void anInputImposedToTheOtherHalfIsFixed() {
        start(DUEL, plugin("mod", inputs -> inputs.impose(FIRE, on(RIGHT, key(GLFW_KEY_ENTER)))));
        assertRefused(EControlStatus.FIXED, choose(FIRE, LEFT_GROUP, 0, "key:ENTER"), FIRE);
        assertRefused(EControlStatus.UNCHANGED, choose(FIRE, RIGHT_GROUP, 0, "key:ENTER"));
    }

    // ---- Without rule ----

    @Test
    void aValueSetByTheCodeIsAppliedAndReported() {
        options.set(controls.option(STRIKE), ActionInputs.NONE.with(KEYBOARD, List.of(key(GLFW_KEY_SPACE))));
        assertKeys(STRIKE, "key:SPACE");
        List<ControlConflict> conflicts = controls.conflicts();
        assertEquals(1, conflicts.size());
        assertEquals("key:SPACE", texts(List.of(conflicts.get(0).entry())).get(0));
        assertEquals(List.of("Jump", "Strike"),
                List.of(conflicts.get(0).uses().get(0).name(), conflicts.get(0).uses().get(1).name()));
        options.reset(controls.option(STRIKE));
        assertTrue(controls.conflicts().isEmpty());
    }

    // The scheme of a mod that is gone stays in the value
    @Test
    void aGroupThatIsNotOfTheActionIsKept() {
        InputGroup gone = InputGroup.of(InputScheme.of("gone:left"));
        options.set(controls.option(STRIKE), ActionInputs.NONE.with(gone, List.of(key(GLFW_KEY_SPACE))));
        assertTrue(controls.isDefault(STRIKE));
        assertTrue(controls.conflicts().isEmpty());
        assertDone(choose(STRIKE, KEYBOARD, 0, "key:X"));
        assertDone(controls.reset(STRIKE));
        assertEquals(List.of(gone), List.copyOf(options.get(controls.option(STRIKE)).groups()));
    }

    // ---- The messages ----

    private static final IInputNames NAMES = new IInputNames() {
        @Override
        public String key(int key) { return KeyboardManager.keyName(key); }

        @Override
        public String mouseButton(int button) { return ""; }

        @Override
        public String button(int button) { return Gamepad.buttonName(button); }

        @Override
        public String axis(int axis, int direction) { return "Stick"; }
    };

    private void assertMessage(String message, ControlChange change) {
        assertEquals(message, change.message(NAMES));
    }

    @Test
    void theMessageTellsWhatHappened() {
        startWith(inputs -> inputs.onConflict(EConflictRule.SHARE, MAP).onConflict(EConflictRule.REFUSE, HORN)
                .set(DRIVING, STRIKE).forbid(key(GLFW_KEY_F12)).forbid(JUMP, key(GLFW_KEY_X)));
        assertMessage("Strike now has T", choose(STRIKE, KEYBOARD, 0, "key:T"));
        assertMessage("Strike already has T", choose(STRIKE, KEYBOARD, 0, "key:T"));
        assertMessage("SPACE was Jump, which now has T", choose(STRIKE, KEYBOARD, 0, "key:SPACE"));
        assertMessage("M is also Map", choose(JUMP, KEYBOARD, 0, "key:M"));
        assertMessage("J was Jump, which no longer has it", choose(STRIKE, KEYBOARD, 1, "key:J"));
        assertMessage("Strike no longer has J", controls.remove(STRIKE, KEYBOARD, 1));
        assertMessage("SPACE is the only input of Strike", controls.remove(STRIKE, KEYBOARD, 0));
        assertMessage("Strike has its default inputs again", controls.reset(STRIKE));
        assertMessage("Strike already has its default inputs", controls.reset(STRIKE));
        assertMessage("F12 can't be chosen for Strike", choose(STRIKE, KEYBOARD, 0, "key:F12"));
        assertMessage("F1 is always Help", choose(STRIKE, KEYBOARD, 0, "key:F1"));
        assertMessage("H is already Horn", choose(STRIKE, KEYBOARD, 0, "key:H"));
        assertMessage("SOUTH is the only input of Jump", choose(STRIKE, GAMEPADS, 1, "button:SOUTH"));
        controls.resetAll();
        choose(STRIKE, KEYBOARD, 0, "key:X");
        assertMessage("SPACE is Jump, which can't have X", choose(STRIKE, KEYBOARD, 0, "key:SPACE"));
        assertMessage("Every action has its default inputs again", controls.resetAll());

        // An input without label is written as in a file
        assertMessage("Strike now has mouse:LEFT", choose(STRIKE, KEYBOARD, 0, "mouse:LEFT"));
        // Two halves of one action
        start(DUEL);
        assertMessage("ENTER was Fire (Right side), which now has SPACE", choose(FIRE, LEFT_GROUP, 0, "key:ENTER"));
    }

    // ---- Thousands of choices ----

    private static final List<String> KEYS = List.of("key:SPACE", "key:J", "key:F", "key:M", "key:H", "key:F1", "key:X",
            "key:Y", "key:LEFT_CONTROL+key:J", "key:ESCAPE", "key:ENTER", "key:F12", "key:Q", "key:T");
    private static final List<String> BUTTONS = List.of("button:SOUTH", "button:WEST", "button:NORTH", "button:START",
            "button:GUIDE", "axis:RIGHT_X:POSITIVE", "axis:LEFT_TRIGGER:POSITIVE", "button:EAST");

    // Whatever the player does, no action loses its last input or an imposed one, and no conflict appears
    @Test
    void noChoiceBreaksTheRules() {
        Random random = new Random(20261228);
        IPlugin both = plugin("mod", inputs -> inputs
                .action(InputAction.of("mod:free"), any(key(GLFW_KEY_Y), key(GLFW_KEY_X)))
                .remappable(InputAction.of("mod:free"), "Free")
                .axis(InputAxis.of("mod:look"), new AxisGamepad(Gamepad.AXIS_RIGHT_X))
                .impose(JUMP, key(GLFW_KEY_SPACE)).set(DRIVING, STRIKE)
                .onConflict(EConflictRule.SHARE, MAP).onConflict(EConflictRule.REFUSE, HORN)
                .forbid(key(GLFW_KEY_F12)));
        start(GAME, DUEL, both);
        int done = 0;
        for (int i = 0; i < 5000; ++i) {
            InputAction action = controls.actions().get(random.nextInt(controls.actions().size()));
            List<InputGroup> groups = controls.groups(action);
            InputGroup group = groups.get(random.nextInt(groups.size()));
            List<IAction> before = controls.entries(action, group);
            ControlChange change;
            int kind = random.nextInt(10);
            if (kind == 0)
                change = controls.reset(action);
            else if (kind == 1)
                change = controls.reset(action, group);
            else if (kind == 2 && !before.isEmpty())
                change = controls.remove(action, group, random.nextInt(before.size()));
            else {
                List<String> inputs = group.equals(GAMEPADS) ? BUTTONS : KEYS;
                change = choose(action, group, random.nextInt(before.size() + 1),
                        inputs.get(random.nextInt(inputs.size())));
            }
            if (change.isDone())
                ++done;
            else
                assertSame(before, controls.entries(action, group));
            assertRules(i + ": " + action + " " + change);
        }
        assertTrue(done > 1000, "only " + done + " choices done");
        assertFalse(controls.actions().stream().allMatch(controls::isDefault));
    }

    // Whatever the choices: all together as without rule, some of them without breaking any
    @Test
    void noResetOfSeveralActionsBreaksTheRules() {
        Random random = new Random(20261228);
        InputAction free = InputAction.of("mod:free");
        start(GAME, DUEL, plugin("mod", inputs -> inputs
                .action(free, any(key(GLFW_KEY_Y), key(GLFW_KEY_X))).remappable(free, "Free")
                .impose(JUMP, key(GLFW_KEY_SPACE)).set(DRIVING, STRIKE)
                .onConflict(EConflictRule.SHARE, MAP).onConflict(EConflictRule.REFUSE, HORN, free)
                .forbid(key(GLFW_KEY_F12))));
        int partial = 0;
        for (int round = 0; round < 400; ++round) {
            for (int i = 0; i < 25; ++i) {
                InputAction action = controls.actions().get(random.nextInt(controls.actions().size()));
                List<InputGroup> groups = controls.groups(action);
                InputGroup group = groups.get(random.nextInt(groups.size()));
                List<String> inputs = group.equals(GAMEPADS) ? BUTTONS : KEYS;
                choose(action, group, random.nextInt(controls.entries(action, group).size() + 1),
                        inputs.get(random.nextInt(inputs.size())));
            }
            List<InputAction> asked = new ArrayList<>(controls.actions());
            if (round % 2 == 0) {
                asked.removeIf(action -> random.nextBoolean());
                ControlChange change = controls.reset(asked);
                boolean isWhole = asked.stream().allMatch(controls::isDefault);
                assertTrue(isWhole || !change.others().isEmpty(), round + ": " + change);
                partial += isWhole ? 0 : 1;
            } else {
                controls.reset(asked);
                for (InputAction action : controls.actions())
                    assertTrue(controls.isDefault(action), round + ": " + action);
            }
            assertRules(round + ": " + asked);
        }
        assertTrue(partial > 0, "never refused");
    }

    private void assertRules(String after) {
        assertTrue(controls.conflicts().isEmpty(), () -> after + ": " + controls.conflicts());
        for (InputAction action : controls.actions()) {
            for (InputGroup group : controls.groups(action)) {
                List<String> bound = texts(controls.bindings(action).entries(group));
                if (!registrations.inputs().defaults(action).entries(group).isEmpty())
                    assertFalse(bound.isEmpty(), after + ": nothing for " + action + " in " + group);
                assertEquals(bound.size(), bound.stream().distinct().count(), after + ": " + bound);
                assertTrue(bound.containsAll(texts(controls.imposed(action, group))), after);
                assertFalse(bound.contains("key:F12") || bound.contains("button:GUIDE"), after);
            }
        }
        // Said again without the code of the engine: these three meet each other
        List<String> onFoot = new ArrayList<>(texts(controls.bindings(JUMP).entries(KEYBOARD)));
        onFoot.addAll(texts(controls.bindings(STRIKE).entries(KEYBOARD)));
        onFoot.addAll(texts(controls.bindings(InputAction.of("mod:free")).entries(KEYBOARD)));
        assertEquals(onFoot.size(), onFoot.stream().distinct().count(), after + ": " + onFoot);
        assertFalse(onFoot.contains("key:ESCAPE") || onFoot.contains("key:F1"), after + ": " + onFoot);
    }

    @Test
    void anActionWithoutDefaultCanHaveInputs() {
        startWith(inputs -> inputs.action(InputAction.of("mod:free")).remappable(InputAction.of("mod:free"), "Free"));
        InputAction free = InputAction.of("mod:free");
        assertEquals(List.of(KEYBOARD, GAMEPADS), controls.groups(free));
        assertNull(controls.bindings(free).binding());
        assertDone(choose(free, KEYBOARD, 0, "key:SPACE"), JUMP);
        assertNotNull(controls.bindings(free).binding());
        assertDone(controls.remove(free, KEYBOARD, 0));
        assertNull(controls.bindings(free).binding());
    }
}
