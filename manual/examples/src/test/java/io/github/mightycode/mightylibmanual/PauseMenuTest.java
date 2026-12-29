package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.RollingScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide Screens: the level stops under its pause and goes on behind the bag, the confirmation, the
// options of the game then those of the mod, the credits and the best times that roll
@MightySceneTest(config = PauseMenuTest.Config.class)
class PauseMenuTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return PauseMenu.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static PauseMenu start(SceneRunner runner) {
        runner.start(PauseMenu::new).untilLoaded().mouse(5, 5).frames(3);
        return (PauseMenu) runner.scene();
    }

    private static void key(SceneRunner runner, int key) {
        runner.key(key, 1).frames(2);
    }

    @Test
    void theLevelStopsUnderItsPause(SceneRunner runner) {
        PauseMenu scene = start(runner);
        assertTrue(scene.walked() > 0);
        runner.loseFocus().frames(2);
        float walked = scene.walked();
        runner.focusMainWindow().frames(10);
        assertEquals(walked, scene.walked());
        key(runner, GLFW_KEY_ENTER);
        runner.frames(2);
        assertTrue(scene.walked() > walked, "Resume");

        key(runner, GLFW_KEY_ESCAPE);
        key(runner, GLFW_KEY_UP);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(2, scene.screens().screens().size());
        key(runner, GLFW_KEY_ENTER);
        assertTrue(scene.isLeft());
        assertTrue(scene.screens().isEmpty());
    }

    @Test
    void theCreditsAndTheBestTimesRoll(SceneRunner runner) {
        PauseMenu scene = start(runner);
        scene.openCredits();
        runner.frames(2);
        RollingScreen credits = (RollingScreen) scene.screens().top();
        runner.frames(30);
        assertTrue(credits.scrolled() > 0);
        key(runner, GLFW_KEY_ENTER);
        assertTrue(scene.screens().isEmpty());

        PauseMenu.BestTimes times = scene.screens().open(new PauseMenu.BestTimes());
        runner.frames(2);
        // A title and three lines
        assertTrue(times.contentHeight() > 60, "height " + times.contentHeight());
        times.setSpeed(10_000);
        runner.frames(20);
        assertTrue(scene.screens().isEmpty(), "closed at its end");
    }

    @Test
    void aGamepadUnpluggedPausesOnce(SceneRunner runner) {
        PauseMenu scene = start(runner);
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        runner.frames(1);
        // Under the pause of the player: said once it closes
        key(runner, GLFW_KEY_ESCAPE);
        gamepads.disconnectVirtual(gamepad);
        runner.frames(2);
        assertEquals("Pause", ((MenuScreen) scene.screens().top()).title());
        key(runner, GLFW_KEY_ESCAPE);
        runner.frames(2);
        assertEquals("Gamepad unplugged", ((MenuScreen) scene.screens().top()).title());
        key(runner, GLFW_KEY_ENTER);
        runner.frames(3);
        assertTrue(scene.screens().isEmpty());
    }

    @Test
    void theGameGoesOnBehindTheBag(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        PauseMenu scene = start(runner);
        PauseMenu.Bag bag = scene.openBag();
        runner.frames(2);
        float walked = scene.walked();
        key(runner, GLFW_KEY_ENTER);
        assertEquals(2, bag.apples());
        assertTrue(scene.walked() > walked);
        key(runner, GLFW_KEY_ESCAPE);
        assertTrue(scene.screens().isEmpty());
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }

    @Test
    void thePauseOpensOverTheBag(SceneRunner runner) {
        PauseMenu scene = start(runner);
        PauseMenu.Bag bag = scene.openBag();
        runner.frames(2);
        runner.loseFocus().frames(2);
        assertEquals("Pause", ((MenuScreen) scene.screens().top()).title());
        float walked = scene.walked();
        runner.focusMainWindow().frames(5);
        assertEquals(walked, scene.walked());
        key(runner, GLFW_KEY_ENTER);
        assertSame(bag, scene.screens().top());
        assertEquals(3, bag.apples(), "the press that resumed ate nothing");
        runner.frames(2);
        assertTrue(scene.walked() > walked);
    }

    @Test
    void theOptionsAreThoseOfTheGame(SceneRunner runner) {
        PauseMenu scene = start(runner);
        key(runner, GLFW_KEY_ESCAPE);
        key(runner, GLFW_KEY_DOWN);
        key(runner, GLFW_KEY_ENTER);
        assertEquals(PauseMenu.OPTIONS, scene.screens().top().identifier());
        assertEquals("Back", ((MenuScreen) scene.screens().top()).menu().selected().label());
    }

    @Test
    void aModReplacesThem() {
        IPlugin none = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {}
        };
        assertEquals("The options of the hard mode", EngineRegistry.Collect(none,
                        List.of(new PauseMenu.AdventurePlugin(), new PauseMenu.HardModePlugin()))
                .screens().require(PauseMenu.OPTIONS).description());
    }
}
