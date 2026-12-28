package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.options.OptionDeclaration;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.TestControls.collect;
import static io.github.mightycode.mightylib.inputs.TestControls.logged;
import static io.github.mightycode.mightylib.inputs.TestControls.plugin;
import static io.github.mightycode.mightylib.inputs.TestControls.texts;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// What the plugins say of the inputs the player chooses, apart from the bindings
class RemappableActionsTest {
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction FIRE = InputAction.of("game:fire");
    private static final InputAxis LOOK = InputAxis.of("game:look");
    private static final InputScheme LEFT = InputScheme.of("game:left");
    private static final ActionSet ON_FOOT = ActionSet.of("game:on_foot");
    private static final ActionSet DRIVING = ActionSet.of("game:driving");

    private static final IPlugin GAME = plugin("game", inputs -> inputs
            .action(JUMP, any(key(GLFW_KEY_SPACE), key(GLFW_KEY_UP), button(Gamepad.BUTTON_SOUTH)))
            .action(FIRE, on(LEFT, key(GLFW_KEY_F)))
            .axis(LOOK, new AxisGamepad(Gamepad.AXIS_RIGHT_X))
            .scheme(LEFT, 0, "Left side"));

    private static IPlugin mod(Consumer<InputsSection> inputs) { return plugin("mod", inputs); }

    private static OptionDeclaration<?> option(Registrations registrations, InputAction action) {
        return registrations.options().stream()
                .filter(declaration -> declaration.option().equals(ControlType.option(action))).findFirst().orElseThrow();
    }

    @Test
    void anActionOpenToThePlayerHasItsOption() {
        Registrations registrations = collect(GAME, mod(inputs -> inputs
                .remappable(JUMP, "Jump").remappable(FIRE, "Fire", "Weapons")
                .remappable(MenuActions.PAUSE, "Pause")));
        assertEquals(List.of(JUMP, FIRE, MenuActions.PAUSE),
                List.copyOf(registrations.inputs().rules().remappable()));

        OptionDeclaration<?> jump = option(registrations, JUMP);
        assertEquals("game:controls/jump", jump.option().toString());
        assertEquals("Jump", jump.option().label());
        assertEquals("Controls", jump.option().page());
        assertFalse(jump.option().isHidden());
        assertEquals("mod", jump.plugin());
        assertEquals("Weapons", option(registrations, FIRE).option().page());
        assertEquals("mightylib:controls/menu/pause", option(registrations, MenuActions.PAUSE).option().toString());
    }

    @Test
    void theLastPluginGivesTheLabelAndThePage() {
        Registrations registrations = collect(GAME, mod(inputs -> inputs.remappable(JUMP, "Jump")
                .remappable(FIRE, "Fire")), plugin("other", inputs -> inputs.remappable(JUMP, "Leap", "Moves")));
        assertEquals("Leap", option(registrations, JUMP).option().label());
        assertEquals("Moves", option(registrations, JUMP).option().page());
        assertEquals(List.of(JUMP, FIRE), List.copyOf(registrations.inputs().rules().remappable()));
        assertEquals(1, registrations.optionOrder().stream()
                .filter(ControlType.option(JUMP).identifier()::equals).count());
    }

    // Given by any plugin, kept by one that only changes the label
    @Test
    void theActionsHaveAHeading() {
        Registrations registrations = collect(GAME, mod(inputs -> inputs.remappable(JUMP, "Jump")
                .remappable(FIRE, "Fire").remappable(MenuActions.PAUSE, "Pause").heading("On foot", JUMP, FIRE)),
                plugin("other", inputs -> inputs.remappable(JUMP, "Leap").heading("Weapons", FIRE)));
        assertEquals("On foot", option(registrations, JUMP).option().heading());
        assertEquals("Leap", option(registrations, JUMP).option().label());
        assertEquals("other", option(registrations, JUMP).plugin());
        assertEquals("Weapons", option(registrations, FIRE).option().heading());
        assertEquals("mod", option(registrations, FIRE).plugin());
        assertEquals("", option(registrations, MenuActions.PAUSE).option().heading());
    }

