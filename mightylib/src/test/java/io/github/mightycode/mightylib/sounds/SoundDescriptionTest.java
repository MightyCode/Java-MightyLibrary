package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;
import io.github.mightycode.mightylib.resources.sound.SoundDescriptionReader;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.sounds.SoundBench.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The file of a sound drawn from several others (.sound): its fields, what is refused and where, the names beside an
 * audio file, and its variants, loaded, released and reloaded with it.
 */
@ExtendWith(BareEngineExtension.class)
class SoundDescriptionTest {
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

    private List<String> warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private void describe(String name, String json) throws IOException {
        SoundBench.describe(folder, name, json);
    }

    // The file alone, its variants not looked for
    private SoundDescription read(String json) throws IOException {
        if (bench == null)
            bench = SoundBench.unloaded(folder, 1);
        describe("read", json);
        SoundData data = new SoundData("read", "sounds/read.sound");
        new SoundDescriptionReader().read(data, bench.resources);
        return data.description();
    }

    // ---- The fields ----

    @Test
    void everyFieldIsRead() throws IOException {
        SoundDescription sound = read("{\"variants\": [\"step1\", {\"name\": \"step2\", \"weight\": 0.5,"
                + " \"volume\": 0.8, \"pitch\": 1.1}, {\"name\": \"step3\"}], \"volume\": [0.9, 1],"
                + " \"pitch\": [0.95, 1.05], \"node\": \"noise\", \"priority\": \"low\", \"range\": 200,"
                + " \"fullVolumeRadius\": 16, \"maxVoices\": 4, \"minInterval\": 0.05, \"order\": \"sequence\","
                + " \"falloff\": \"quadratic\", \"panWidth\": 100}");
        assertEquals(List.of("step1", "step2", "step3"), sound.variants().stream()
                .map(SoundDescription.Variant::name).collect(Collectors.toList()));
        for (int index : new int[]{0, 2}) {
            assertEquals(1, sound.variants().get(index).weight());
            assertEquals(1, sound.variants().get(index).volume());
            assertEquals(1, sound.variants().get(index).pitch());
        }
        assertEquals(0.5f, sound.variants().get(1).weight());
        assertEquals(0.8f, sound.variants().get(1).volume());
        assertEquals(1.1f, sound.variants().get(1).pitch());
        assertEquals(0.9f, sound.minVolume());
        assertEquals(1, sound.maxVolume());
        assertEquals(0.95f, sound.minPitch());
        assertEquals(1.05f, sound.maxPitch());
        assertEquals("noise", sound.node());
        assertEquals(ESoundPriority.LOW, sound.priority());
        assertEquals(200, sound.range());
        assertEquals(16, sound.fullVolumeRadius());
        assertEquals(4, sound.maxVoices());
        assertEquals(0.05f, sound.minInterval());
        assertEquals(ESoundOrder.SEQUENCE, sound.order());
        assertSame(ISoundFalloff.QUADRATIC, sound.falloff());
        assertEquals(100, sound.panWidth());
        assertEquals(List.of(), warnings());
        assertThrows(UnsupportedOperationException.class, () -> sound.variants().clear());
    }

    @Test
    void onlyTheVariantsAreRequired() throws IOException {
        SoundDescription sound = read("{\"variants\": [\"step1\"]}");
        assertEquals(1, sound.minVolume());
        assertEquals(1, sound.maxVolume());
        assertEquals(1, sound.minPitch());
        assertEquals(1, sound.maxPitch());
        assertNull(sound.node());
        assertNull(sound.priority());
        assertEquals(0, sound.range());
        assertEquals(0, sound.fullVolumeRadius());
        assertEquals(0, sound.maxVoices());
        assertEquals(0, sound.minInterval());
        assertEquals(ESoundOrder.RANDOM, sound.order());
        assertNull(sound.falloff());
        assertEquals(0, sound.panWidth());

        SoundDescription fixed = read("{\"variants\": [\"step1\"], \"volume\": 0.5, \"pitch\": 2}");
        assertEquals(0.5f, fixed.minVolume());
        assertEquals(0.5f, fixed.maxVolume());
        assertEquals(2, fixed.minPitch());
        assertEquals(2, fixed.maxPitch());
    }

    @Test
    void anUnknownFieldIsSaidAndIgnored() throws IOException {
        read("{\"variants\": [{\"name\": \"step1\", \"wieght\": 2}], \"maxVoice\": 3}");
        assertEquals(2, warnings().size(), warnings().toString());
        assertTrue(warnings().contains("sounds/read.sound: maxVoice: unknown field, ignored"));
        assertTrue(warnings().contains("sounds/read.sound: variants[0].wieght: unknown field, ignored"));
    }

