package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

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
    public boolean isSceneChangePending() {
        return scene.context().getContext().getSceneManager().isSceneChangePending();
    }

    @Override
    public boolean isFocused() { return scene.context().getContext().isFocused(); }

    @Override
    public void loadBatch(String batch) { scene.engine().resources().loadBatch(batch); }

    @Override
    public void unloadBatch(String batch) { scene.engine().resources().unloadBatch(batch); }

    @Override
    public boolean isBatchReady(String batch) { return scene.engine().resources().isBatchReady(batch); }

    @Override
    public Map<Object, Integer> waitingElements() {
        Map<Object, Integer> waiting = new HashMap<>();
        for (GLElement element : scene.engine().glResources().elementsToLoad())
            waiting.put(element, element.getNumberUrgentReference());
        return waiting;
    }

    @Override
    public SoundData findSound(String name) {
        Resources resources = scene.engine().resources();
        return resources.isExistingResource(SoundData.class, name)
                ? resources.getResource(SoundData.class, name) : null;
    }

    @Override
    public void playSound(SoundData sound) { scene.engine().sound().playOnce(sound); }

    @Override
    public void showCursor(boolean shown) {
        MouseManager mouse = scene.context().getMouseManager();
        if (shown)
            mouse.requestCursor(this);
        else
            mouse.releaseCursor(this);
    }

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
