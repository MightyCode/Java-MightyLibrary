package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGame;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseOptionsScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.SeedCatalog;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_RIGHT;

/**
 * What Greenhouse2D adds, in its own namespace beside {@link DemoPlugin} as a mod or an extension would: its options,
 * its actions, that the player changes with two of the menus in a page of their own, its screen of options, its
 * seeds, its achievements, and what the saves keep of a greenhouse.
 */
public final class GreenhousePlugin implements IPlugin {
    public static final String NAMESPACE = GreenhouseGame.NAMESPACE;
    /** The page of the options where the player changes the inputs of the game. */
    public static final String KEYS_PAGE = "Greenhouse keys";

    /** The sheet of the selected bed. */
    public static final InputAction DETAILS = InputAction.of("greenhouse:details");
    public static final InputAction CATALOG = InputAction.of("greenhouse:catalog");
    public static final InputAction ORDERS = InputAction.of("greenhouse:orders");

    @Override
    public String namespace() { return NAMESPACE; }

    @Override
    public void register(EngineRegistry registry) {
        registry.inputs()
                .action(DETAILS, any(key(GLFW_KEY_E), button(Gamepad.BUTTON_WEST), mouse(GLFW_MOUSE_BUTTON_RIGHT)))
                .action(CATALOG, any(key(GLFW_KEY_C), button(Gamepad.BUTTON_NORTH)))
                .action(ORDERS, any(key(GLFW_KEY_O), button(Gamepad.BUTTON_BACK)))
                // Used at the same time as the menus: the game is played in them
                .set(ActionSet.MENUS, DETAILS, CATALOG, ORDERS)
                .remappable(DETAILS, "Sheet of the bed", KEYS_PAGE)
                // Greenhouse2D has a rule of its own for it: the bed under the mouse
                .impose(DETAILS, mouse(GLFW_MOUSE_BUTTON_RIGHT))
                .remappable(CATALOG, "Catalog", KEYS_PAGE)
                .remappable(ORDERS, "Orders", KEYS_PAGE)
                .remappable(MenuActions.PREVIOUS_PAGE, "Previous view", KEYS_PAGE)
                .remappable(MenuActions.NEXT_PAGE, "Next view", KEYS_PAGE);
        GreenhouseOptions.Register(registry);
        GreenhouseGame.Register(registry);
        GreenhouseAchievements.Register(registry);
        // Completed by the mods (HerbsPlugin)
        registry.services().register(SeedCatalog.KEY, engine -> SeedCatalog.OfTheGame());
        registry.screens().register(GreenhouseOptionsScreen.IDENTIFIER, GreenhouseOptionsScreen.class,
                () -> MenuSounds.On(new GreenhouseOptionsScreen()),
                "Every option in one list, in the layout of Greenhouse2D");
    }
}
