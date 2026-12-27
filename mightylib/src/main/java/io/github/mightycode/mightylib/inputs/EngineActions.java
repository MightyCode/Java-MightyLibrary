package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.registry.Identifier;

import java.util.Set;

/**
 * Actions of the engine itself, declared with their keys by the plugin of the engine, bound in every IInputManager.
 * They are the only ones seen while someone holds the focus of the inputs (the console, a text field): the actions of
 * the menus ({@link MenuActions}) are hidden then, as those of the game. A plugin changes a key with
 * registry.inputs().replace.
 */
public final class EngineActions {
    // ² (the key left of 1, whatever the layout): open or close the console, at every level
    public static final InputAction TOGGLE_CONSOLE = InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "toggle_console"));
    // F2: move the open console to a window of its own, or back to the main window
    public static final InputAction DETACH_CONSOLE = InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "detach_console"));
    // F5: reload the textures
    public static final InputAction RELOAD_TEXTURE = InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "reload_texture"));
    // Alt and Enter: the main window between a window and the last fullscreen mode of the player (EngineOptionKeys.
    // DISPLAY_MODE), kept without confirmation. Nothing while options wait for one, nor without the display options
    // (EngineConfig.setPlayerDisplay)
    public static final InputAction TOGGLE_FULLSCREEN = InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "toggle_fullscreen"));

    private static final Set<InputAction> SEEN_UNDER_FOCUS =
            Set.of(TOGGLE_CONSOLE, DETACH_CONSOLE, RELOAD_TEXTURE, TOGGLE_FULLSCREEN);

    private EngineActions() {}

    // An action read whoever holds the focus of the inputs
    static boolean isSeenUnderFocus(InputAction action) {
        return SEEN_UNDER_FOCUS.contains(action);
    }
}
