package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// The scene of a stack without window nor engine: its resources are loaded when the test says so
final class FakeScreenHost implements IScreenHost {
    final IInputManager inputs;
    final Clock clock;
    final Identifier pause;
    // Loaded and not unloaded, in the order they were asked
    final List<String> batches = new ArrayList<>();
    boolean resourcesLoaded = true, focused = true;
    final Map<Object, Integer> waiting = new HashMap<>();
    // Those that nobody held any more at some point
    final List<String> dropped = new ArrayList<>();
    float realSeconds = 0.1f;
    ScreenRegistry registry = new ScreenRegistry();

    FakeScreenHost(IInputManager inputs) {
        this(inputs, MainUtilsAccess.time().create(() -> 0L, 1 / 60f).game(), "main");
    }

    FakeScreenHost(IInputManager inputs, Clock clock, String context) {
        this.inputs = inputs;
        this.clock = clock;
        pause = SceneHost.PauseName(context, context.equals("main"));
    }

    @Override
    public IView view() { throw new IllegalStateException("No scene here"); }

    @Override
    public IInputManager inputs() { return inputs; }

    @Override
    public Clock clock() { return clock; }

    @Override
    public float realSeconds() { return realSeconds; }

    @Override
    public float tickFraction() { return 1; }

    @Override
    public ScreenRegistry registry() { return registry; }

    @Override
    public Identifier pauseName() { return pause; }

    @Override
    public boolean isFocused() { return focused; }

    @Override
    public void loadBatch(String batch) { batches.add(batch); }

    @Override
    public void unloadBatch(String batch) {
        batches.remove(batch);
        if (!batches.contains(batch))
            dropped.add(batch);
    }

    @Override
    public boolean areResourcesLoaded() { return resourcesLoaded; }

    @Override
    public Map<Object, Integer> waitingElements() { return Map.copyOf(waiting); }

    @Override
    public Camera2D createCamera(boolean inUnits) { return null; }

    @Override
    public void closeWindowsOf(Screen screen) {}
}
