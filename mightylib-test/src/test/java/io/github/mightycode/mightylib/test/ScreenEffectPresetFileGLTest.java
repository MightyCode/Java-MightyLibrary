package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ColorVeilEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.VignetteEffect2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.screeneffect.ScreenEffectPresetData;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** A chain applies the preset of a file (.screeneffects), and follows this file while it is the last one applied. */
@MightySceneTest(config = ScreenEffectPresetFileGLTest.Config.class)
class ScreenEffectPresetFileGLTest {
    private static final Path FOLDER = Paths.get("target", "screen-effect-presets");

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            write("{\"effects\": {\"veil\": {\"amount\": 0.25}, \"vignette\": {\"radius\": 0.5}}}");
            return new SceneRunnerTest.Config().get().setResourcesFolder(FOLDER.toString());
        }
    }

    private static void write(String json) {
        try {
            Files.createDirectories(FOLDER);
            Files.write(FOLDER.resolve("veiled.screeneffects"), json.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void theChainFollowsTheFileOfItsLastPreset(SceneRunner runner) {
        runner.start(ScreenEffects2DGLTest.EffectScene::new).untilLoaded();
        ScreenEffects2D effects = runner.scene().enableScreenEffects2D();
        ColorVeilEffect2D veil = new ColorVeilEffect2D();
        ScreenEffects2DGLTest.TestClock clock = new ScreenEffects2DGLTest.TestClock();
        effects.setClock(clock).add(new VignetteEffect2D()).add(veil);

        Resources resources = runner.engine().supply(() -> Views.engine().resources());
        ScreenEffectPresetData unread = new ScreenEffectPresetData("unread", "unread.screeneffects");
        assertEquals("the preset of screen effects 'unread' is not loaded",
                assertThrows(IllegalArgumentException.class, () -> effects.transitionTo(unread, 0f)).getMessage());
        // Without a batch, the engine loads everything
        ScreenEffectPresetData veiled = resources.getResource(ScreenEffectPresetData.class, "veiled");
        effects.transitionTo(veiled, 4f);
        assertSame(veiled.preset(), effects.preset());
        runner.frames(1);
        assertEquals(0f, veil.getAmount(), "the clock does not move");

        // Still stopped: the new value is given all the same, at once, and ends the fade of its parameter
        write("{\"effects\": {\"veil\": {\"amount\": 0.75}}}");
        resources.reload(veiled);
        runner.untilLoaded().frames(2);
        assertEquals(0.75f, veil.getAmount());
        assertSame(veiled.preset(), effects.preset());
        assertTrue(effects.isTransitioning(), "the value taken out of the file goes on with its fade");
        clock.delta = 5f;
        runner.frames(2);
        clock.delta = 0f;
        assertFalse(effects.isTransitioning());
        assertEquals(0.75f, veil.getAmount());
        runner.toEmptyScene();
    }
}
