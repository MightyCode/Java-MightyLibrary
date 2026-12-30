package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The presets applied to a chain follow the files they come from, without GL: which one is to apply again, and when
@ExtendWith(BareEngineExtension.class)
class ScreenEffectPresetsTest {
    @TempDir
    Path folder;

    private Resources resources;
    private final ScreenEffectPresets presets = new ScreenEffectPresets();
    private ScreenEffectPresetData day;
    private ScreenEffectPresetData night;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        write("day.screeneffects", radius(1));
        write("night.screeneffects", radius(2));
    }

    private void open() {
        resources = new Resources(new Resources.BatchResourcesMethod("none"), 1, LoaderTestAccess.sources(folder),
                List.of(new ScreenEffectPresetLoader()));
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

    private static String radius(int radius) {
        return "{\"effects\": {\"vignette\": {\"radius\": " + radius + "}}}";
    }

    private void load() throws InterruptedException {
        open();
        resources.reference(ScreenEffectPresetData.class, "day", "test");
        resources.reference(ScreenEffectPresetData.class, "night", "test");
        pump();
        day = resources.getResource(ScreenEffectPresetData.class, "day");
        night = resources.getResource(ScreenEffectPresetData.class, "night");
    }

    private void change(ScreenEffectPresetData data, int radius) throws IOException, InterruptedException {
        write(data.path(), radius(radius));
        resources.reload(data);
        pump();
    }

    @Test
    void theLastAppliedFollowsItsFile() throws IOException, InterruptedException {
        load();
        assertNull(presets.last());
        presets.applied(day.preset(), day);
        assertNull(presets.reloaded(), "nothing changed");

        change(day, 5);
        ScreenEffectPreset fresh = presets.reloaded();
        assertSame(day.preset(), fresh);
        assertEquals(5f, fresh.value(0, 0));
        assertSame(fresh, presets.last());
        assertNull(presets.reloaded(), "once per version");
        change(day, 5);
        assertNull(presets.reloaded(), "saved without a change: what the game gave since stays");
        assertSame(day.preset(), presets.last());
    }

    @Test
    void anOtherPresetIsReadAgainWithoutBeingApplied() throws IOException, InterruptedException {
        load();
        presets.applied(day.preset(), day);
        presets.applied(night.preset(), night);
        change(day, 7);
        assertNull(presets.reloaded(), "the night is shown");
        assertSame(night.preset(), presets.last());
        assertEquals(7f, presets.all().get(0).value(0, 0), "the command effects applies its new values");

        // Applied again from the list, as the command does: it still follows its file
        presets.applied(presets.all().get(0), null);
        change(day, 8);
        assertSame(day.preset(), presets.reloaded());
        assertEquals(List.of(night.preset(), day.preset()), presets.all());
    }

    @Test
    void aPresetOfTheCodeTakesThePlaceOfTheFile() throws IOException, InterruptedException {
        load();
        presets.applied(day.preset(), day);
        ScreenEffectPreset made = new ScreenEffectPreset("day").set("vignette", "radius", 3f);
        presets.applied(made, null);
        change(day, 9);
        assertNull(presets.reloaded());
        assertEquals(List.of(made), presets.all());
    }

    @Test
    void aFileReleasedKeepsThePresetApplied() throws IOException, InterruptedException {
        load();
        ScreenEffectPreset applied = day.preset();
        presets.applied(applied, day);
        resources.release(ScreenEffectPresetData.class, "day", "test");
        pump();
        assertNull(presets.reloaded());
        assertSame(applied, presets.last());

        resources.reference(ScreenEffectPresetData.class, "day", "test");
        pump();
        assertNull(presets.reloaded(), "the same values came back");
        resources.release(ScreenEffectPresetData.class, "day", "test");
        pump();
        write("day.screeneffects", radius(4));
        resources.reference(ScreenEffectPresetData.class, "day", "test");
        pump();
        assertSame(day.preset(), presets.reloaded(), "changed meanwhile");
    }

    @Test
    void theSameValuesWhateverTheirOrder() {
        ScreenEffectPreset one = new ScreenEffectPreset("one").set("a", "x", 1f).setTexture("a", "lut", "t")
                .set("b", "v", 1f, 2f);
        ScreenEffectPreset two = new ScreenEffectPreset("two").set("b", "v", 1f, 2f).set("a", "x", 1f)
                .setTexture("a", "lut", "t");
        assertTrue(one.sameValues(two));
        assertFalse(one.sameValues(two.setTexture("a", "lut", "u")));
        assertFalse(one.sameValues(two.setTexture("a", "lut", "t").set("b", "v", 1f, 3f)));
        two.set("b", "v", 1f, 2f).remove("a", "x");
        assertFalse(one.sameValues(two));
        assertFalse(one.sameValues(two.set("a", "y", 1f)));
    }
}
