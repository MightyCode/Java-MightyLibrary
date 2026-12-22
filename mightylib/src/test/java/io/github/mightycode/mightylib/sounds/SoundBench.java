package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// A sound service on the device without output, whose time is the one the test gives, with silent files of known
// durations: "short" (0.5 s), "second" (1 s), "long" (10 s). The gain tree: global 0.7 > noise 0.7, music
final class SoundBench implements AutoCloseable {
    static final String SHORT = "short";
    static final String SECOND = "second";
    static final String LONG = "long";

    final RecordingSoundDevice device = new RecordingSoundDevice();
    final Resources resources;
    final SoundService service;
    // What the sounds launched now belong to
    Object owner = "scene";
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
        resources = new Resources(method, 2, LoaderTestAccess.sources(folder),
                List.of(new SoundLoader()));
        service = new SoundService(resources, gainTree(), device, voices, () -> owner);
        resources.setSoundBuffers(new ISoundBuffers() {
            @Override
            public int createBuffer(SoundLoadInfo info) {
                return service.createBuffer(info);
            }

            @Override
            public void deleteBuffer(int bufferId) {
                service.deleteBuffer(bufferId);
            }
        });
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

    void loadNow(String name) throws InterruptedException {
        resources.reference(SoundData.class, name, "test");
        pump();
    }

    void unloadNow(String name) throws InterruptedException {
        resources.release(SoundData.class, name, "test");
        pump();
    }

    static JSONObject gainTree() throws IOException {
        return new JSONObject(Files.readString(TestFiles.path("sounds/sounds.gaintree")));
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

    SoundData data(String name) {
        return resources.getResource(SoundData.class, name);
    }

    // Settings under no node: the volume heard is the one of the settings
    static SoundSettings settings(String name) {
        return new SoundSettings(name).node(null);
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
        service.tick(gamePaused, seconds);
    }

    @Override
    public void close() {
        Logger.RemoveListener(listener);
    }
}
