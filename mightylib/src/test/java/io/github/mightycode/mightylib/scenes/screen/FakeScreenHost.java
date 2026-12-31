package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// The scene of a stack without window nor engine: its batches are ready when the test says so
final class FakeScreenHost implements IScreenHost {
    final IInputManager inputs;
    final Clock clock;
    final Identifier pause;
    // Loaded and not unloaded, in the order they were asked
    final List<String> batches = new ArrayList<>();
    // Asked and still loading
    final Set<String> loading = new HashSet<>();
    boolean focused = true, cursorShown, sceneChangePending;
    final Map<Object, Integer> waiting = new HashMap<>();
    // Those that nobody held any more at some point
    final List<String> dropped = new ArrayList<>();
    // The sounds by name, and the names of those played, in order
    final Map<String, SoundData> sounds = new HashMap<>();
    final List<String> played = new ArrayList<>();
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
    public boolean isSceneChangePending() { return sceneChangePending; }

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
    public boolean isBatchReady(String batch) { return batches.contains(batch) && !loading.contains(batch); }

    @Override
    public Map<Object, Integer> waitingElements() { return Map.copyOf(waiting); }

    @Override
    public SoundData findSound(String name) { return sounds.get(name); }

    @Override
    public void playSound(SoundData sound) { played.add(sound.getDataName()); }

    @Override
    public void showCursor(boolean shown) { cursorShown = shown; }

    @Override
    public Camera2D createCamera(boolean inUnits) { return null; }

    @Override
    public void closeWindowsOf(Screen screen) {}
}
