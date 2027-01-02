package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.utils.enginecommand.CommandRegistry;

public final class ListGeneralCommand {
    private ListGeneralCommand() {}

    /**
     * The general commands, registered by the plugin of the engine (the engine owns them).
     * @param cheatCommand the command "cheats on|off" (the build allows the cheats and the game wants the command)
     */
    public static void addCommands(CommandRegistry registry, boolean cheatCommand){
        registry.register(new ReloadGenCom());
        registry.register(new WatchGenCom());
        registry.register(new HelpGenCom());
        registry.register(new ExitGenCom());
        registry.register(new ChangeSoundGainCom());
        registry.register(new SoundsGenCom());
        registry.register(new MusicGenCom());
        registry.register(new ServicesGenCom());
        registry.register(new EnginesGenCom());
        registry.register(new PhysicsGenCom());
        registry.register(new TimeGenCom());
        registry.register(new RandomGenCom());
        registry.register(new ReplayGenCom());
        registry.register(new SchedulerGenCom());
        registry.register(new EntitiesGenCom());
        registry.register(new CombatGenCom());
        registry.register(new LuaGenCom());
        registry.register(new AnimGenCom());
        registry.register(new OptionGenCom());
        registry.register(new AchievementGenCom());
        registry.register(new TweakGenCom());
        registry.register(new WebGenCom());
        registry.register(new ShadersGenCom());
        registry.register(new ColorSpaceGenCom());
        registry.register(new LightGenCom());
        registry.register(new ScreenEffectsGenCom());
        registry.register(new CutoutGenCom());
        registry.register(new ParticlesGenCom());
        registry.register(new StatsGenCom());
        registry.register(new ProblemsGenCom());
        registry.register(new LogGenCom());
        registry.register(new PlayerDataGenCom());
        registry.register(new SavesGenCom());
        registry.register(new ScreenshotGenCom());
        registry.register(new SceneGenCom());
        registry.register(new ScreenGenCom());
        registry.register(new GLGenCom());
        registry.register(new TextureUploadGenCom());
        registry.register(new SVGGenCom());
        registry.register(new SVGTimeGenCom());
        registry.register(new MapGenCom());
        registry.register(new BatchGenCom());
        registry.register(new DebugDrawGenCom());
        registry.register(new ResourcesGenCom());
        registry.register(new InputGenCom());
        registry.register(new GamepadGenCom());
        registry.register(new CameraGenCom());
        registry.register(new MonitorsGenCom());
        registry.register(new WindowsGenCom());
        registry.register(new WindowGenCom());
        registry.register(new WaitGenCom());
        registry.register(new ExecGenCom());
        registry.register(new ConsoleGenCom());
        registry.register(new AsGenCom());
        registry.register(new CompleteGenCom());

        if (cheatCommand)
            registry.register(new CheatsGenCom());
    }

    // Identifier of a general command
    static Identifier Id(String path) {
        return Identifier.of(Identifier.ENGINE_NAMESPACE, path);
    }

    // The scenes of the context targeted by the commands (see Engine.targetWindow)
    static ISceneManager targetScenes() {
        return Views.engine().targetContext().getSceneManager();
    }
}
