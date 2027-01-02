package io.github.mightycode.mightylibdemo.main;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.on;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis.NEGATIVE;
import static io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis.POSITIVE;
import static org.lwjgl.glfw.GLFW.*;

import io.github.mightycode.mightylib.achievements.AchievementNotices;
import io.github.mightycode.mightylib.algorithms.wavefunctioncollapse.WaveCollapseRulesLoader;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisBinding;
import io.github.mightycode.mightylib.inputs.inputType.AxisButtons;
import io.github.mightycode.mightylib.inputs.inputType.AxisGamepad;
import io.github.mightycode.mightylib.inputs.inputType.AxisMouse;
import io.github.mightycode.mightylib.inputs.inputType.AxisSum;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.cubemap.CubeMapLoader;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.models.ModelLoader;
import io.github.mightycode.mightylib.resources.source.ClasspathSource;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.resources.texture.TextureDataAtlasLoader;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scripting.EScriptType;
import io.github.mightycode.mightylib.scripting.ScriptSignature;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.syntax.CommandNode;
import io.github.mightycode.mightylibdemo.resources.LayeredTextureLoader;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import io.github.mightycode.mightylibdemo.scenes.Menu2D;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;
import io.github.mightycode.mightylibdemo.scenes.lighting.ConeLight;
import io.github.mightycode.mightylibdemo.scenes.platformer.PlatformerScripting;
import org.json.JSONObject;

/**
 * What the demo adds to the engine, like a real game: the loaders it uses, its commands, its actions and axes with
 * their default bindings (in every window of the game, not in the detached console), its options (DemoOptions), what its saves keep (DemoInventory), its scenes (DemoScenes), a service
 * (TickCounterService, shown by Services2D), a function of Java for the scripts (demo.bounce, LuaScripts2D), and hooks on the life of the engine, counted and shown by the command
 * demo:lifecycle.
 */
public class DemoPlugin implements IPlugin {
    public static final String NAMESPACE = "demo";
    /** The category of collision the enemies of the scripts of the demo declare (LuaPlatformer2D). */
    public static final String ENEMY = "enemy";
    /** The category of collision of what the sword of LuaPlatformer2D strikes and its enemy does not (levers, dummy). */
    public static final String PROP = "prop";
    /** The categories of collision of the two tanks of Duel2D: a shell hits only the one it is shot at. */
    public static final String TANK_LEFT = "tank_left";
    public static final String TANK_RIGHT = "tank_right";
    // Category of the messages of the demo in the Logger channel
    public static final String CATEGORY = NAMESPACE;

    private static final String PACKAGED_RESOURCES = "assets/demo-resources/";

