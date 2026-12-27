package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EMarker;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EPalette;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.MarkerType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The options of two plugins, found again by the next run: each namespace in its own file
class GreenhouseOptionsTest {
    @TempDir
    Path player;

    private EngineConfig config() { return new DemoTestConfig().get().setPlayerDataFolder(player.toString()); }

    @Test
    void theOptionsOfTwoPluginsAreFoundAgain() throws IOException {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            engine.run(() -> {
                EngineOptions options = engine.engine().options();
                assertTrue(options.registered(GreenhouseOptions.BED_SIZE).needsConfirmation());
                options.set(GreenhouseOptions.SEASON, 90);
                options.set(GreenhouseOptions.PALETTE, EPalette.CONTRAST);
                options.set(GreenhouseOptions.MARKER, EMarker.PINK);
                options.set(GreenhouseOptions.BED_SIZE, EBedSize.LARGE);
                options.confirm();
                options.set(DemoOptions.SUBTITLES, false);
            });
        }

        String greenhouse = Files.readString(player.resolve("options/player/greenhouse.json"));
        String demo = Files.readString(player.resolve("options/player/demo.json"));
        assertTrue(greenhouse.contains("\"pink\""), greenhouse);
        assertFalse(greenhouse.contains("hints"), "its default is not written");
        assertFalse(greenhouse.contains("subtitles"), greenhouse);
        assertTrue(demo.contains("subtitles.shown"), demo);
        assertFalse(demo.contains("season"), demo);

        try (TestEngine engine = MightyTest.headless(config()).start()) {
            engine.run(() -> {
                EngineOptions options = engine.engine().options();
                assertEquals(90, options.get(GreenhouseOptions.SEASON));
                assertEquals(EPalette.CONTRAST, options.get(GreenhouseOptions.PALETTE));
                assertEquals(EMarker.PINK, options.get(GreenhouseOptions.MARKER));
                assertEquals(EBedSize.LARGE, options.get(GreenhouseOptions.BED_SIZE));
                assertTrue(options.get(GreenhouseOptions.HINTS));
                assertFalse(options.get(DemoOptions.SUBTITLES));
            });
        }
    }

    // Closed before the player said that it suits them
    @Test
    void aSizeNotConfirmedIsNotKept() {
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            engine.run(() -> engine.engine().options().set(GreenhouseOptions.BED_SIZE, EBedSize.LARGE));
        }
        try (TestEngine engine = MightyTest.headless(config()).start()) {
            assertEquals(EBedSize.SMALL, engine.engine().options().get(GreenhouseOptions.BED_SIZE));
        }
    }

    @Test
    void theTypeOfTheMarkerReadsWhatItWrites() {
        MarkerType type = new MarkerType();
        for (EMarker marker : EMarker.values()) {
            assertEquals(marker, type.read(type.write(marker)));
            assertEquals(marker, type.parse(type.format(marker)));
        }
        assertEquals(List.of("white", "yellow", "cyan", "pink", "orange", "blue"),
                type.completions(IOptionValues.DEFAULTS));
        assertThrows(IllegalArgumentException.class, () -> type.read("black"));
        assertThrows(IllegalArgumentException.class, () -> type.read(3));
    }
}