    @Test
    void whatCannotBeChangedIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> collect(mod(inputs -> inputs.remappable(EngineActions.TOGGLE_CONSOLE, "Console"))));
        assertThrows(IllegalArgumentException.class,
                () -> collect(GAME, mod(inputs -> inputs.remappable(JUMP, ""))));
        InputAction unknown = InputAction.of("game:unknown");
        for (Consumer<InputsSection> mistake : List.<Consumer<InputsSection>>of(
                inputs -> inputs.remappable(unknown, "Unknown"),
                inputs -> inputs.remappable(InputAction.of(LOOK.identifier()), "Look"),
                inputs -> inputs.set(ON_FOOT, JUMP, unknown),
                inputs -> inputs.set(ON_FOOT, InputAxis.of(JUMP.identifier())),
                inputs -> inputs.onConflict(EConflictRule.SHARE, unknown),
                inputs -> inputs.forbid(unknown, key(GLFW_KEY_A)),
                // Not open to the player yet
                inputs -> inputs.heading("On foot", JUMP),
                inputs -> inputs.impose(JUMP, key(GLFW_KEY_SPACE))))
            assertThrows(IllegalStateException.class, () -> collect(GAME, mod(mistake)));
        for (Consumer<InputsSection> mistake : List.<Consumer<InputsSection>>of(
                inputs -> inputs.forbid(any(key(GLFW_KEY_A), key(GLFW_KEY_B))),
                inputs -> inputs.allow(on(LEFT, key(GLFW_KEY_A))),
                inputs -> inputs.remappable(JUMP, "Jump")
                        .impose(JUMP, all(key(GLFW_KEY_A), button(Gamepad.BUTTON_SOUTH)))))
            assertThrows(IllegalArgumentException.class, () -> collect(GAME, mod(mistake)));
    }

    // An action may be in several sets, an axis too, those of the engine are there
    @Test
    void theSetsAddUp() {
        InputRegistry registry = collect(GAME, mod(inputs -> inputs.set(ON_FOOT, JUMP, FIRE).set(ON_FOOT, LOOK)),
                plugin("other", inputs -> inputs.set(DRIVING, JUMP))).inputs();
        assertEquals(Set.of(ON_FOOT, DRIVING), registry.sets(JUMP));
        assertEquals(Set.of(ON_FOOT), registry.sets(FIRE));
        assertEquals(Set.of(ON_FOOT), registry.sets(LOOK));
        assertEquals(Set.of(ActionSet.MENUS), registry.sets(MenuActions.VALIDATE));
        assertEquals(Set.of(ActionSet.EVERYWHERE), registry.sets(MenuActions.PAUSE));
        assertEquals(Set.of(ActionSet.EVERYWHERE), registry.sets(EngineActions.TOGGLE_FULLSCREEN));
        assertThrows(IllegalStateException.class, () -> registry.sets(InputAction.of("game:unknown")));
    }

    // Every action of the menus and of the engine has its set: a new one is not left without
    @Test
    void everyActionOfTheEngineHasASet() {
        for (InputAction action : collect().inputs().getActions())
            assertFalse(collect().inputs().sets(action).isEmpty(), action.toString());
    }

    @Test
    void theRuleOfAnActionComesBeforeThatOfAll() {
        assertSame(EConflictRule.SWAP, collect(GAME).inputs().rules().rule(JUMP));
        List<String> messages = logged(ELogLevel.INFO, () -> {
            InputRegistry registry = collect(GAME, mod(inputs -> inputs.onConflict(EConflictRule.REFUSE)
                    .onConflict(EConflictRule.SHARE, JUMP)),
                    plugin("other", inputs -> inputs.onConflict(EConflictRule.SWAP))).inputs();
            assertSame(EConflictRule.SHARE, registry.rules().rule(JUMP));
            assertSame(EConflictRule.SWAP, registry.rules().rule(FIRE));
        });
        assertEquals(1, messages.stream().filter(message -> message.contains("from REFUSE to SWAP by other")).count());
    }

    @Test
    void theToolsOfTheEngineAreSharedWhenThePlayerHasNone() {
        assertTrue(collect().inputs().rules().isSharedByName(EngineActions.RELOAD_TEXTURE));
        assertTrue(collect().inputs().rules().isSharedByName(EngineActions.TOGGLE_CONSOLE));
        assertFalse(collect().inputs().rules().isSharedByName(EngineActions.TOGGLE_FULLSCREEN));
    }

    @Test
    void anInputIsForbiddenToAllOrToOne() {
        InputRegistry registry = collect(GAME, mod(inputs -> inputs.forbid(key(GLFW_KEY_F12), key(GLFW_KEY_F11))
                .forbid(JUMP, key(GLFW_KEY_B)).allow(key(GLFW_KEY_F11), button(Gamepad.BUTTON_GUIDE)))).inputs();
        assertTrue(registry.rules().isForbidden(FIRE, key(GLFW_KEY_F12)));
        assertTrue(registry.rules().isForbidden(FIRE, all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_F12))));
        assertFalse(registry.rules().isForbidden(FIRE, key(GLFW_KEY_F11)));
        assertTrue(registry.rules().isForbidden(JUMP, key(GLFW_KEY_B)));
        assertFalse(registry.rules().isForbidden(FIRE, key(GLFW_KEY_B)));
        assertTrue(registry.rules().isForbidden(FIRE, key(GLFW_KEY_LEFT_SUPER)));
        assertFalse(registry.rules().isForbidden(FIRE, button(Gamepad.BUTTON_GUIDE)));
    }

    // Checked once every plugin is done: the settings stay with another binding
    @Test
    void anImposedInputIsOneOfTheLastDefaults() {
        IPlugin settings = mod(inputs -> inputs.remappable(JUMP, "Jump").remappable(FIRE, "Fire").set(ON_FOOT, JUMP)
                .impose(JUMP, key(GLFW_KEY_UP), button(Gamepad.BUTTON_SOUTH)).impose(FIRE, on(LEFT, key(GLFW_KEY_F))));
        InputRegistry registry = collect(GAME, settings).inputs();
        assertEquals(List.of("key:UP"), texts(registry.imposed(JUMP).entries(KEYBOARD)));
        assertEquals(List.of("button:SOUTH"), texts(registry.imposed(JUMP).entries(GAMEPADS)));
        assertEquals(List.of("key:F"), texts(registry.imposed(FIRE).entries(InputGroup.of(LEFT))));

        List<String> warnings = logged(ELogLevel.WARNING, () -> {
            InputRegistry replaced = collect(GAME, settings, plugin("other", inputs -> inputs
                    .replace(JUMP, any(key(GLFW_KEY_W), key(GLFW_KEY_UP))).extend(FIRE, key(GLFW_KEY_G)))).inputs();
            assertEquals(List.of("key:UP"), texts(replaced.imposed(JUMP).entries(KEYBOARD)));
            assertFalse(replaced.imposed(JUMP).isChanged(GAMEPADS));
            assertEquals(Set.of(ON_FOOT), replaced.sets(JUMP));
            assertTrue(replaced.rules().isRemappable(JUMP));
            assertTrue(replaced.imposed(FIRE).isChanged(InputGroup.of(LEFT)));
        });
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("button:SOUTH"), warnings.get(0));
    }

    @Test
    void aSchemeHasALabel() {
        InputScheme right = InputScheme.of("mod:right_side");
        InputScheme middle = InputScheme.of("mod:middle");
        InputRegistry registry = collect(GAME, mod(inputs -> inputs.scheme(right).scheme(middle, "Center"))).inputs();
        assertEquals("Left side", registry.group(LEFT).label());
        assertEquals("Right side", registry.group(right).label());
        assertEquals("Center", registry.group(middle).label());
        assertEquals("Keyboard and mouse", registry.group(InputScheme.KEYBOARD_MOUSE).label());
        assertThrows(IllegalArgumentException.class,
                () -> collect(mod(inputs -> inputs.scheme(right, 0, " "))));
    }

    @Test
    void theOptionsAreListedByNamespace() {
        assertEquals(List.of("game:controls/jump"), collect(GAME, mod(inputs -> inputs.remappable(JUMP, "Jump")))
                .options().stream().map(declaration -> declaration.option().toString())
                .filter(name -> name.contains("controls/")).collect(Collectors.toList()));
    }
}
