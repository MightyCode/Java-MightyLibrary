package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.achievements.AchievementNotices;
import io.github.mightycode.mightylib.console.Console;
import io.github.mightycode.mightylib.console.internal.ConsoleAccess;
import io.github.mightycode.mightylib.entities.MapParticlesFactory;
import io.github.mightycode.mightylib.entities.MapSoundFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.entities.internal.EngineEntityScripting;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.graphics.color.ColorService;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.shader.ShaderService;
import io.github.mightycode.mightylib.inputs.ActionSet;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.EConflictRule;
import io.github.mightycode.mightylib.inputs.EngineActions;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.integrations.links.ILinkService;
import io.github.mightycode.mightylib.integrations.links.LinkService;
import io.github.mightycode.mightylib.integrations.links.internal.SystemBrowser;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.OptionsSection;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.LibraryLoaders;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.SceneManager;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.scenes.screen.ControlsBlock;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.internal.EngineOptionWidgets;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.services.IServiceFactory;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.MusicService;
import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylib.sounds.SoundService;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.internal.ListGeneralCommand;
import org.joml.Vector2i;

import org.json.JSONObject;

import java.util.Map;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.all;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.stick;
import static org.lwjgl.glfw.GLFW.*;

/**
 * The content of the engine, registered like the one of any plugin, before them: mandatory loaders, general commands,
 * actions of the console with their keys, options of the player, services (shaders, sound, scripts, console).
 * A later plugin replaces an entry with replace.
 */
final class EnginePlugin implements IPlugin {
    private final EngineConfig config;
    // A service, created after the registration: read by the loader of the shaders when it works
    private final Supplier<IShaderService> shaderService;
    // The same for the loader of the scripts
    private final Supplier<IScriptService> scriptService;
    // Writes the player's layers of the configurations
    private final PlayerData playerData;
    // The player has access to the commands (EngineConfig.getCommandAccess, resolved once)
    private final boolean console;

    EnginePlugin(EngineConfig config, Supplier<IShaderService> shaderService, Supplier<IScriptService> scriptService,
                 PlayerData playerData, boolean console) {
        this.config = config;
        this.shaderService = shaderService;
        this.scriptService = scriptService;
        this.playerData = playerData;
        this.console = console;
    }

    @Override
    public String namespace() {
        return Identifier.ENGINE_NAMESPACE;
    }

    @Override
    public void register(EngineRegistry registry) {
        registry.resources().addAll(LibraryLoaders.mandatory(shaderService, scriptService, playerData));
        // The text formats of the engine for the maps: read once the game registers the optional loaders
        for (IResourceReader<?> reader : LibraryLoaders.readers())
            registry.resources().reader(reader);
        // The script of a map object (ScriptComponent), loaded before its map
        registry.mapResources().resource(ScriptComponent.PROPERTY, ScriptData.class);
        // The sound of a map object (MapSoundFactory), or of any factory of a game that reads this property
        registry.mapResources().resource(MapSoundFactory.PROPERTY, SoundData.class);
        // The particle effect of a map object (MapParticlesFactory), or of a script that reads this property
        registry.mapResources().resource(MapParticlesFactory.PROPERTY, ParticleEffectData.class);
        // The methods and the callbacks of the scripts of the entities, declared as a game declares its own
        EngineEntityScripting.Register(registry.scripting());
        // The modules of the engine: log, input, entities
        EngineScriptModules.Register(registry.scripting());
        // The files of the engine, below the folder of the game: in the jar, or a folder to edit them (development)
        String engineFolder = config.getEngineResourcesFolder();
        if (engineFolder != null)
            registry.resources().folder(engineFolder);
        else
            registry.resources().classpath();

        // "cheats on|off": the build allows the cheats and the game wants the command
        ECommandLevel maxAccess = config.getMaxCommandAccess();
        ListGeneralCommand.addCommands(registry.commands(),
                maxAccess != null && config.isCheatCommand() && maxAccess.includes(ECommandLevel.CHEAT));

        registry.inputs()
                .action(EngineActions.TOGGLE_CONSOLE, new InputSimple(GLFW_KEY_GRAVE_ACCENT, EInputType.Keyboard))
                .action(EngineActions.DETACH_CONSOLE, new InputSimple(GLFW_KEY_F2, EInputType.Keyboard))
                .action(EngineActions.RELOAD_TEXTURE, new InputSimple(GLFW_KEY_F5, EInputType.Keyboard))
                .action(EngineActions.TOGGLE_FULLSCREEN, all(any(key(GLFW_KEY_LEFT_ALT), key(GLFW_KEY_RIGHT_ALT)),
                        key(GLFW_KEY_ENTER)));
        RegisterMenuActions(registry.inputs());
        registerControlRules(registry.inputs());

        registry.services().sceneManager(SceneManager::new).inputManager(InputManager::new);

        // No fallback: it fails only on a shaders.json that can't be read
        registry.services().register(EngineServices.SHADERS,
                engine -> new ShaderService(engine.resources(), engine.registrations().batchFormats()));
        for (Map.Entry<String, BatchFormat> format : BatchFormats.engineFormats().entrySet())
            registry.shaders().batchFormat(format.getKey(), format.getValue());

        // No fallback: it can't fail
        registry.services().register(EngineServices.COLORS, engine -> new ColorService(engine.config().getColorSpace()));
        if (config.isPlayerDisplay())
            RegisterDisplayOptions(registry.options(), config.getDisplay());
        RegisterOptions(registry.options());
        EngineOptionWidgets.Register(registry.options());
        registry.options().block(ControlType.class, ControlsBlock::new);
        registry.screens().register(OptionsScreen.IDENTIFIER, OptionsScreen.class, OptionsScreen::new,
                "The options of the player, by page");
        registry.screens().register(AchievementsScreen.IDENTIFIER, AchievementsScreen.class, AchievementsScreen::new,
                "The achievements of the player");

        registry.services().register(EngineServices.SOUND,
                        engine -> new SoundService(engine.resources(), GainTree(engine),
                                SoundAccess.openAL().openOrWait(), engine.config().getSoundVoices()))
                .fallback(SilentSound());

        // No fallback: it only plays the groups of the sound service
        registry.services().register(EngineServices.MUSIC,
                        engine -> new MusicService(engine.service(EngineServices.SOUND), engine.resources()))
                .requires(EngineServices.SOUND);

        // The fallback: the native library of Lua is missing
        registry.services().register(EngineServices.SCRIPTING, LuaScriptService::Open)
                .fallback(NoScripts("the native library of " + LuaScriptService.LANGUAGE + " is missing"));

        // No fallback: without SDL, each link says that it was not opened
        registry.services().register(EngineServices.LINKS, engine -> new LinkService(engine, new SystemBrowser()));

        registry.services().register(EngineServices.ACHIEVEMENT_NOTICES, AchievementNotices::new);

        if (console) {
            registry.services().register(EngineServices.CONSOLE, engine -> {
                Console created = ConsoleAccess.console().create(engine, engine.consoleLog(), engine.commands(),
                        config.getConsoleFont());
                created.setLogsShown(config.isConsoleLogsShown());
                created.setDataShown(config.isConsoleDataShown());
                return created;
            });
        }
    }

