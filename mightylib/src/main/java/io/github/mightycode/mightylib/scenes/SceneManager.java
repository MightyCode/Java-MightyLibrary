package io.github.mightycode.mightylib.scenes;


import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.inputs.EngineActions;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.sounds.ISoundService;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import java.util.function.Supplier;

/**
 * The scene manager of the engine (SceneManager::new as ISceneManagerFactory): changes the scene of a context, keeps
 * the last image of the previous one while the next one loads, then its loading scene if that lasts, and runs the
 * commands of the engine in the main context.
 */
public final class SceneManager implements ISceneManager {
    private final SceneManagerInterface sceneInterface;
    private Scene currentScene;

    private final Context context;
    // The commands of the engine are run by the scenes of the main context only
    private final boolean runsCommands;
    private final Engine engine;
    private final ISoundService sound;
    // The batches loaded for the current scene: those unloaded with it, whatever getInvolvedBatch would answer then
    private String[] currentBatches = {};
    // The last scene whose loading ended (LifecycleHooks.sceneChanged), null before the first one
    private Scene lastRunningScene;
    // Shown while the current scene loads
    private final LastImage lastImage = new LastImage();

    // defaultLoadingScene: displayed while a scene loads, unless the scene overrides createLoadingScene
    // runsCommands: the main context, which runs the pending commands of the engine at each tick
    public SceneManager(Engine engine, Context context, boolean runsCommands, Supplier<TemplateSceneLoading> defaultLoadingScene) {
        this.context = context;
        this.engine = engine;
        sceneInterface = new SceneManagerInterface(engine.resources(), defaultLoadingScene);

        this.runsCommands = runsCommands;
        sound = engine.sound();
    }


    @Override
    public void init(Scene firstScene, String[] firstArguments){
        Logger.Info(Logger.CATEGORY_SCENES, "Init SceneManager");

        sceneInterface.setNewScene(firstScene, firstArguments);

        changeScene();
    }


    @Override
    public void update() {
        if (runsCommands)
            updateMain();

        if (sceneInterface.isWantingChange())
            changeScene();

        // MainLoop stops at the end of this tick
        if (sceneInterface.WantQuit)
            return;

        currentScene.updateByManager();
    }


    private void updateMain() {
        WindowContext mainWindow = context.getMainWindow();
        IInputManager mainInputManager = mainWindow.getInputManager();

        // Commands come from the console, the debug server or the game, never block here
        engine.commands().processPendingCommands();

        if (engine.config().getMode() == EEngineMode.DEBUG && mainInputManager.inputPressed(EngineActions.RELOAD_TEXTURE))
            engine.resources().reloadAllOfType(TextureData.class);
    }

    @Override
    public void display() {
        boolean wasLoading = currentScene.isWaitingForLoading();
        currentScene.displayByManager();

        // The new scene runs: the plugins are told once, with the last scene that ran in this context
        if (wasLoading && !currentScene.isWaitingForLoading()) {
            Scene previous = lastRunningScene;
            lastRunningScene = currentScene;
            engine.lifecycle().sceneChanged(context, previous, currentScene);
            if (runsCommands)
                ReplaysAccess.replays().sceneShown(engine.replays(), currentScene);
        }
    }


    @Override
    public void postUpdate() {
        currentScene.postUpdateByManager();
        if (runsCommands && sceneInterface.isWantingChange() && ReplaysAccess.replays().isLastTick(engine.replays())) {
            Logger.Info(Logger.CATEGORY_ENGINE, "Replays: the scene asks for " + sceneInterface.getNewScene().getClass()
                    .getSimpleName() + " at the end of its replay, which stays there");
            sceneInterface.setNewScene(null, new String[0]);
        }
    }

