package io.github.mightycode.mightylib.resources.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffectPreset;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A preset of full screen effects as a resource: its file (.screeneffects) gives the preset the code builds, what is
 * refused and where, the tables it names loaded along with it, its reload.
 */
@ExtendWith(BareEngineExtension.class)
class ScreenEffectPresetDataTest {
    private static final String FILE = "effects/night.screeneffects";

    @TempDir
    Path folder;

    private Resources resources;
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        Logger.AddListener(listener);
        Files.createDirectories(folder.resolve("textures"));
        ImageIO.write(new BufferedImage(256, 16, BufferedImage.TYPE_INT_ARGB), "png",
                folder.resolve("textures/ember.png").toFile());
        write("textures/textures.json", "{\"textures\": {\"ember\": {\"file\": \"ember.png\","
                + " \"qualityType\": \"linear\", \"colorSpace\": \"linear\"}}}");
    }

    @AfterEach
    void close() {
        Logger.RemoveListener(listener);
    }

    private void open() {
        resources = new Resources(new Resources.BatchResourcesMethod("none"), 1, LoaderTestAccess.sources(folder),
                List.of(new TextureDataLoader(), new ScreenEffectPresetLoader()));
        resources.init();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void pump() throws InterruptedException {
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

    private List<String> problems() {
        return logs.stream().filter(entry -> entry.level().compareTo(ELogLevel.WARNING) >= 0).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    // The file alone, its tables not looked for
    private ScreenEffectPreset read(String json) throws IOException {
        if (resources == null)
            open();
        write(FILE, json);
        ScreenEffectPresetData data = new ScreenEffectPresetData("night", FILE);
        new ScreenEffectPresetReader().read(data, resources);
        return data.preset();
    }

    private void refused(String place, String json) {
        String message = assertThrows(ResourceException.class, () -> read(json)).getMessage();
        assertTrue(message.startsWith(FILE + ": " + place + ": "), message);
    }

    private static String one(String value) {
        return "{\"effects\": {\"a\": {\"b\": " + value + "}}}";
    }

    // Every value, in the order of the preset
    private static List<String> values(ScreenEffectPreset preset) {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < preset.size(); ++i) {
            StringBuilder text = new StringBuilder(preset.effect(i)).append('.').append(preset.parameter(i));
            for (int component = 0; component < preset.components(i); ++component)
                text.append(' ').append(preset.value(i, component));
            values.add(text.append(' ').append(preset.texture(i)).toString());
        }
        return values;
    }

    @Test
    void theFileGivesThePresetTheCodeBuilds() throws IOException {
        ScreenEffectPreset read = read("{\"effects\": {"
                + "\"vignette\": {\"radius\": 0.5, \"color\": \"#33000099\"},"
                + "\"grading\": {\"lut\": \"ember\", \"intensity\": 1},"
                + "\"mine\": {\"two\": [1, -2.5], \"three\": [1, 2, 3], \"four\": [1, 2, 3, 4], \"plain\": \"#FFFFFF\"},"
                + "\"none\": {}}}");
        ScreenEffectPreset built = new ScreenEffectPreset("night")
                .set("grading", "intensity", 1f)
                .setTexture("grading", "lut", "ember")
                .set("mine", "four", 1f, 2f, 3f, 4f)
                .setColor("mine", "plain", new Color4f(1f, 1f, 1f, 1f))
                .set("mine", "three", 1f, 2f, 3f)
                .set("mine", "two", 1f, -2.5f)
                .setColor("vignette", "color", new Color4f("#33000099"))
                .set("vignette", "radius", 0.5f);
        assertEquals("night", read.name(), "the name of its file");
        assertEquals(values(built), values(read), "in the alphabetical order");
        assertTrue(problems().isEmpty(), problems().toString());
        assertEquals(0, read("{\"effects\": {}}").size());
    }

    @Test
    void errorsNameTheFileAndThePlace() {
        refused("effects", "{}");
        refused("effects", "{\"effects\": [1]}");
        refused("effects.a", "{\"effects\": {\"a\": 3}}");
        refused("effects.a.b", one("true"));
        refused("effects.a.b", one("null"));
        refused("effects.a.b", one("{\"x\": 1}"));
        refused("effects.a.b", one("\"\""));
        refused("effects.a.b", one("\"#12345\""));
        refused("effects.a.b", one("\"#-1+2+3\""));
        refused("effects.a.b", one("[1]"));
        refused("effects.a.b", one("[1, 2, 3, 4, 5]"));
        refused("effects.a.b[1]", one("[1, \"2\"]"));
        assertTrue(assertThrows(ResourceException.class, () -> read("[")).getMessage().startsWith(FILE + ": "));
    }

    @Test
    void anUnknownFieldIsAWarning() throws IOException {
        read("{\"effects\": {}, \"seconds\": 2}");
        assertEquals(List.of(FILE + ": seconds: unknown field, ignored"), problems());
    }

    @Test
    void theTablesAreLoadedAlongWithThePreset() throws IOException, InterruptedException {
        write(FILE, "{\"effects\": {\"grading\": {\"lut\": \"ember\"}, \"other\": {\"lut\": \"nothing\"}}}");
        open();
        TextureData ember = resources.getResource(TextureData.class, "ember");
        resources.reference(ScreenEffectPresetData.class, "night", "test");
        pump();
        ScreenEffectPresetData night = resources.getResource(ScreenEffectPresetData.class, "night");
        assertTrue(night.isLoaded());
        assertTrue(ember.isLoaded(), "no batch names it");
        assertEquals(List.of(FILE + ": effects.other.lut: no texture nothing, the effect is skipped with this table"),
                problems());

        resources.release(ScreenEffectPresetData.class, "night", "test");
        pump();
        assertNull(night.preset());
        assertFalse(ember.isLoaded(), "released with it");
    }

    @Test
    void aReloadReadsTheFileAgainAndAWrongOneKeepsThePreset() throws IOException, InterruptedException {
        write(FILE, one("1"));
        open();
        resources.reference(ScreenEffectPresetData.class, "night", "test");
        pump();
        ScreenEffectPresetData night = resources.getResource(ScreenEffectPresetData.class, "night");
        int version = night.getVersion();

        write(FILE, "{\"effects\": {\"a\": {\"b\": 2, \"lut\": \"ember\"}}}");
        resources.reload(night);
        pump();
        assertTrue(night.getVersion() > version);
        assertEquals(List.of("a.b 2.0 null", "a.lut ember"), values(night.preset()));
        assertTrue(resources.getResource(TextureData.class, "ember").isLoaded(), "its new table too");
        assertTrue(problems().isEmpty(), problems().toString());

        version = night.getVersion();
        write(FILE, one("[1]"));
        resources.reload(night);
        pump();
        assertEquals(version, night.getVersion());
        assertEquals(2, night.preset().size(), "the last version read stays");
        assertFalse(problems().isEmpty(), "told");
    }

    @Test
    void aPresetMadeByTheCodeIsAResourceToo() throws InterruptedException {
        open();
        ScreenEffectPreset preset = new ScreenEffectPreset("made").setTexture("grading", "lut", "ember");
        ScreenEffectPresetData made = new ScreenEffectPresetData("made", preset);
        assertSame(preset, made.preset());
        resources.addResourceAndSetUp(ScreenEffectPresetData.class, made);
        resources.reference(ScreenEffectPresetData.class, "made", "test");
        pump();
        assertTrue(made.isLoaded());
        assertTrue(resources.getResource(TextureData.class, "ember").isLoaded());

        resources.release(ScreenEffectPresetData.class, "made", "test");
        pump();
        assertSame(preset, made.preset(), "no file to read it again from");
    }
}
