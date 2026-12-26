package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

import java.util.Locale;

// The scene, asked at each call: its window is known once its scene manager has adopted it
final class SceneHost implements IScreenHost {
    private static final String MAIN = "main";

    private final Scene scene;

    SceneHost(Scene scene) {
        this.scene = scene;
    }

    @Override
    public IView view() { return scene; }

    @Override
    public IInputManager inputs() { return scene.inputs(); }

    @Override
    public Clock clock() { return scene.engine().time().game(); }

    @Override
    public float realSeconds() { return scene.engine().time().realDeltaTime(); }

    @Override
    public float tickFraction() { return scene.engine().time().tickFraction(); }

    @Override
    public ScreenRegistry registry() { return scene.engine().screens(); }

    @Override
    public Identifier pauseName() {
        Context context = scene.context().getContext();
        return PauseName(context.getName(), context.isMain());
    }

    // The names of the contexts are free texts, all different: two of them never give the same pause
    static Identifier PauseName(String context, boolean main) {
        String path = MAIN;
        if (!main) {
            path = context.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
            if (!path.equals(context) || path.equals(MAIN))
                path += "-" + Integer.toHexString(context.hashCode());
        }
        return Identifier.of(Identifier.ENGINE_NAMESPACE, "screens/" + path);
    }

    @Override
    public boolean isFocused() { return scene.context().getContext().isFocused(); }

    @Override
    public void loadBatch(String batch) { scene.engine().resources().loadBatch(batch); }

    @Override
    public void unloadBatch(String batch) { scene.engine().resources().unloadBatch(batch); }

    @Override
    public boolean areResourcesLoaded() { return scene.engine().resources().finishedCurrentLoading(); }

    @Override
    public boolean areElementsLoaded() { return !scene.engine().glResources().hasElementsToLoad(); }

    @Override
    public Camera2D createCamera(boolean inUnits) {
        Camera2D camera = new Camera2D(scene.context().getWindow().getInfo(), new Vector2f(0, 0));
        if (inUnits)
            camera.setPixelsPerUnit(scene.engine().config().getPixelsPerUnit());
        return camera;
    }

    @Override
    public void closeWindowsOf(Screen screen) { scene.context().getContext().closeWindowsOpenedBy(screen); }
}