    private void changeScene() {
        Scene previousScene = currentScene;
        if (previousScene != null) {
            Logger.Info(Logger.CATEGORY_SCENES, "Unload scene " + previousScene.getClass().getName());
            previousScene.unloadByManager(lastImage);
            // Before its batches go; those its unload launched too
            sound.stopSoundsOf(previousScene);
            // A wait for an input the scene left without an end reads nothing for the next one
            InputsAccess.layers().endLayerFocuses(context.getMainWindow().getInputManager());
            // The button that validates "Play" does not act in the game
            InputsAccess.layers().hideHeld(context.getMainWindow().getInputManager());
        }

        // What the scene that ends counted
        AchievementsAccess.achievements().writeCounters(engine.achievements());

        // Assign the new scene
        // Before anything reads the save, the options or the random draws for it: a replay gives them back
        if (runsCommands)
            ReplaysAccess.replays().sceneChanging(engine.replays(), sceneInterface.getNewScene(),
                    sceneInterface.getChangeArgs());
        currentScene = sceneInterface.getNewScene();
        assert currentScene != null;
        // Its window is the main window of this context, whatever the view that made it
        currentScene.adopt(sceneInterface, context.getMainWindow());
        Logger.Info(Logger.CATEGORY_SCENES, "Init scene " + currentScene.getClass().getName());

        // Its arguments first: they may choose its batches
        currentScene.setArgs(sceneInterface.getChangeArgs());
        String[] previousBatches = currentBatches;
        currentBatches = currentScene.getInvolvedBatch().clone();
        for (String batch : currentBatches)
            engine.resources().loadBatch(batch);

        // After loadBatch: what the new scene shares with the previous or the preloaded one is never unloaded in
        // between (the GL elements of the batches, released at once, would be sent to the card again)
        if (previousScene != null) {
            for (String batch : previousBatches)
                engine.resources().unloadBatch(batch);
            previousScene.unloadScreenBatches();

            if (engine.glResources() != null && Logger.isEnabled(ELogLevel.DEBUG, Logger.CATEGORY_GL))
                Logger.Debug(Logger.CATEGORY_GL, "GL objects after the change of scene:\n"
                        + engine.glResources().objects().describeAll());
        }

        sceneInterface.cancelPreload();

        currentScene.initByManager(sceneInterface.getChangeArgs(), lastImage);

        sceneInterface.reset();
    }

    @Override
    public boolean isExitRequested() {
        return sceneInterface.WantQuit;
    }

    @Override
    public int getExitStatus() {
        return sceneInterface.ExitStatus;
    }

    @Override
    public Scene getCurrentScene() {
        return currentScene;
    }

    // A scene change is asked (by a command or a scene) and will be done at the beginning of the next tick
    @Override
    public boolean isSceneChangePending() {
        return sceneInterface.isWantingChange();
    }

    @Override
    public boolean isCurrentSceneLoading() {
        return currentScene != null && currentScene.isWaitingForLoading();
    }

    // The change is done at the beginning of the next tick
    @Override
    public void requestSceneChange(Scene scene, String[] args) {
        sceneInterface.setNewScene(scene, args);
    }

    // The program stops at the beginning of the next tick
    @Override
    public void requestExit(int status) {
        sceneInterface.exit(status);
    }
    // The context of this scene manager: its windows and its engine
    @Override
    public Context getContext() {
        return context;
    }

    // The current scene is unloaded, with the last image of the previous one if it was still loading; the resources are
    // freed by the engine at its end
    @Override
    public void unload(){
        Logger.Info(Logger.CATEGORY_SCENES, "Unload SceneManager");

        if (currentScene != null){
            Logger.Info(Logger.CATEGORY_SCENES, "Unload scene " + currentScene.getClass().getName());
            currentScene.unloadByManager(null);
            sound.stopSoundsOf(currentScene);
        }
        // The end of the engine or of its context: its window is still there
        lastImage.release();
    }

    // The context is closed while the engine goes on: what its scene loaded must not stay loaded
    @Override
    public void releaseSceneResources() {
        if (currentScene == null)
            return;

        for (String batch : currentBatches)
            engine.resources().unloadBatch(batch);
        currentScene.unloadScreenBatches();

        currentBatches = new String[0];
        currentScene = null;
    }
}