    // Events seen by the hooks (main thread)
    private int started;
    private int sceneChanges;
    private String lastScene;
    private String previousScene;
    private int windowsOpened;
    private int windowsClosed;

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    @Override
    public void register(EngineRegistry registry) {
        // The packaged demo (profile game-folder of its pom) has the files of resources/ in a jar, in place of the folder
        // of the game
        ClasspathSource packaged = new ClasspathSource(DemoPlugin.class.getClassLoader(), PACKAGED_RESOURCES);
        if (packaged.isPresent())
            registry.resources().source(packaged);
        // The optional loaders of the library the demo uses: all of them (LibraryLoaders.all() does the same),
        // then those of the demo
        registry.resources()
                .add(new TileSetLoader())
                .add(new TileMapLoader())
                .add(new SoundLoader())
                .add(new MusicLoader())
                .add(new ModelLoader())
                .add(new TextureDataAtlasLoader())
                .add(new WaveCollapseRulesLoader())
                .add(new CubeMapLoader())
                .add(new SVGDataLoader())
                .add(new LayeredTextureLoader())
                // The files of the demo in its jar (demo/src/main/resources/assets/demo), above the folder of the
                // game, as a mod would be: Resources2D, zone sources
                .classpath();
        // The files of Tiled (maps, tile sets, templates), completed by the classes of the project of the demo
        Tiled.register(registry, "tiled/demo.tiled-project");
        // The cone of light of Lighting2D (zone custom): its own shader, batched in the format of the lights
        registry.shaders().batchFormat(ConeLight.SHADER, BatchFormats.LIGHT);

        // Commands of the game: kept for the whole run, whatever the scene
        registry.commands().register(new BaseCommand(registry.id("menu"), ECommandLevel.USER, "Go back to the menu") {
            @Override
            protected void syntax(CommandNode root) {
                root.executes(context -> {
                    Views.engine().sceneManager().requestSceneChange(new Menu2D(), new String[]{});
                    return CommandResult.ok("Back to the menu");
                });
            }
        });

        registerInputs(registry);
        DemoOptions.Register(registry);
        DemoInventory.Register(registry);
        DemoAchievements.Register(registry);
        // Those of the engine, with a bell: the one of the orders of Greenhouse2D
        registry.services().replace(EngineServices.ACHIEVEMENT_NOTICES,
                engine -> new AchievementNotices(engine).setSound("greenhouseorder"));
        // The one of the engine, with the sounds of the other menus
        registry.screens().replace(OptionsScreen.IDENTIFIER, OptionsScreen.class,
                () -> MenuSounds.On(new OptionsScreen()), "The options of the player");
        DemoScenes.Register(registry);
        // Requires the sound, after the console when the game has one (it is then created without it otherwise)
        registry.services().register(TickCounterService.KEY, TickCounterService::new)
                .requires(EngineServices.SOUND)
                .after(EngineServices.CONSOLE);
        // Every sound launched is told to the captions, the way a game listens to its sounds: what plays them stays the
        // service of the engine, silent or not
        registry.services().wrap(EngineServices.SOUND, CaptionedSounds::new);
        registry.services().register(CaptionsService.KEY, engine -> new CaptionsService())
                .requires(EngineServices.SOUND);
        registry.services().register(ColorSpaceToggleService.KEY, ColorSpaceToggleService::new);

        // A function of Java for the scripts (LuaScripts2D): demo.bounce(index), counted by a service of the demo
        registry.services().register(BounceCounterService.KEY, engine -> new BounceCounterService());
        registry.scripting().module(NAMESPACE).function("bounce",
                ScriptSignature.of("Tells the demo that a square of LuaScripts2D starts a new turn")
                        .argument("index", EScriptType.INTEGER),
                call -> Engine.current().service(BounceCounterService.KEY).count(call.integer(0)));
        // What the scripts of LuaPlatformer2D see of the demo: the callback onInteract, the component counter
        PlatformerScripting.Register(registry);
        // The enemies of the scripts of LuaPlatformer2D, and what its sword strikes that the enemy does not
        registry.physics().category(ENEMY);
        registry.physics().category(PROP);
        // The tanks of Duel2D
        registry.physics().category(TANK_LEFT);
        registry.physics().category(TANK_RIGHT);
        registerLifecycle(registry);
    }

    private void registerLifecycle(EngineRegistry registry) {
        registry.lifecycle()
                .onStarted(() -> ++started)
                .onSceneChanged((context, previous, next) -> {
                    ++sceneChanges;
                    previousScene = previous == null ? null : previous.getClass().getSimpleName();
                    lastScene = context.getName() + ": " + next.getClass().getSimpleName();
                })
                .onWindowOpened(window -> ++windowsOpened)
                .onWindowClosed(window -> ++windowsClosed)
                .onShutdown(() -> Logger.Info(CATEGORY, "Demo: shutdown after " + sceneChanges + " scene change(s)"));

        registry.commands().register(new BaseCommand(registry.id("lifecycle"), ECommandLevel.DEV,
                "The events of the life of the engine seen by the hooks of the demo") {
            @Override
            protected void syntax(CommandNode root) {
                root.executes(context -> {
                    JSONObject data = new JSONObject()
                            .put("started", started)
                            .put("sceneChanges", sceneChanges)
                            .put("lastScene", lastScene == null ? JSONObject.NULL : lastScene)
                            .put("previousScene", previousScene == null ? JSONObject.NULL : previousScene)
                            .put("windowsOpened", windowsOpened)
                            .put("windowsClosed", windowsClosed);
                    return CommandResult.ok("Started " + started + ", " + sceneChanges + " scene change(s), "
                            + windowsOpened + " window(s) opened, " + windowsClosed + " closed", data);
                });
            }
        });
    }

