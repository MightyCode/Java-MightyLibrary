package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.services.EngineServices;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * For the tests of the other packages: an engine without window, current on the thread of the test, whose sound service
 * is the one of a SoundBench (its files, its time, its gain tree: global > noise, music; full) that hears from the
 * origin with a view of 100 units, the sides as they are computed. The bench loads its files with the engine of the
 * thread before (BareEngineExtension).
 */
public final class SoundBenchEngine implements AutoCloseable {
    public static final String SHORT = SoundBench.SHORT;
    public static final String SECOND = SoundBench.SECOND;
    public static final String LONG = SoundBench.LONG;
    public static final String PLAIN = SoundBench.PLAIN;

    private final SoundBench bench;
    private final Engine engine;
    private final Runnable leave;

    public SoundBenchEngine(Path folder, int voices) throws IOException {
        this(folder, voices, music -> music);
    }

    // The music service of the engine is the one made from the one of the bench
    public SoundBenchEngine(Path folder, int voices, UnaryOperator<IMusicService> musicOfTheGame) throws IOException {
        this(folder, new SoundBench(folder.resolve("bench"), voices), musicOfTheGame);
    }

    // Its files are loaded one by one (loadNow)
    public static SoundBenchEngine unloaded(Path folder, int voices) throws IOException {
        return new SoundBenchEngine(folder, SoundBench.unloaded(folder.resolve("bench"), voices), music -> music);
    }

    private SoundBenchEngine(Path folder, SoundBench bench, UnaryOperator<IMusicService> musicOfTheGame)
            throws IOException {
        this.bench = bench;
        engine = HeadlessEngineTestAccess.startWithItsSound(new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "soundbench";
            }

            @Override
            public void register(EngineRegistry registry) {
                // The whole side, for the tests: the option of the player gives it to the service at the start
                registry.options().defaultValue(EngineOptionKeys.PAN_STRENGTH, 1f);
                registry.services().replace(EngineServices.SOUND, engine -> bench.service);
                registry.services().replace(EngineServices.MUSIC, engine -> musicOfTheGame.apply(bench.music));
            }
        }), Files.createDirectories(folder.resolve("engine")));
        assertNotNull(engine);
        leave = HeadlessEngineTestAccess.enter(engine);
        assertSame(bench.service, Engine.current().sound());
    }

    // With this described sound too (sounds/<name>.sound), drawn from the files of the bench
    public SoundBenchEngine(Path folder, int voices, String name, String description) throws IOException {
        this(Described(folder, name, description), voices);
    }

    private static Path Described(Path folder, String name, String description) throws IOException {
        SoundBench.describe(folder.resolve("bench"), name, description);
        return folder;
    }

    // A silent file sounds/<name>.wav of this folder
    public static void write(Path folder, String name, float seconds) throws IOException {
        SoundBench.write(folder, name, seconds);
    }

    // A streamed sound of this folder, before the engine is made: its duration and its loop, in seconds
    public static void writeTone(Path folder, String name, float seconds, float loopStart, float loopEnd)
            throws IOException {
        ToneDecoder.write(folder.resolve("bench"), name, seconds, loopStart, loopEnd);
    }

    // A music of this folder (sounds/<name>.music), before the engine is made
    public static void writeMusic(Path folder, String name, String json) throws IOException {
        SoundBench.compose(folder.resolve("bench"), name, json);
    }

    // A stream made by the code, that never ends
    public void addEndless(String name) throws InterruptedException {
        bench.addEndless(name);
    }

    public ISoundService service() {
        return bench.service;
    }

    public SoundData data(String name) {
        return bench.data(name);
    }

    // Loaded by the next loadNow
    public void askFor(String name) {
        bench.askFor(name);
    }

    public void loadNow(String name) throws InterruptedException {
        bench.loadNow(name);
    }

    public void unloadNow(String name) throws InterruptedException {
        bench.unloadNow(name);
    }

    public void tick(float seconds) {
        bench.tick(seconds);
    }

    // What the output was told of the voice
    public float volume(int voice) {
        return bench.device.volumes[voice];
    }

    public float pan(int voice) {
        return bench.device.pans[voice];
    }

    public float pitch(int voice) {
        return bench.device.pitches[voice];
    }

    // The voices given since the start
    public int plays() {
        return bench.device.plays;
    }

    public int problems() {
        return bench.problems.size();
    }

    @Override
    public void close() {
        leave.run();
        assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine));
        bench.close();
    }
}