    @Test
    void aWrongValueIsRefusedAtItsPlace() throws IOException {
        String[][] refusals = {
                {"", "variants"},
                {"\"variants\": []", "variants"},
                {"\"variants\": \"a\"", "variants"},
                {"\"variants\": [\"a\", 3]", "variants[1]"},
                {"\"variants\": [\"\"]", "variants[0]"},
                {"\"variants\": [{\"weight\": 1}]", "variants[0].name"},
                {"\"variants\": [\"a\", {\"name\": \"b\", \"weight\": 0}]", "variants[1].weight"},
                {"\"variants\": [{\"name\": \"b\", \"weight\": 1e39}]", "variants[0].weight"},
                {"\"variants\": [{\"name\": \"b\", \"volume\": -1}]", "variants[0].volume"},
                {"\"variants\": [{\"name\": \"b\", \"volume\": [1, 2]}]", "variants[0].volume"},
                {"\"variants\": [{\"name\": \"b\", \"pitch\": 0}]", "variants[0].pitch"},
                {"\"variants\": [\"a\"], \"volume\": -1", "volume"},
                {"\"variants\": [\"a\"], \"volume\": [1]", "volume"},
                {"\"variants\": [\"a\"], \"volume\": [1, 0.5]", "volume"},
                {"\"variants\": [\"a\"], \"volume\": [0, \"1\"]", "volume[1]"},
                {"\"variants\": [\"a\"], \"pitch\": [0, 1]", "pitch"},
                {"\"variants\": [\"a\"], \"pitch\": \"high\"", "pitch"},
                {"\"variants\": [\"a\"], \"node\": \"\"", "node"},
                {"\"variants\": [\"a\"], \"node\": null", "node"},
                {"\"variants\": [\"a\"], \"priority\": \"HIGH\"", "priority"},
                {"\"variants\": [\"a\"], \"priority\": 3", "priority"},
                {"\"variants\": [\"a\"], \"range\": 0", "range"},
                {"\"variants\": [\"a\"], \"fullVolumeRadius\": -1", "fullVolumeRadius"},
                {"\"variants\": [\"a\"], \"maxVoices\": 0", "maxVoices"},
                {"\"variants\": [\"a\"], \"maxVoices\": 1.5", "maxVoices"},
                {"\"variants\": [\"a\"], \"maxVoices\": 1e20", "maxVoices"},
                {"\"variants\": [\"a\"], \"minInterval\": -0.1", "minInterval"},
                {"\"variants\": [\"a\"], \"order\": \"Sequence\"", "order"},
                {"\"variants\": [\"a\"], \"order\": 1", "order"},
                {"\"variants\": [\"a\"], \"falloff\": \"cubic\"", "falloff"},
                {"\"variants\": [\"a\"], \"falloff\": null", "falloff"},
                {"\"variants\": [\"a\"], \"panWidth\": 0", "panWidth"},
        };
        for (String[] refusal : refusals) {
            ResourceException refused = assertThrows(ResourceException.class, () -> read("{" + refusal[0] + "}"),
                    refusal[0]);
            assertTrue(refused.getMessage().startsWith("sounds/read.sound: " + refusal[1] + ": "),
                    refusal[0] + ": " + refused.getMessage());
        }
        assertTrue(assertThrows(ResourceException.class, () -> read("[]")).getMessage()
                .startsWith("sounds/read.sound: "));
    }

    @Test
    void aDescriptionBuiltByTheCodeHasAVariant() {
        assertThrows(IllegalStateException.class, () -> SoundDescription.builder().build());
        assertThrows(IllegalStateException.class, () -> SoundDescription.builder().variantWeight(1));
        assertEquals(1, SoundDescription.builder().variant("a").build().variants().size());
    }

    @Test
    void aBuilderUsedAgainDoesNotChangeWhatItBuilt() {
        SoundDescription.Builder builder = SoundDescription.builder().variant("a").variantWeight(2);
        SoundDescription built = builder.build();
        builder.variantWeight(5).variantVolume(0.5f).variantPitch(3).variant("b");
        assertEquals(1, built.variants().size());
        SoundDescription.Variant variant = built.variants().get(0);
        assertEquals(2, variant.weight());
        assertEquals(1, variant.volume());
        assertEquals(1, variant.pitch());
        assertEquals(5, builder.build().variants().get(0).weight());
    }

    // ---- The names ----