    // The silent sound: fallback of the OpenAL one (without its library or its context: the want of an output is only
    // waited for), forced by -Dmightylib.sound=silent
    static IServiceFactory<ISoundService> SilentSound() {
        return engine -> new SoundService(engine.resources(), GainTree(engine), new SilentSoundDevice(),
                engine.config().getSoundVoices());
    }

    // The addresses are checked and logged, nothing is opened: a test never starts the browser of its machine
    static IServiceFactory<ILinkService> UnopenedLinks() {
        return engine -> new LinkService(engine, address -> Logger.Debug(Logger.CATEGORY_ENGINE,
                "Run by the test kit: no browser is started"));
    }

    // No script: fallback of the Lua service, forced by -Dmightylib.scripting=off
    static IServiceFactory<IScriptService> NoScripts(String reason) {
        return engine -> new NoScriptService(reason);
    }

    // Their defaults are the display of the project
    private static void RegisterDisplayOptions(OptionsSection options, DisplaySettings project) {
        Vector2i resolution = project.getResolution();
        int refreshRate = project.getRefreshRate();
        options.register(EngineOptionKeys.DISPLAY_MODE.defaultValue(project.getMode()),
                        (engine, mode) -> engine.playerDisplay().apply())
                .register(EngineOptionKeys.DISPLAY_MONITOR, (engine, monitor) -> engine.playerDisplay().apply())
                .register(resolution == null ? EngineOptionKeys.DISPLAY_RESOLUTION
                                : EngineOptionKeys.DISPLAY_RESOLUTION.defaultValue(
                                        PlayerDisplay.Size(resolution.x, resolution.y)),
                        (engine, size) -> engine.playerDisplay().apply())
                .register(refreshRate == 0 ? EngineOptionKeys.DISPLAY_REFRESH_RATE
                                : EngineOptionKeys.DISPLAY_REFRESH_RATE.defaultValue(Integer.toString(refreshRate)),
                        (engine, rate) -> engine.playerDisplay().apply())
                .register(EngineOptionKeys.VSYNC.defaultValue(project.isVsync()),
                        (engine, vsync) -> engine.playerDisplay().apply());
    }

