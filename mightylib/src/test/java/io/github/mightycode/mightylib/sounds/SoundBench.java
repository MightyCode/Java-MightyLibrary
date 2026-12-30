package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.MusicLoader;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;
import org.json.JSONObject;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

// A sound service on the device without output, whose time is the one the test gives, with silent files of known
// durations: "short" (0.5 s), "second" (1 s), "long" (10 s). The gain tree: global 0.7 > noise 0.7, music; full 1
final class SoundBench implements AutoCloseable {
    static final String SHORT = "short";
    static final String SECOND = "second";
    static final String LONG = "long";
    // A node beside the tree of the project, whose gain is 1. The JSON has no order of its own: with this name, global
    // stays the first root, so the default node
    static final String PLAIN = "full";
    // Of the draws of the variants
    private static final long SEED = 7;
    final SeededRandom random = new SeededRandom(SEED);
    // Of a listener without camera, in units
    static final float VIEW_WIDTH = 100;

    final RecordingSoundDevice device = new RecordingSoundDevice();
    // Of the .tone files (ToneDecoder.write), before the bench is made or before a reload
    final ToneDecoder tones = new ToneDecoder();
    final Resources resources;
    final SoundService service;
    // Played by the service, ticked before it as in the engine
    final MusicService music;
    // What the sounds launched now belong to
    Object owner = "scene";
    // The 2D camera of each owner, none for the others
    final Map<Object, Camera2D> cameras = new HashMap<>();
    // The time of the game is paused now: the next tick sees it (tick sets it too)
    boolean gamePaused;
    // A window has the focus
    boolean focused = true;
    // The WARNING and ERROR lines of the sound
    final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().compareTo(ELogLevel.WARNING) >= 0 && Logger.CATEGORY_SOUND.equals(entry.category()))
            problems.add(entry);
    };

    // Every sound loaded
    SoundBench(Path folder, int voices) throws IOException {
        this(folder, voices, new Resources.AllResourcesMethod());
        resources.load();
    }

    // The sounds are loaded once referenced (loadNow)
    static SoundBench unloaded(Path folder, int voices) throws IOException {
        return new SoundBench(folder, voices, new Resources.BatchResourcesMethod("none"));
    }

    private SoundBench(Path folder, int voices, Resources.LoadingMethod method) throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        Logger.AddListener(listener);

        write(folder, SHORT, 0.5f);
        write(folder, SECOND, 1);
        write(folder, LONG, 10);
        SoundLoader loader = new SoundLoader();
        loader.addDecoder(tones);
        resources = new Resources(method, 2, LoaderTestAccess.sources(folder),
                List.of(loader, new MusicLoader()));
        service = new SoundService(resources, gainTree(), device, voices, () -> owner, () -> gamePaused,
                () -> focused, cameras::get, () -> VIEW_WIDTH, random);
        music = new MusicService(service, resources);
        resources.setSoundBuffers(service);
        resources.init();
    }

    // The loadings and unloadings asked are done
    void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + 10_000;
        do {
            if (System.currentTimeMillis() > end)
                throw new AssertionError("Resources still loading");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        } while (!resources.finishedCurrentLoading());
        MainThreadTestAccess.processAll();
    }

    // Loaded by the next pump
    void askFor(String name) {
        resources.reference(SoundData.class, name, "test");
    }

    void loadNow(String name) throws InterruptedException {
        askFor(name);
        pump();
    }

    void unloadNow(String name) throws InterruptedException {
        resources.release(SoundData.class, name, "test");
        pump();
    }

    // 480 x 270 virtual pixels at 16 pixels per unit: a view of 30 units
    Camera2D camera(Object owner, float centerX, float centerY) {
        try {
            Constructor<WindowInfo> constructor = WindowInfo.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            WindowInfo info = constructor.newInstance();
            info.getVirtualSizeRef().set(480, 270);
            Camera2D camera = new Camera2D(info, new Vector2f());
            camera.setPixelsPerUnit(16);
            camera.setViewCenter(centerX, centerY);
            cameras.put(owner, camera);
            return camera;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static JSONObject gainTree() throws IOException {
        return new JSONObject(Files.readString(TestFiles.path("sounds/sounds.gaintree")))
                .put(PLAIN, new JSONObject().put("value", 1));
    }

    // A silent WAV: mono, 16 bits, 8000 Hz
    static void write(Path folder, String name, float seconds) throws IOException {
        int rate = 8000;
        int bytes = Math.round(seconds * rate) * Short.BYTES;
        ByteBuffer wav = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + bytes);
        wav.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate * Short.BYTES).putShort((short) Short.BYTES).putShort((short) 16);
        wav.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes);
        Files.createDirectories(folder.resolve("sounds"));
        Files.write(folder.resolve("sounds/" + name + ".wav"), wav.array());
    }

    // A sound drawn from others (.sound), before the bench is made or before a reload
    static void describe(Path folder, String name, String json) throws IOException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/" + name + ".sound"), json);
    }

    // A music (.music), before the bench is made or before a reload
    static void compose(Path folder, String name, String json) throws IOException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/" + name + ".music"), json);
    }

    MusicData music(String name) {
        return resources.getResource(MusicData.class, name);
    }

    // A stream made by the code, that never ends
    SoundData addEndless(String name) throws InterruptedException {
        SoundData data = new SoundData(name, null);
        data.setStreamSource(new ToneSource(1, 1000, 1000).endless());
        data.setPreloaded();
        resources.addPreLoadedResource(data);
        pump();
        return data;
    }

    void reload(String name) throws InterruptedException {
        resources.reload(data(name));
        pump();
    }

    SoundData data(String name) {
        return resources.getResource(SoundData.class, name);
    }

    // Settings under a node of gain 1: the volume heard is the one of the settings
    static SoundSettings settings(String name) {
        return new SoundSettings(name).node(PLAIN);
    }

    static SoundSettings loop(float volume) {
        return settings(LONG).loop().volume(volume);
    }

    List<ISound> play(int count, SoundSettings settings) {
        List<ISound> sounds = new ArrayList<>();
        for (int i = 0; i < count; ++i)
            sounds.add(service.play(settings));
        return sounds;
    }

    void tick(float seconds) {
        tick(false, seconds);
    }

    void tick(boolean gamePaused, float seconds) {
        this.gamePaused = gamePaused;
        music.tick(seconds);
        service.tick(gamePaused, seconds);
    }

    @Override
    public void close() {
        Logger.RemoveListener(listener);
    }
}