    // The name of each sound found, with its file
    private static Map<String, String> names(ResourceSources sources) {
        Map<String, DataType> data = new HashMap<>();
        LoaderTestAccess.attached(new SoundLoader(), sources).discover(data);
        Map<String, String> names = new TreeMap<>();
        for (Map.Entry<String, DataType> entry : data.entrySet()) {
            assertEquals(entry.getKey(), entry.getValue().getDataName());
            names.put(entry.getKey(), ((SoundData) entry.getValue()).path());
        }
        return names;
    }

    @Test
    void aDescriptionTakesTheNameOfTheAudioFileBesideIt() throws IOException {
        SoundBench.write(folder, "jump", 0.1f);
        SoundBench.write(folder, "land", 0.1f);
        describe("jump", "{}");
        describe("step", "{}");
        assertEquals(Map.of("jump", "sounds/jump.sound", "jump.wav", "sounds/jump.wav", "land", "sounds/land.wav",
                "step", "sounds/step.sound"), names(LoaderTestAccess.sources(folder)));
        assertEquals(List.of(), warnings());
    }

    // The mod describes a sound of the game, or gives another file to a sound the game describes
    @Test
    void theNamesAreTheSameFromTwoSources() throws IOException {
        Path game = folder.resolve("game");
        Path mod = folder.resolve("mod");
        SoundBench.write(game, "jump", 0.1f);
        SoundBench.write(game, "land", 0.1f);
        SoundBench.describe(game, "land", "{}");
        SoundBench.describe(mod, "jump", "{}");
        SoundBench.write(mod, "land", 0.1f);
        ResourceSources sources = ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(game))
                .add("mod", new FolderSource(mod)).build();
        assertEquals(Map.of("jump", "sounds/jump.sound", "jump.wav", "sounds/jump.wav", "land", "sounds/land.sound",
                "land.wav", "sounds/land.wav"), names(sources));
        assertEquals(List.of(), warnings());
    }

    // ---- The variants ----

    @Test
    void theVariantsAreLoadedAndReleasedWithTheDescription() throws Exception {
        SoundBench.write(folder, "step", 0.25f);
        describe("step", "{\"variants\": [\"step.wav\", \"second\"]}");
        bench = SoundBench.unloaded(folder, 1);
        SoundData step = bench.data("step");
        assertNull(step.description());
        assertEquals(0, step.duration());
        bench.loadNow("step");
        assertTrue(step.isLoaded());
        assertEquals(List.of(bench.data("step.wav"), bench.data(SECOND)), step.variants());
        assertTrue(bench.data(SECOND).isLoaded());
        assertEquals(-1, step.getBufferId());
        assertEquals(1, step.duration(), "the longest variant");
        assertNull(bench.data(SECOND).description());
        assertEquals(List.of(), bench.data(SECOND).variants());

        // Shared with the game
        bench.loadNow(SECOND);
        bench.unloadNow("step");
        assertFalse(step.isLoaded());
        assertEquals(List.of(), step.variants());
        assertFalse(bench.data("step.wav").isLoaded());
        assertTrue(bench.data(SECOND).isLoaded());
        assertEquals(List.of(), warnings());
    }

    // Command resources
    @Test
    void itsVariantsAndItsLimitsAreGivenToTheCommands() throws Exception {
        describe("step", "{\"variants\": [\"short\", \"second\"], \"maxVoices\": 3, \"minInterval\": 0.25}");
        bench = new SoundBench(folder, 1);
        JSONObject details = new JSONObject();
        DataTypeTestAccess.describeDetails(bench.data(SHORT), details);
        assertTrue(details.isEmpty(), "an audio file");
        DataTypeTestAccess.describeDetails(bench.data("step"), details);
        assertEquals(List.of("short", "second"), details.getJSONArray("variants").toList());
        assertEquals(3, details.getInt("maxVoices"));
        assertEquals(0.25, details.getDouble("minInterval"));
    }

    @Test
    void aVariantThatFailsIsTheOnlyOneToFail() throws Exception {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/broken.wav"), "not a sound");
        describe("step", "{\"variants\": [\"broken\", \"second\"]}");
        bench = new SoundBench(folder, 1);
        SoundData step = bench.data("step");
        assertTrue(step.isLoaded());
        assertTrue(step.variants().get(0).hasFailed());
        assertTrue(step.variants().get(1).isLoaded());
        assertEquals(1, step.duration());
    }

    @Test
    void aVariantIsAnAudioFileOfTheResources() throws Exception {
        describe("unknown", "{\"variants\": [\"second\", \"absent\"]}");
        describe("nested", "{\"variants\": [\"right\"]}");
        describe("itself", "{\"variants\": [\"itself\"]}");
        describe("right", "{\"variants\": [\"second\"]}");
        bench = new SoundBench(folder, 1);
        for (String name : List.of("unknown", "nested", "itself")) {
            assertTrue(bench.data(name).hasFailed(), name);
            assertNull(bench.data(name).description(), name);
        }
        assertTrue(bench.data("right").isLoaded());
        String warnings = String.join("\n", warnings());
        assertTrue(warnings.contains("sounds/unknown.sound: variants[1]: no sound absent"), warnings);
        assertTrue(warnings.contains("sounds/nested.sound: variants[0]: right is itself a description"), warnings);
        assertTrue(warnings.contains("sounds/itself.sound: variants[0]: itself is itself a description"), warnings);
    }

    // ---- A description made by the code ----

    private SoundData add(String name, SoundDescription.Builder description) throws InterruptedException {
        SoundData data = new SoundData(name, null);
        data.setDescription(description.build());
        bench.resources.addResourceAndSetUp(SoundData.class, data);
        bench.pump();
        return data;
    }

    @Test
    void aDescriptionMadeByTheCodeLoadsAndReleasesItsVariants() throws Exception {
        bench = SoundBench.unloaded(folder, 1);
        SoundData step = add("step", SoundDescription.builder().variant(SHORT).variant(SECOND));
        SoundDescription description = step.description();
        assertTrue(step.isLoaded());
        assertEquals(List.of(bench.data(SHORT), bench.data(SECOND)), step.variants());
        assertTrue(bench.data(SHORT).isLoaded());
        assertEquals(1, step.duration());

        // Nothing would give it its description again
        bench.resources.releaseOwnedResource(step, "manually");
        bench.pump();
        assertFalse(step.isLoaded());
        assertEquals(List.of(), step.variants());
        assertFalse(bench.data(SHORT).isLoaded());
        bench.loadNow("step");
        assertSame(description, step.description());
        assertEquals(2, step.variants().size());
        assertTrue(bench.data(SHORT).isLoaded());

        // Its own version is made again with the one of a variant
        SoundBench.write(folder, SECOND, 3);
        bench.reload(SECOND);
        assertTrue(step.isLoaded());
        assertSame(description, step.description());
        assertEquals(3, step.duration());
        assertEquals(List.of(), warnings());
    }

    @Test
    void aWrongDescriptionMadeByTheCodeFailsWithItsName() throws Exception {
        bench = SoundBench.unloaded(folder, 1);
        assertTrue(add("unknown", SoundDescription.builder().variant("absent")).hasFailed());
        add("right", SoundDescription.builder().variant(SHORT));
        assertTrue(add("nested", SoundDescription.builder().variant(SHORT).variant("right")).hasFailed());
        SoundData preloaded = new SoundData("preloaded", null);
        preloaded.setDescription(SoundDescription.builder().variant(SHORT).build());
        preloaded.setPreloaded();
        bench.resources.addPreLoadedResource(preloaded);
        bench.pump();
        assertTrue(preloaded.hasFailed());
        String warnings = String.join("\n", warnings());
        assertTrue(warnings.contains("unknown: variants[0]: no sound absent"), warnings);
        assertTrue(warnings.contains("nested: variants[1]: right is itself a description (made by the code)"), warnings);
        assertTrue(warnings.contains("addResourceAndSetUp"), warnings);
    }

    @Test
    void aReloadedDescriptionHasItsNewVariants() throws Exception {
        describe("step", "{\"variants\": [\"short\", \"second\"], \"maxVoices\": 2}");
        bench = SoundBench.unloaded(folder, 1);
        bench.loadNow("step");
        SoundData step = bench.data("step");

        describe("step", "{\"variants\": [\"second\", \"long\"]}");
        bench.reload("step");
        assertEquals(List.of(bench.data(SECOND), bench.data(LONG)), step.variants());
        assertEquals(0, step.description().maxVoices());
        assertTrue(bench.data(LONG).isLoaded());
        assertFalse(bench.data(SHORT).isLoaded());

        // A wrong version: the one before is kept
        describe("step", "{\"variants\": []}");
        bench.reload("step");
        assertTrue(step.isLoaded());
        assertEquals(List.of(bench.data(SECOND), bench.data(LONG)), step.variants());
        assertTrue(bench.data(LONG).isLoaded());

        // A variant read again: still those of the description
        SoundBench.write(folder, LONG, 4);
        bench.reload(LONG);
        assertEquals(4, step.duration());
        assertEquals(2, step.variants().size());
    }
}
