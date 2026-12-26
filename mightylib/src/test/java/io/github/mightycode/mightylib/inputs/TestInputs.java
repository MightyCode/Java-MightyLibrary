package io.github.mightycode.mightylib.inputs;

// Shortcuts of the input tests
public final class TestInputs {
    private TestInputs() {}

    // A frozen registry declaring the given keys (InputAction, InputAxis or InputScheme), without default binding nor
    // first player
    public static InputRegistry Registry(Object... keys) {
        InputRegistry registry = new InputRegistry();
        for (Object key : keys) {
            if (key instanceof InputAction)
                registry.declareAction((InputAction) key, null);
            else if (key instanceof InputScheme)
                registry.declareScheme((InputScheme) key, InputPlayers.NO_PLAYER);
            else
                registry.declareAxis((InputAxis) key, null);
        }

        return registry.freeze();
    }

    // A manager without device: only the simulated actions and axes, as without window
    public static InputManager Manager(InputRegistry registry) {
        return Manager(null, null, registry);
    }

    // A manager whose keyboard only has simulated keys (gamepads can be null)
    public static InputManager KeyboardManager(GamepadManager gamepads, InputRegistry registry) {
        return new InputManager(new KeyboardManager(), null, new InputPlayers(registry, gamepads), registry);
    }

    // Gamepads without device: only the virtual ones (connectVirtual)
    public static GamepadManager Gamepads() {
        GamepadManager gamepads = new GamepadManager(new FakeGamepadSource());
        gamepads.init();
        return gamepads;
    }

    // A manager without keyboard (gamepads and mouse can be null)
    public static InputManager Manager(MouseManager mouse, GamepadManager gamepads, InputRegistry registry) {
        return new InputManager(null, mouse, new InputPlayers(registry, gamepads), registry);
    }
}
