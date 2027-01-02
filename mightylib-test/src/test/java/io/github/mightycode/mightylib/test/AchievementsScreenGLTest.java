package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.services.EngineServices;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** The ready-made screen of the achievements: its rows, by each device alone, and what is unlocked meanwhile. */
@MightySceneTest(config = AchievementsScreenGLTest.Config.class, sources = "src/test/resources/texture-unload")
class AchievementsScreenGLTest {
    private static final String PAINTING = "unloadedPainting";
    private static final PlayerCounter COINS = PlayerCounter.of("test_list:coins");
    private static final Achievement FIRST = Achievement.of("test_list:first").label("First steps")
            .description("Leave the village").icon(PAINTING);
    private static final Achievement RICH = Achievement.counted("test_list:rich", COINS, 10).label("Rich")
            .description("Ten coins");
    private static final Achievement SECRET = Achievement.of("test_list:secret").label("Under the stairs")
            .description("Find the cellar").hidden();
    private static final int MORE = 20;
    private static final int ALL = 3 + MORE;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new TextureUnloadGLTest.Config().get()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "test_list"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.achievements().register(FIRST, RICH, SECRET);
                            for (int i = 0; i < MORE; ++i)
                                registry.achievements().register(Achievement.of("test_list:more_" + i)
                                        .label("More " + i));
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
    private EngineAchievements achievements;
    private AchievementsScreen screen;

    private void start(SceneRunner runner) {
        this.runner = runner;
        achievements = runner.engine().engine().achievements();
        runner.start(Stage::new).untilLoaded();
        // Their notices write texts too
        runner.engine().engine().service(EngineServices.ACHIEVEMENT_NOTICES).setShown(false);
        assertTrue(runner.execute("achievement reset --all").isSuccess());
        runner.mouse(2, 2).frames(2);
    }

    private void open(SceneRunner runner) {
        start(runner);
        screen = runner.scene().screens().open(new AchievementsScreen());
        runner.frames(3);
        assertTrue(screen.isLaunched());
    }

    private List<String> texts() {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text());
        return texts;
    }

    private GUI selected() { return screen.group().selected(); }

    private Button back() {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button)
                return (Button) element;
        }
        return fail("No button");
    }

    private boolean isClosed() { return runner.scene().screens().isEmpty(); }

    private static float middleOf(float from, float to) { return (from + to) / 2; }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    @Test
    void aRowTellsWhatThePlayerHas(SceneRunner runner) {
        start(runner);
        Map<String, Integer> before = runner.leakSnapshot();
        achievements.unlock(FIRST);
        achievements.add(COINS, 3);
        screen = runner.scene().screens().open(new AchievementsScreen());
        runner.frames(3);

        // At once: it does not wait for its icons
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Achievements", "1 / " + ALL, "First steps", "Leave the village",
                LocalDate.now().toString(), "Rich", "Ten coins", "3 / 10", "Hidden achievement", "More 0")),
                texts.toString());
        assertFalse(texts.contains("Under the stairs") || texts.contains("Find the cellar"), texts.toString());
        runner.engine().loadUntilDone();
        runner.frames(2);
        assertTrue(runner.engine().engine().resources().getResource(TextureData.class, PAINTING).isLoaded());

        screen.close();
        runner.frames(3);
        assertTrue(isClosed());
        runner.assertNoLeak(before);
    }

    @Test
    void itsTextsAreThoseOfTheGame(SceneRunner runner) {
        start(runner);
        screen = runner.scene().screens().open(new AchievementsScreen().setTitle("Trophies").setHiddenLabel("???")
                .setBackLabel("Leave").setFontSize(12));
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Trophies", "???")), texts.toString());
        assertEquals("Leave", back().label());
    }

    @Test
    void whatIsUnlockedMeanwhileIsShown(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_DOWN);
        float top = bounds(selected()).y;
        achievements.add(COINS, 4);
        assertTrue(texts().contains("4 / 10"));

        achievements.unlock(SECRET);
        List<String> texts = texts();
        assertTrue(texts.containsAll(List.of("Under the stairs", "Find the cellar", "1 / " + ALL)), texts.toString());
        assertFalse(texts.contains("Hidden achievement"), texts.toString());
        assertEquals(top, bounds(selected()).y, "the same row is selected");

        achievements.add(COINS, 6);
        texts = texts();
        assertTrue(texts.contains("2 / " + ALL), texts.toString());
        assertFalse(texts.contains("10 / 10"), "its day instead: " + texts);
    }

    // By the keyboard or the gamepad: what validates it still closes the screen
    @Test
    void whatIsUnlockedMeanwhileLeavesTheSelectionAndTheScroll(SceneRunner runner) {
        open(runner);
        screen.group().select(back());
        achievements.unlock(SECRET);
        assertTrue(texts().contains("Under the stairs"));
        assertSame(back(), selected());

        screen.group().select(screen.group().elements().get(0));
        runner.frames(2);
        Vector4f row = bounds(selected());
        runner.mouse(middleOf(row.x, row.z), middleOf(row.y, row.w)).frames(2).scroll(0, -5).frames(2);
        assertFalse(texts().contains("First steps"));
        achievements.unlock(FIRST);
        List<String> texts = texts();
        assertTrue(texts.contains("2 / " + ALL), texts.toString());
        assertFalse(texts.contains("First steps"), "the list does not go back to the row selected: " + texts);
        press(GLFW_KEY_ESCAPE);
        assertTrue(isClosed());
    }

    private static Vector4f bounds(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        return bounds;
    }

    @Test
    void aGamepadAlone(SceneRunner runner) {
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            open(runner);
            assertTrue(texts().contains("First steps"));
            assertFalse(texts().contains("More " + (MORE - 1)));
            for (int i = 1; i < ALL; ++i)
                button(gamepad, Gamepad.BUTTON_DPAD_DOWN);
            assertTrue(texts().contains("More " + (MORE - 1)), "scrolled to the last one");
            assertFalse(texts().contains("First steps"));
            // A row answers nothing
            button(gamepad, Gamepad.BUTTON_SOUTH);
            assertFalse(isClosed());

            button(gamepad, Gamepad.BUTTON_DPAD_DOWN);
            assertSame(back(), selected());
            button(gamepad, Gamepad.BUTTON_SOUTH);
            assertTrue(isClosed());
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    private void button(Gamepad gamepad, int button) {
        gamepad.simulateButton(button, 1);
        runner.frames(2);
    }

    @Test
    void theMouseAlone(SceneRunner runner) {
        open(runner);
        GUI first = selected();
        Vector4f row = bounds(screen.group().elements().get(1));
        runner.click(GLFW_MOUSE_BUTTON_LEFT, middleOf(row.x, row.z), middleOf(row.y, row.w)).frames(2);
        assertNotSame(first, selected());
        assertFalse(isClosed());

        runner.scroll(0, -5).frames(2);
        assertFalse(texts().contains("First steps"));
        Vector4f button = bounds(back());
        runner.click(GLFW_MOUSE_BUTTON_LEFT, middleOf(button.x, button.z), middleOf(button.y, button.w)).frames(2);
        assertTrue(isClosed());
    }

    @Test
    void theRegistryOpensItAndTheKeyboardClosesIt(SceneRunner runner) {
        start(runner);
        screen = assertInstanceOf(AchievementsScreen.class,
                runner.scene().screens().open(AchievementsScreen.IDENTIFIER));
        runner.frames(3);
        press(GLFW_KEY_ESCAPE);
        assertTrue(isClosed());
    }
}
