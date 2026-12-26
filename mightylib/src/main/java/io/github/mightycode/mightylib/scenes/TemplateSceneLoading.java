package io.github.mightycode.mightylib.scenes;

import io.github.mightycode.mightylib.utils.LoadingElement;

import java.util.ArrayList;

/**
 * A scene displayed while another one loads (Scene.createLoadingScene, or the default loading scene of the game).
 * It is launched and updated at once, without loading scene itself, and displayed only once the loading lasts longer
 * than its delay: the last image of the previous scene stays until then. Its hooks are the ones of Scene; it lasts
 * until the resources of the loaded scene and the elements added with addElementToLoad are loaded.
 */
public abstract class TemplateSceneLoading extends Scene {
    private final ArrayList<LoadingElement> elementToLoad;
    // Null: those of the configuration
    private Float loadingScreenDelay;
    private Float loadingScreenMinimumTime;

    public TemplateSceneLoading() {
        super();

        elementToLoad = new ArrayList<>();
    }

    // A loading scene is launched at once, it has no loading scene itself
    @Override
    protected final TemplateSceneLoading createLoadingScene(String[] args) {
        return null;
    }

    /**
     * The seconds of loading before this scene is displayed, instead of EngineConfig.setLoadingScreenDelay: 0 to
     * display it at once.
     * @throws IllegalArgumentException for a negative time
     */
    public final void setLoadingScreenDelay(float seconds) {
        loadingScreenDelay = Checked("delay", seconds);
    }

    /**
     * The seconds this scene stays at least once displayed, instead of EngineConfig.setLoadingScreenMinimumTime.
     * @throws IllegalArgumentException for a negative time
     */
    public final void setLoadingScreenMinimumTime(float seconds) {
        loadingScreenMinimumTime = Checked("minimum time", seconds);
    }

    private static float Checked(String what, float seconds) {
        if (!(seconds >= 0))
            throw new IllegalArgumentException("The " + what + " of a loading scene can't be negative: " + seconds);
        return seconds;
    }

    final float loadingScreenDelay() {
        return loadingScreenDelay != null ? loadingScreenDelay : engine().config().getLoadingScreenDelay();
    }

    final float loadingScreenMinimumTime() {
        return loadingScreenMinimumTime != null ? loadingScreenMinimumTime
                : engine().config().getLoadingScreenMinimumTime();
    }

    public final void addElementToLoad(LoadingElement element) {
        elementToLoad.add(element);
    }

    public final boolean isFinished() {
        for (LoadingElement element : elementToLoad) {
            if (!element.isLoaded()) {
                return false;
            }
        }

        return resources().finishedCurrentLoading();
    }
}