    private static void registerInputs(EngineRegistry registry) {
        registry.inputs()
                // Those of the duel, in every window as the actions
                .scheme(SchemeId.DUEL_LEFT, 0, "Left side")
                .scheme(SchemeId.DUEL_RIGHT, 1, "Right side")

                .action(ActionId.ESCAPE, any(key(GLFW_KEY_ESCAPE), button(Gamepad.BUTTON_BACK)))

                // 3D moves : left stick, triggers to go up and down, left stick click to go faster
                .action(ActionId.MOVE_LEFT, any(key(GLFW_KEY_A), stick(Gamepad.AXIS_LEFT_X, NEGATIVE)))
                .action(ActionId.MOVE_RIGHT, any(key(GLFW_KEY_D), stick(Gamepad.AXIS_LEFT_X, POSITIVE)))
                .action(ActionId.MOVE_FORWARD, any(key(GLFW_KEY_W), stick(Gamepad.AXIS_LEFT_Y, NEGATIVE)))
                .action(ActionId.MOVE_BACKWARD, any(key(GLFW_KEY_S), stick(Gamepad.AXIS_LEFT_Y, POSITIVE)))
                .action(ActionId.MOVE_UP, any(key(GLFW_KEY_SPACE), stick(Gamepad.AXIS_RIGHT_TRIGGER, POSITIVE)))
                .action(ActionId.MOVE_DOWN, any(key(GLFW_KEY_LEFT_CONTROL), stick(Gamepad.AXIS_LEFT_TRIGGER, POSITIVE)))
                .action(ActionId.SHIFT, any(key(GLFW_KEY_LEFT_SHIFT), button(Gamepad.BUTTON_LEFT_STICK)))

                // A direction in 2D : the d-pad or the left stick pushed beyond the half
                .action(ActionId.MOVE_LEFT_2D, any(key(GLFW_KEY_A), key(GLFW_KEY_LEFT),
                        button(Gamepad.BUTTON_DPAD_LEFT), stick(Gamepad.AXIS_LEFT_X, NEGATIVE)))
                .action(ActionId.MOVE_RIGHT_2D, any(key(GLFW_KEY_D), key(GLFW_KEY_RIGHT),
                        button(Gamepad.BUTTON_DPAD_RIGHT), stick(Gamepad.AXIS_LEFT_X, POSITIVE)))
                .action(ActionId.MOVE_UP_2D, any(key(GLFW_KEY_W), key(GLFW_KEY_UP),
                        button(Gamepad.BUTTON_DPAD_UP), stick(Gamepad.AXIS_LEFT_Y, NEGATIVE)))
                .action(ActionId.MOVE_DOWN_2D, any(key(GLFW_KEY_S), key(GLFW_KEY_DOWN),
                        button(Gamepad.BUTTON_DPAD_DOWN), stick(Gamepad.AXIS_LEFT_Y, POSITIVE)))

                .action(ActionId.JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))
                .action(ActionId.INTERACT, any(key(GLFW_KEY_E), key(GLFW_KEY_K), button(Gamepad.BUTTON_NORTH)))
                .action(ActionId.STRIKE, any(key(GLFW_KEY_X), button(Gamepad.BUTTON_WEST)))

                // The duel : one action per intention, read for each player with their scheme and their gamepad
                .action(ActionId.DUEL_LEFT, duel(GLFW_KEY_A, GLFW_KEY_LEFT, any(
                        button(Gamepad.BUTTON_DPAD_LEFT), stick(Gamepad.AXIS_LEFT_X, NEGATIVE))))
                .action(ActionId.DUEL_RIGHT, duel(GLFW_KEY_D, GLFW_KEY_RIGHT, any(
                        button(Gamepad.BUTTON_DPAD_RIGHT), stick(Gamepad.AXIS_LEFT_X, POSITIVE))))
                .action(ActionId.DUEL_UP, duel(GLFW_KEY_W, GLFW_KEY_UP, any(
                        button(Gamepad.BUTTON_DPAD_UP), stick(Gamepad.AXIS_LEFT_Y, NEGATIVE))))
                .action(ActionId.DUEL_DOWN, duel(GLFW_KEY_S, GLFW_KEY_DOWN, any(
                        button(Gamepad.BUTTON_DPAD_DOWN), stick(Gamepad.AXIS_LEFT_Y, POSITIVE))))
                .action(ActionId.DUEL_FIRE, duel(GLFW_KEY_SPACE, GLFW_KEY_ENTER, button(Gamepad.BUTTON_SOUTH)))
                .action(ActionId.DUEL_SWAP, key(GLFW_KEY_R))

