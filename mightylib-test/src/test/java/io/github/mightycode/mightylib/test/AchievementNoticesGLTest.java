package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.AchievementNotices;
import io.github.mightycode.mightylib.achievements.IAchievementNotices;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/** The notices of the engine: over the scene and its screens, one after the other, then nothing left. */
@MightySceneTest(config = AchievementNoticesGLTest.Config.class,
        sources = {"src/test/resources/texture-unload", HeardSounds.SCREEN_SOUNDS})
class AchievementNoticesGLTest {
    private static final String PAINTING = "unloadedPainting";
    private static final Achievement PAINTED = Achievement.of("test_notices:painted").label("Painted")
            .icon(PAINTING);
    private static final Achievement PLAIN = Achievement.of("test_notices:plain").label("Plain");
    private static final Achievement LOST = Achievement.of("test_notices:lost").label("Lost").icon("noSuchIcon");
    private static final String TITLE = "Trophy";
    // Nothing else in these scenes has this color
    private static final int GREEN = 0x00FF00;
    // Frames of the engine under test: 60 each second
    private static final int SECOND = 60;

    private static final List<String> HEARD = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new TextureUnloadGLTest.Config().get()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "test_notices"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.achievements().register(PAINTED, PLAIN, LOST);
                            registry.services().replace(EngineServices.ACHIEVEMENT_NOTICES,
                                    engine -> new AchievementNotices(engine).setTitle(TITLE).setSeconds(1)
                                            .setSound("validate")
                                            .setBackground(new ColorDrawable(new Color4f(0, 1, 0, 1))));
                            HeardSounds.Wrap(registry, sound -> HEARD.add(sound.getDataName()));
                        }
                    });
        }
    }

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private SceneRunner runner;
    private Engine engine;

    private void start(SceneRunner runner) {
        this.runner = runner;
        engine = runner.engine().engine();
        runner.start(Stage::new).untilLoaded();
        assertTrue(runner.execute("achievement reset --all").isSuccess());
        HEARD.clear();
    }

    private IAchievementNotices notices() { return engine.service(EngineServices.ACHIEVEMENT_NOTICES); }

    private List<String> texts() {
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : engine.drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    private boolean isShown(Achievement achievement) { return texts().contains(achievement.label()); }

    private boolean isPaintingHeld() {
        return engine.resources().getResource(TextureData.class, PAINTING).isLoaded();
    }

    // The background of the notice, in a quarter of the window
    private boolean isGreenIn(CapturedImage image, boolean left, boolean up) {
        int width = image.width() / 2, height = image.height() / 2;
        for (int y = 0; y < height; y += 2) {
            for (int x = 0; x < width; x += 2) {
                if (image.rgb(left ? x : x + width, up ? y : y + height) == GREEN)
                    return true;
            }
        }
        return false;
    }

    @Test
    void aNoticeIsInItsCornerThenNothingIsLeft(SceneRunner runner) {
        start(runner);
        runner.frames(2);
        Map<String, Integer> before = runner.leakSnapshot();
        engine.achievements().unlock(PAINTED);
        runner.frames(SECOND / 2);
        assertTrue(texts().containsAll(List.of(TITLE, "Painted")), texts().toString());
        assertTrue(isPaintingHeld());
        assertEquals(List.of("validate"), HEARD);
        CapturedImage image = runner.capture();
        assertTrue(isGreenIn(image, false, true), "at the right of the top");
        assertFalse(isGreenIn(image, true, true) || isGreenIn(image, true, false) || isGreenIn(image, false, false));

        runner.frames(SECOND);
        assertEquals(List.of(), texts());
        image = runner.capture();
        assertFalse(isGreenIn(image, false, true));
        runner.assertNoLeak(before);
    }

    @Test
    void theNextOneWaitsEvenInAPauseUnderAScreen(SceneRunner runner) {
        start(runner);
        runner.scene().screens().open(new MenuScreen().setTitle("Menu").add("Resume"));
        runner.frames(2);
        engine.time().game().pause();
        engine.achievements().unlock(PAINTED);
        engine.achievements().unlock(PLAIN);
        runner.frames(SECOND / 2);
        assertTrue(isShown(PAINTED) && texts().contains("Menu"), texts().toString());
        assertFalse(isShown(PLAIN));
        assertTrue(isGreenIn(runner.capture(), false, true), "over the veil of the screen, which would darken it");

        runner.frames(SECOND);
        assertTrue(isShown(PLAIN), texts().toString());
        assertFalse(isShown(PAINTED));
        runner.frames(SECOND);
        assertFalse(isShown(PLAIN));
        assertEquals(List.of("validate", "validate"), HEARD);
    }

    @Test
    void aNoticeGoesOnInTheNextScene(SceneRunner runner) {
        start(runner);
        engine.achievements().unlock(PLAIN);
        runner.frames(5);
        runner.start(Stage::new).untilLoaded().frames(2);
        assertTrue(isShown(PLAIN), texts().toString());
    }

    // A scene may have its own virtual size
    @Test
    void aNoticeStaysInItsCornerWhenTheVirtualSizeChanges(SceneRunner runner) {
        start(runner);
        Window window = engine.contexts().requireMainWindow().getWindow();
        Vector2i size = new Vector2i(window.getInfo().getVirtualSizeRef());
        ((AchievementNotices) notices()).setCorner(EDirection.RightDown);
        try {
            engine.achievements().unlock(PLAIN);
            runner.frames(5);
            assertTrue(isGreenIn(runner.capture(), false, false));

            window.setVirtualSize(size.x / 4, size.y / 4);
            runner.frames(2);
            CapturedImage image = runner.capture();
            assertTrue(isGreenIn(image, false, false), "at the right of the bottom");
            assertFalse(isGreenIn(image, true, true));
        } finally {
            window.setVirtualSize(size.x, size.y);
            ((AchievementNotices) notices()).setCorner(EDirection.RightUp);
        }
    }

    // As one unlocked at the start of the engine, whose first tick asks the sound
    @Test
    void theSoundWaitsUntilItIsLoaded(SceneRunner runner) {
        start(runner);
        AchievementNotices early = new AchievementNotices(engine).setSound("move");
        runner.engine().run(() -> {
            early.show(PLAIN);
            early.update();
        });
        assertEquals(List.of(), HEARD);
        runner.engine().loadUntilDone();
        runner.engine().run(() -> {
            early.update();
            early.update();
            // Not unload: it would release the sound of those of the engine too, of the same owner
            early.setShown(false);
            engine.resources().release(SoundData.class, "move", "achievement notices");
        });
        assertEquals(List.of("move"), HEARD);
    }

    @Test
    void notShownTheyAreUnlockedAllTheSame(SceneRunner runner) {
        start(runner);
        engine.achievements().unlock(PAINTED);
        engine.achievements().unlock(PLAIN);
        runner.frames(5);
        notices().setShown(false);
        try {
            engine.achievements().unlock(LOST);
            runner.frames(5);
            assertEquals(List.of(), texts());
            assertTrue(engine.achievements().isUnlocked(LOST));
        } finally {
            notices().setShown(true);
        }
        runner.frames(5);
        assertEquals(List.of(), texts(), "those which waited are dropped");
    }

    @Test
    void anUnknownIconIsToldOnce(SceneRunner runner) {
        start(runner);
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("noSuchIcon"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            notices().show(LOST);
            notices().show(LOST);
            runner.frames(SECOND / 2);
            assertTrue(isShown(LOST));
            runner.frames(SECOND);
            assertTrue(isShown(LOST));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void theSettingsRefuseWhatCannotBeShown(SceneRunner runner) {
        AchievementNotices notices = new AchievementNotices(runner.engine().engine());
        assertThrows(IllegalArgumentException.class, () -> notices.setCorner(EDirection.Up));
        assertThrows(IllegalArgumentException.class, () -> notices.setSeconds(0));
        assertThrows(IllegalArgumentException.class, () -> notices.setSeconds(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> notices.setFontSize(0));
    }
}
