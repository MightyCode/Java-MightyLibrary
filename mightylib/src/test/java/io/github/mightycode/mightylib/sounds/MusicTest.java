package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceWatcher;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.MusicReader;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A music as a resource: its builder and its file (.music), what is refused and where, and the sounds of its layers,
 * registered, loaded, released and reloaded with it, always streamed.
 */
@ExtendWith(BareEngineExtension.class)
class MusicTest {
    private static final String LAYERS = "\"layers\": [{\"name\": \"base\", \"sound\": \"base\"},"
            + " {\"name\": \"drums\", \"sound\": \"drums\"}]";

    @TempDir
    Path folder;

    private SoundBench bench;
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
        if (bench != null)
            bench.close();
    }

    // The WARNING and ERROR lines
    private List<String> problems() {
        return logs.stream().filter(entry -> entry.level().compareTo(ELogLevel.WARNING) >= 0).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private void open() throws IOException {
        ToneDecoder.write(folder, "base", 20, 5, 15);
        ToneDecoder.write(folder, "drums", 20, 0, 20);
        bench = SoundBench.unloaded(folder, 6);
    }

    // The file alone, its sounds not looked for
    private Music read(String json) throws IOException {
        if (bench == null)
            open();
        compose(folder, "read", json);
        MusicData data = new MusicData("read", "sounds/read.music");
        new MusicReader().read(data, bench.resources);
        return data.music();
    }

    private void refused(String place, String json) {
        String message = assertThrows(ResourceException.class, () -> read(json)).getMessage();
        assertTrue(message.startsWith("sounds/read.music: " + place + ": "), message);
    }

    private MusicData load(String name) throws InterruptedException {
        bench.resources.reference(MusicData.class, name, "test");
        bench.pump();
        return bench.music(name);
    }

    private void release(String name) throws InterruptedException {
        bench.resources.release(MusicData.class, name, "test");
        bench.pump();
    }

    // ---- The description ----

    @Test
    void everyFieldIsRead() throws IOException {
        Music music = read("{" + LAYERS + ", \"mixes\": {\"fight\": {\"base\": 1, \"drums\": 0.8},"
                + " \"calm\": {\"base\": 0.5}, \"none\": {}}, \"mix\": \"calm\", \"volume\": 0.7, \"node\": \"noise\","
                + " \"loop\": false, \"fade\": 2, \"mixFade\": 0.25, \"bpm\": 96, \"firstBeat\": 0.1}");
        Music built = Music.builder().layer("base", "base").layer("drums", "drums").mix("calm", "base", 0.5f)
                .mix("fight", "base", 1).mix("fight", "drums", 0.8f).mix("none").startMix("calm").volume(0.7f)
                .node("noise").loop(false).fade(2).mixFade(0.25f).bpm(96).firstBeat(0.1f).build();
        for (Music made : List.of(music, built)) {
            assertEquals(List.of("base", "drums"),
                    made.layers().stream().map(Music.Layer::name).collect(Collectors.toList()));
            assertEquals("drums", made.layers().get(1).sound());
            assertNull(made.layers().get(1).source());
            assertEquals(1, made.layerIndex("drums"));
            assertEquals(-1, made.layerIndex("bass"));
            assertEquals(List.of("calm", "fight", "none"), made.mixes());
            assertEquals("calm", made.startMix());
            assertEquals(0.5f, made.mixVolume("calm", 0));
            assertEquals(0, made.mixVolume("calm", 1));
            assertEquals(0.8f, made.mixVolume("fight", 1));
            assertEquals(0, made.mixVolume("none", 0));
            assertTrue(made.hasMix("none"));
            assertFalse(made.hasMix("boss"));
            assertThrows(IllegalArgumentException.class, () -> made.mixVolume("boss", 0));
            assertEquals(0.7f, made.volume());
            assertEquals("noise", made.node());
            assertFalse(made.isLooping());
            assertEquals(2, made.fade());
            assertEquals(0.25f, made.mixFade());
            assertEquals(96, made.bpm());
            assertEquals(0.1f, made.firstBeat());
        }
        assertEquals(List.of(), problems());
    }

    @Test
    void theLayersAreEnough() throws IOException {
        Music music = read("{" + LAYERS + "}");
        assertEquals(List.of(), music.mixes());
        assertNull(music.startMix());
        assertEquals(1, music.mixVolume(null, 1));
        assertEquals(1, music.volume());
        assertNull(music.node());
        assertTrue(music.isLooping());
        assertEquals(1, music.fade());
        assertEquals(0.5f, music.mixFade());
        assertEquals(0, music.bpm());
        assertEquals(0, music.firstBeat());
    }

    @Test
    void aRefusalNamesItsPlace() throws IOException {
        open();
        refused("layers", "{}");
        refused("layers", "{\"layers\": []}");
        refused("layers[0]", "{\"layers\": [\"base\"]}");
        refused("layers[0].name", "{\"layers\": [{\"sound\": \"base\"}]}");
        refused("layers[0].sound", "{\"layers\": [{\"name\": \"base\"}]}");
        refused("layers[1].name", "{\"layers\": [{\"name\": \"a\", \"sound\": \"base\"},"
                + " {\"name\": \"a\", \"sound\": \"drums\"}]}");
        String mixes = "{" + LAYERS + ", \"mix\": \"a\", \"mixes\": ";
        refused("mixes", mixes + "[]}");
        refused("mixes.a", mixes + "{\"a\": 1}}");
        refused("mixes.a.bass", mixes + "{\"a\": {\"bass\": 1}}}");
        refused("mixes.a.base", mixes + "{\"a\": {\"base\": -1}}}");
        refused("mix", mixes + "{\"b\": {}}}");
        refused("mix", "{" + LAYERS + ", \"mixes\": {\"a\": {}}}");
        refused("mix", "{" + LAYERS + ", \"mix\": \"a\"}");
        for (String field : List.of("\"volume\": -1", "\"node\": 3", "\"loop\": 1", "\"fade\": \"slow\"",
                "\"mixFade\": -0.1", "\"bpm\": 0", "\"firstBeat\": -1"))
            refused(field.substring(1, field.indexOf('"', 1)), "{" + LAYERS + ", " + field + "}");
        String message = assertThrows(ResourceException.class, () -> read("music")).getMessage();
        assertTrue(message.contains("not a JSON object"), message);
    }

    @Test
    void anUnknownFieldIsTold() throws IOException {
        read("{\"layers\": [{\"name\": \"base\", \"sound\": \"base\", \"volume\": 1}], \"tempo\": 96}");
        assertEquals(List.of("sounds/read.music: layers[0].volume: unknown field, ignored",
                "sounds/read.music: tempo: unknown field, ignored"), problems().stream().sorted()
                .collect(Collectors.toList()));
    }

    @Test
    void theBuilderRefusesWhatMeansNothing() {
        for (Consumer<Music.Builder> wrong : List.<Consumer<Music.Builder>>of(
                music -> music.layer("", "base"), music -> music.layer("base", ""),
                music -> music.layer("base", "base").layer("base", "drums"), music -> music.mix(""),
                music -> music.mix("a", "base", Float.NaN), music -> music.startMix(""),
                music -> music.volume(-1), music -> music.fade(Float.POSITIVE_INFINITY),
                music -> music.mixFade(-1), music -> music.bpm(0), music -> music.firstBeat(-1)))
            assertThrows(IllegalArgumentException.class, () -> wrong.accept(Music.builder()));
        for (Consumer<Music.Builder> wrong : List.<Consumer<Music.Builder>>of(
                music -> {}, music -> music.layer("base", "base").mix("a", "drums", 1).startMix("a"),
                music -> music.layer("base", "base").mix("a"),
                music -> music.layer("base", "base").mix("a").startMix("b"),
                music -> music.layer("base", "base").startMix("b"))) {
            Music.Builder builder = Music.builder();
            wrong.accept(builder);
            assertThrows(IllegalStateException.class, builder::build);
        }
    }

    // ---- The sounds of its layers ----

    @Test
    void itsLayersComeAndGoWithIt() throws Exception {
        compose(folder, "cave", "{" + LAYERS + "}");
        open();
        MusicData cave = load("cave");
        assertTrue(cave.isLoaded());
        assertEquals(20, cave.duration());
        assertEquals(2, cave.layers().size());
        for (SoundData layer : cave.layers()) {
            assertTrue(layer.isLoaded());
            assertTrue(layer.isStreamed());
        }
        assertEquals(5, cave.layers().get(0).loopStart());
        assertFalse(bench.data("base").isLoaded(), "the sound of the same file is another data");
        assertEquals(2, bench.service.getKeptStreams());

        // The sound of the same file, on its own
        bench.loadNow("base");
        assertEquals(3, bench.service.getKeptStreams());
        List<SoundData> layers = cave.layers();
        release("cave");
        assertFalse(cave.isLoaded());
        assertNull(cave.music());
        assertEquals(List.of(), cave.layers());
        assertFalse(layers.get(0).isLoaded());
        assertTrue(bench.data("base").isLoaded());
        assertEquals(1, bench.service.getKeptStreams());

        load("cave");
        assertSame(layers.get(0), cave.layers().get(0), "one data by layer, whatever the loadings");
        assertEquals(List.of(), problems());
    }

    @Test
    void aShortOrDecodedFileIsStreamedToo() throws Exception {
        ToneDecoder.write(folder, "bell", 0.5f, 0, 0.5f);
        compose(folder, "bells", "{\"layers\": [{\"name\": \"a\", \"sound\": \"bell\"}]}");
        compose(folder, "wav", "{\"layers\": [{\"name\": \"a\", \"sound\": \"short\"},"
                + " {\"name\": \"b\", \"sound\": \"short\"}]}");
        open();
        assertTrue(load("bells").layers().get(0).isStreamed());
        MusicData wav = load("wav");
        assertTrue(wav.layers().get(0).isStreamed());
        assertSame(wav.layers().get(0), wav.layers().get(1), "the same sound twice");
        assertEquals(0.5f, wav.duration());
        assertEquals(8000, wav.layers().get(0).sampleRate());
        assertEquals(8000, wav.layers().get(0).estimatedCpuBytes());
        ISoundGroup group = bench.service.playTogether(new SoundGroupSettings().sound(wav.layers().get(0))
                .sound(wav.layers().get(1)));
        bench.tick(0.01f);
        assertEquals(ESoundState.PLAYING, group.state());
        group.stop();
        release("wav");
        release("bells");
        assertEquals(0, bench.service.getKeptStreams());
        assertEquals(List.of(), problems());
    }

    @Test
    void layersOfAnotherLengthAreTold() throws Exception {
        ToneDecoder.write(folder, "less", 18, 0, 18);
        ToneDecoder.write(folder, "more", 21, 0, 21);
        compose(folder, "cave", "{\"layers\": [{\"name\": \"a\", \"sound\": \"base\"},"
                + " {\"name\": \"b\", \"sound\": \"less\"}, {\"name\": \"c\", \"sound\": \"more\"}]}");
        open();
        assertTrue(load("cave").isLoaded());
        assertEquals(20, bench.music("cave").duration());
        assertEquals(2, problems().size());
        assertTrue(problems().get(0).contains("the layer b lasts 18.0 s"), problems().get(0));
        assertTrue(problems().get(0).endsWith("completed by silence"), problems().get(0));
        assertTrue(problems().get(1).contains("the layer c"), problems().get(1));
        assertTrue(problems().get(1).endsWith("cut"), problems().get(1));
    }

    // The music fails, and nothing of it stays loaded
    private void fails(String sound, String expected) throws Exception {
        logs.clear();
        compose(folder, "wrong", "{\"layers\": [{\"name\": \"a\", \"sound\": \"base\"},"
                + " {\"name\": \"b\", \"sound\": \"" + sound + "\"}]}");
        open();
        MusicData wrong = load("wrong");
        assertTrue(wrong.hasFailed());
        assertEquals(0, bench.service.getKeptStreams());
        assertEquals(List.of(), wrong.layers());
        assertTrue(problems().stream().anyMatch(line -> line.contains(expected)), problems().toString());
        bench.close();
    }

    @Test
    void aLayerThatCannotFollowFailsTheMusic() throws Exception {
        describe(folder, "drawn", "{\"variants\": [\"base\"]}");
        ToneDecoder.write(folder, "broken", "20 0");
        fails("nothing", "layers[1]: no sound nothing");
        fails("drawn", "layers[1]: drawn is a description");
        fails("long", "the layer b has a sample rate of 8000, not 1000 as the first one, a");
        fails("broken", "the sound of the layer b, wrong/broken, failed to load");
    }

    // Nothing to compare it with
    @Test
    void theOnlyLayerThatFailsFailsTheMusic() throws Exception {
        ToneDecoder.write(folder, "broken", "20 0");
        compose(folder, "alone", "{\"layers\": [{\"name\": \"a\", \"sound\": \"broken\"}]}");
        compose(folder, "both", "{\"layers\": [{\"name\": \"a\", \"sound\": \"broken\"},"
                + " {\"name\": \"b\", \"sound\": \"broken\"}]}");
        open();
        for (String name : List.of("alone", "both")) {
            MusicData music = load(name);
            assertTrue(music.hasFailed());
            assertFalse(music.isLoaded());
            assertEquals(List.of(), music.layers());
        }
        // Read again once its sound is repaired
        ToneDecoder.write(folder, "broken", 20, 0, 20);
        bench.resources.reload(bench.music("alone"));
        bench.pump();
        assertTrue(bench.music("alone").isLoaded());
        assertEquals(20, bench.music("alone").duration());
    }

    // Its sound repaired while the game runs, the description untouched
    @Test
    void theRepairedSoundOfALayerRelaunchesTheMusic() throws Exception {
        ToneDecoder.write(folder, "broken", "20 0");
        compose(folder, "alone", "{\"layers\": [{\"name\": \"a\", \"sound\": \"broken\"}]}");
        open();
        MusicData music = load("alone");
        assertTrue(music.hasFailed());

        ResourceWatcher watcher = bench.resources.watcher();
        watcher.configure(ResourceWatcher.Mode.POLLING, 50);
        watcher.watchType(MusicData.class);
        try {
            // Its files are known to the watcher
            Thread.sleep(1500);
            ToneDecoder.write(folder, "broken", 20, 0, 20);
            long end = System.currentTimeMillis() + 10_000;
            while (!music.isLoaded() && System.currentTimeMillis() < end) {
                bench.pump();
                Thread.sleep(10);
            }
        } finally {
            watcher.stop();
        }
        assertTrue(music.isLoaded());
        assertEquals(20, music.duration());
    }

    // ---- Made by the code ----

    @Test
    void aMusicOfTheCodeIsPlayedByItsName() throws Exception {
        open();
        ToneSource[] made = new ToneSource[3];
        int[] count = new int[1];
        Music music = Music.builder().layer("wind", () -> made[count[0]++] = new ToneSource(1, 1000, 1000).endless())
                .build();
        bench.resources.addResourceAndSetUp(MusicData.class, new MusicData("storm", music));
        bench.pump();
        MusicData storm = bench.music("storm");
        assertTrue(storm.isLoaded());
        assertSame(music, storm.music());
        assertEquals(Float.POSITIVE_INFINITY, storm.duration());
        assertEquals(1, count[0]);

        // Unloaded, it is still a music; loaded again, it asks for another stream
        bench.resources.releaseOwnedResource(storm, "manually");
        bench.pump();
        assertFalse(storm.isLoaded());
        assertEquals(1, made[0].released.get());
        assertSame(music, storm.music());
        load("storm");
        assertTrue(storm.isLoaded());
        assertEquals(2, count[0]);
        assertEquals(List.of(), problems());
    }

    @Test
    void aMusicReplacedByTheCodeHasItsOwnStream() throws Exception {
        open();
        ToneSource former = new ToneSource(1, 1000, 1000).endless();
        ToneSource next = new ToneSource(1, 1000, 1000).endless();
        bench.resources.addResourceAndSetUp(MusicData.class,
                new MusicData("storm", Music.builder().layer("wind", () -> former).build()));
        bench.pump();
        SoundData kept = bench.music("storm").layers().get(0);
        bench.resources.addResourceAndSetUp(MusicData.class,
                new MusicData("storm", Music.builder().layer("wind", () -> next).build()));
        bench.pump();
        assertNotSame(kept, bench.music("storm").layers().get(0), "the former one is still loaded");
        assertEquals(0, former.released.get());

        bench.resources.deleteResource(MusicData.class, "storm");
        bench.pump();
        assertEquals(1, next.released.get());
        ToneSource last = new ToneSource(1, 1000, 1000).endless();
        bench.resources.addResourceAndSetUp(MusicData.class,
                new MusicData("storm", Music.builder().layer("wind", () -> last).build()));
        bench.pump();
        assertTrue(bench.music("storm").isLoaded());
        bench.resources.deleteResource(MusicData.class, "storm");
        bench.pump();
        assertEquals(1, last.released.get());
    }

    @Test
    void aMusicOfTheCodeWithoutStreamFails() throws Exception {
        open();
        Music music = Music.builder().layer("base", "base").layer("wind", () -> null).build();
        bench.resources.addResourceAndSetUp(MusicData.class, new MusicData("none", music));
        Music mixed = Music.builder().layer("base", "base")
                .layer("wind", () -> new ToneSource(1, 1000, 1000).endless()).build();
        bench.resources.addResourceAndSetUp(MusicData.class, new MusicData("mixed", mixed));
        bench.pump();
        assertTrue(bench.music("none").hasFailed());
        assertTrue(bench.music("mixed").hasFailed());
        assertTrue(problems().stream().anyMatch(line -> line.contains("the layer wind has no end")),
                problems().toString());
        assertEquals(0, bench.service.getKeptStreams());
    }

    // ---- Read again ----

    @Test
    void itsFileReadAgainKeepsTheLayersThatStay() throws Exception {
        compose(folder, "cave", "{" + LAYERS + "}");
        open();
        MusicData cave = load("cave");
        SoundData base = cave.layers().get(0);
        SoundData drums = cave.layers().get(1);
        int buffer = base.getBufferId();
        compose(folder, "cave", "{\"layers\": [{\"name\": \"base\", \"sound\": \"base\"}], \"bpm\": 90}");
        bench.resources.reload(cave);
        bench.pump();
        assertEquals(90, cave.music().bpm());
        assertEquals(List.of(base), cave.layers());
        assertEquals(buffer, base.getBufferId(), "not read again");
        assertFalse(drums.isLoaded());
        assertEquals(1, bench.service.getKeptStreams());

        // Refused: the former one stays
        compose(folder, "cave", "{}");
        bench.resources.reload(cave);
        bench.pump();
        assertTrue(cave.isLoaded());
        assertEquals(90, cave.music().bpm());
        assertEquals(1, bench.service.getKeptStreams());
        release("cave");
        assertEquals(0, bench.service.getKeptStreams());
    }

    @Test
    void theFileOfALayerReadAgainReachesTheSoundAndTheMusic() throws Exception {
        compose(folder, "cave", "{" + LAYERS + "}");
        open();
        MusicData cave = load("cave");
        bench.loadNow("base");
        int version = cave.getVersion();
        ToneDecoder.write(folder, "base", 12, 0, 12);
        ToneDecoder.write(folder, "drums", 12, 0, 12);
        // What the watcher does: every data of the file
        for (String name : List.of("base", "cave/base", "cave/drums"))
            bench.resources.reload(bench.data(name));
        bench.pump();
        assertEquals(12, bench.data("base").duration());
        assertEquals(12, cave.duration());
        assertTrue(cave.getVersion() > version, "computed again");
        assertEquals(3, bench.service.getKeptStreams());
    }

    @Test
    void theCommandResourcesTellsWhatItIs() throws Exception {
        compose(folder, "cave", "{" + LAYERS + ", \"mixes\": {\"a\": {\"base\": 1}}, \"mix\": \"a\", \"bpm\": 90}");
        open();
        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(load("cave"), details);
        assertEquals("[\"base\",\"drums\"]", details.getJSONArray("layers").toString());
        assertEquals("[\"a\"]", details.getJSONArray("mixes").toString());
        assertEquals(90, details.getInt("bpm"));
        assertEquals("a", details.getString("mix"));
        assertEquals(20, details.getInt("duration"));
    }
}