                .action(ActionId.THROW, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))

                .action(ActionId.SUBMARINE_UP, any(key(GLFW_KEY_W), key(GLFW_KEY_UP),
                        button(Gamepad.BUTTON_DPAD_UP), stick(Gamepad.AXIS_LEFT_Y, NEGATIVE)))
                .action(ActionId.SUBMARINE_DOWN, any(key(GLFW_KEY_S), key(GLFW_KEY_DOWN),
                        button(Gamepad.BUTTON_DPAD_DOWN), stick(Gamepad.AXIS_LEFT_Y, POSITIVE)))
                .action(ActionId.SUBMARINE_LEFT, any(key(GLFW_KEY_A), key(GLFW_KEY_LEFT),
                        button(Gamepad.BUTTON_DPAD_LEFT), stick(Gamepad.AXIS_LEFT_X, NEGATIVE)))
                .action(ActionId.SUBMARINE_RIGHT, any(key(GLFW_KEY_D), key(GLFW_KEY_RIGHT),
                        button(Gamepad.BUTTON_DPAD_RIGHT), stick(Gamepad.AXIS_LEFT_X, POSITIVE)))
                .action(ActionId.SUBMARINE_FIRE, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))

                .action(ActionId.TAB, key(GLFW_KEY_TAB))
                .action(ActionId.HELP, key(GLFW_KEY_F1))
                .action(ActionId.ZONE_NEXT, key(GLFW_KEY_PAGE_DOWN))
                .action(ActionId.ZONE_PREVIOUS, key(GLFW_KEY_PAGE_UP))
                .action(ActionId.TOGGLE_COLOR_SPACE, key(GLFW_KEY_F7))
                .action(ActionId.SPLIT_VIEW, key(GLFW_KEY_V))
                .action(ActionId.ENTER, any(key(GLFW_KEY_ENTER), button(Gamepad.BUTTON_SOUTH)))

                .action(ActionId.SELECT_UP, any(key(GLFW_KEY_W),
                        button(Gamepad.BUTTON_DPAD_UP), stick(Gamepad.AXIS_LEFT_Y, NEGATIVE)))
                .action(ActionId.SELECT_DOWN, any(key(GLFW_KEY_S),
                        button(Gamepad.BUTTON_DPAD_DOWN), stick(Gamepad.AXIS_LEFT_Y, POSITIVE)))

                .action(ActionId.LEFT_CLICK, mouse(GLFW_MOUSE_BUTTON_1))
                .action(ActionId.RIGHT_CLICK, mouse(GLFW_MOUSE_BUTTON_2))
                .action(ActionId.MIDDLE_CLICK, mouse(GLFW_MOUSE_BUTTON_3))

                // 3D moves from the actions above (keys or left stick and triggers, progressive) : no double counting
                .axis(AxisId.MOVE_RIGHT_3D, new AxisButtons(ActionId.MOVE_LEFT, ActionId.MOVE_RIGHT))
                .axis(AxisId.MOVE_FORWARD_3D, new AxisButtons(ActionId.MOVE_BACKWARD, ActionId.MOVE_FORWARD))
                .axis(AxisId.MOVE_UP_3D, new AxisButtons(ActionId.MOVE_DOWN, ActionId.MOVE_UP))

                // Degrees for this tick : the mouse in pixels and the right stick (pixels per second when fully pushed)
                // added, then multiplied by the same sensitivity. Up is positive : the y of both are inverted.
                .axis(AxisId.LOOK_RIGHT, new AxisSum(
                        new AxisMouse(AxisMouse.X),
                        lookStick(Gamepad.AXIS_RIGHT_X)).scale(LOOK_SENSITIVITY))
                .axis(AxisId.LOOK_UP, new AxisSum(
                        new AxisMouse(AxisMouse.Y),
                        lookStick(Gamepad.AXIS_RIGHT_Y)).scale(-LOOK_SENSITIVITY))

                // What is used at the same time, for the inputs the player chooses
                .set(SetId.PLATFORMER, ActionId.JUMP, ActionId.INTERACT, ActionId.STRIKE, ActionId.MOVE_LEFT_2D,
                        ActionId.MOVE_RIGHT_2D, ActionId.MOVE_UP_2D, ActionId.MOVE_DOWN_2D)
                .set(SetId.DUEL, ActionId.DUEL_LEFT, ActionId.DUEL_RIGHT, ActionId.DUEL_UP, ActionId.DUEL_DOWN,
                        ActionId.DUEL_FIRE, ActionId.DUEL_SWAP)
                .set(SetId.SCENES, ActionId.MOVE_LEFT, ActionId.MOVE_RIGHT, ActionId.MOVE_FORWARD,
                        ActionId.MOVE_BACKWARD, ActionId.MOVE_UP, ActionId.MOVE_DOWN, ActionId.SHIFT,
                        ActionId.MOVE_LEFT_2D, ActionId.MOVE_RIGHT_2D, ActionId.MOVE_UP_2D, ActionId.MOVE_DOWN_2D,
                        ActionId.THROW, ActionId.SUBMARINE_UP, ActionId.SUBMARINE_DOWN, ActionId.SUBMARINE_LEFT,
                        ActionId.SUBMARINE_RIGHT, ActionId.SUBMARINE_FIRE, ActionId.TAB, ActionId.SPLIT_VIEW,
                        ActionId.ENTER, ActionId.SELECT_UP,
                        ActionId.SELECT_DOWN, ActionId.LEFT_CLICK, ActionId.RIGHT_CLICK, ActionId.MIDDLE_CLICK)
                .set(SetId.SCENES, AxisId.MOVE_RIGHT_3D, AxisId.MOVE_FORWARD_3D, AxisId.MOVE_UP_3D, AxisId.LOOK_RIGHT,
                        AxisId.LOOK_UP)

                // Those the player can change (input bind), shown by Inputs2D and Duel2D
                .remappable(ActionId.JUMP, "Jump")
                .remappable(ActionId.STRIKE, "Strike")
                .remappable(ActionId.INTERACT, "Interact")
                .impose(ActionId.INTERACT, key(GLFW_KEY_K))
                .remappable(ActionId.DUEL_LEFT, "Move left")
                .remappable(ActionId.DUEL_RIGHT, "Move right")
                .remappable(ActionId.DUEL_UP, "Move up")
                .remappable(ActionId.DUEL_DOWN, "Move down")
                .remappable(ActionId.DUEL_FIRE, "Fire")
                .heading("Platformer", ActionId.JUMP, ActionId.STRIKE, ActionId.INTERACT)
                .heading("Duel", ActionId.DUEL_LEFT, ActionId.DUEL_RIGHT, ActionId.DUEL_UP, ActionId.DUEL_DOWN,
                        ActionId.DUEL_FIRE);
    }

    // Degrees per mouse pixel, not adjustable yet
    private static final float LOOK_SENSITIVITY = 0.05f;
    // A stick fully pushed turns like a mouse moving this number of pixels per second (150 degrees per second)
    private static final float LOOK_STICK_PIXELS_PER_SECOND = 3000;

    // Curve 2 : precise near the center, full speed fully pushed
    private static AxisBinding lookStick(int axis) {
        return new AxisGamepad(axis).curve(2).scale(LOOK_STICK_PIXELS_PER_SECOND).perSecond();
    }

    // The key of each side of the keyboard, and the gamepad of the player who reads
    private static IAction duel(int leftKey, int rightKey, IAction gamepad) {
        return any(on(SchemeId.DUEL_LEFT, key(leftKey)), on(SchemeId.DUEL_RIGHT, key(rightKey)), gamepad);
    }
}