    // Each effect works without window: no gamepads there
    private static void RegisterOptions(OptionsSection options) {
        options.register(EngineOptionKeys.GAMMA, (engine, gamma) ->
                        engine.colors().setPicture(engine.colors().picture().withGamma(gamma)))
                .register(EngineOptionKeys.BRIGHTNESS, (engine, brightness) ->
                        engine.colors().setPicture(engine.colors().picture().withBrightness(brightness)))
                .register(EngineOptionKeys.CONTRAST, (engine, contrast) ->
                        engine.colors().setPicture(engine.colors().picture().withContrast(contrast)))
                .register(EngineOptionKeys.MASTER_VOLUME, (engine, volume) ->
                        engine.sound().setMasterVolume(SoundOptions.gainOf(volume)))
                .register(EngineOptionKeys.PAN_STRENGTH, (engine, strength) -> engine.sound().setPanStrength(strength))
                .register(EngineOptionKeys.MONO, (engine, mono) -> engine.sound().setMono(mono))
                .register(EngineOptionKeys.MUTED_WITHOUT_FOCUS, (engine, muted) ->
                        engine.sound().setMutedWithoutFocus(muted))
                .register(EngineOptionKeys.RUMBLE, (engine, scale) -> {
                    if (!engine.isHeadless())
                        engine.contexts().getGamepadManager().setRumbleScale(scale);
                });
    }

    // What the player may choose for the actions of a game: the tools of the engine give way when nobody has them
    private void registerControlRules(InputsSection inputs) {
        inputs.set(ActionSet.MENUS, MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT, MenuActions.RIGHT,
                        MenuActions.VALIDATE, MenuActions.BACK, MenuActions.NEXT, MenuActions.PREVIOUS,
                        MenuActions.PREVIOUS_PAGE, MenuActions.NEXT_PAGE, MenuActions.CLEAR, MenuActions.CLICK)
                .set(ActionSet.EVERYWHERE, MenuActions.PAUSE, EngineActions.TOGGLE_CONSOLE,
                        EngineActions.DETACH_CONSOLE, EngineActions.RELOAD_TEXTURE, EngineActions.TOGGLE_FULLSCREEN)
                .onConflict(EConflictRule.SHARE, EngineActions.RELOAD_TEXTURE)
                // Taken by the system, or by Steam
                .forbid(key(GLFW_KEY_LEFT_SUPER), key(GLFW_KEY_RIGHT_SUPER), button(Gamepad.BUTTON_GUIDE));
        if (!console)
            inputs.onConflict(EConflictRule.SHARE, EngineActions.TOGGLE_CONSOLE, EngineActions.DETACH_CONSOLE);
    }

    // Previous is Shift and Tab, which presses Next too: a menu reads it first
    private static void RegisterMenuActions(InputsSection inputs) {
        inputs.action(MenuActions.UP, any(key(GLFW_KEY_UP), button(Gamepad.BUTTON_DPAD_UP),
                        stick(Gamepad.AXIS_LEFT_Y, InputGamepadAxis.NEGATIVE)))
                .action(MenuActions.DOWN, any(key(GLFW_KEY_DOWN), button(Gamepad.BUTTON_DPAD_DOWN),
                        stick(Gamepad.AXIS_LEFT_Y, InputGamepadAxis.POSITIVE)))
                .action(MenuActions.LEFT, any(key(GLFW_KEY_LEFT), button(Gamepad.BUTTON_DPAD_LEFT),
                        stick(Gamepad.AXIS_LEFT_X, InputGamepadAxis.NEGATIVE)))
                .action(MenuActions.RIGHT, any(key(GLFW_KEY_RIGHT), button(Gamepad.BUTTON_DPAD_RIGHT),
                        stick(Gamepad.AXIS_LEFT_X, InputGamepadAxis.POSITIVE)))
                .action(MenuActions.VALIDATE, any(key(GLFW_KEY_ENTER), key(GLFW_KEY_KP_ENTER), key(GLFW_KEY_SPACE),
                        button(Gamepad.BUTTON_SOUTH)))
                .action(MenuActions.BACK, any(key(GLFW_KEY_ESCAPE), button(Gamepad.BUTTON_EAST)))
                .action(MenuActions.PAUSE, any(key(GLFW_KEY_ESCAPE), button(Gamepad.BUTTON_START)))
                .action(MenuActions.NEXT, key(GLFW_KEY_TAB))
                .action(MenuActions.PREVIOUS, all(any(key(GLFW_KEY_LEFT_SHIFT), key(GLFW_KEY_RIGHT_SHIFT)),
                        key(GLFW_KEY_TAB)))
                .action(MenuActions.PREVIOUS_PAGE, any(key(GLFW_KEY_PAGE_UP), button(Gamepad.BUTTON_LEFT_SHOULDER)))
                .action(MenuActions.NEXT_PAGE, any(key(GLFW_KEY_PAGE_DOWN), button(Gamepad.BUTTON_RIGHT_SHOULDER)))
                // The keyboards of a Mac laptop have no Delete
                .action(MenuActions.CLEAR, any(key(GLFW_KEY_DELETE), key(GLFW_KEY_BACKSPACE), button(Gamepad.BUTTON_WEST)))
                .action(MenuActions.CLICK, mouse(GLFW_MOUSE_BUTTON_LEFT));
    }

    // Null without gain tree; read in the sources of the resources (logical path)
    private static JSONObject GainTree(Engine engine) {
        String path = engine.config().getGainTreePath();
        return path == null ? null : FileMethods.readJSONObject(engine.resources().sources(), path);
    }
}
