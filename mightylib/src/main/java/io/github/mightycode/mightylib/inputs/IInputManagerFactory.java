package io.github.mightycode.mightylib.inputs;

/**
 * Creates the input manager of each window, on its creation (the keyboard, the mouse, the players and the gamepads stay
 * the engine's). The engine gives InputManager::new; a plugin replaces it with registry.services().inputManager. The
 * manager is created without binding: the engine then calls bindDefaults, which binds the inputs the player chose for
 * the actions (controls), then rebind when they change them. An engine without window creates one
 * manager with a null keyboard and mouse, and players without gamepads: only the simulated actions and axes reach it.
 */
@FunctionalInterface
public interface IInputManagerFactory {
    IInputManager create(KeyboardManager keyboard, MouseManager mouse, InputPlayers players, InputRegistry registry,
                         Controls controls);
}
