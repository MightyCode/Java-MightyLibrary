package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import io.github.mightycode.mightylib.sounds.SoundOptions;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The example of the guide "Options of the player", for its screen: opened from the pause, with an option that follows
// another one, one of a type of the game, and one placed in a page of the engine
@MightySceneTest(config = OptionsMenuTest.Config.class)
class OptionsMenuTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return OptionsMenu.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static void press(SceneRunner runner, InputAction... actions) {
        for (InputAction action : actions)
            runner.press(action, 1).frames(2);
    }

    @Test
    void theOptionsAreSetFromThePause(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        EngineOptions options = runner.engine().engine().options();
        runner.start(OptionsMenu::new).untilLoaded().mouse(5, 5).frames(2);
        press(runner, MenuActions.PAUSE, MenuActions.DOWN, MenuActions.VALIDATE);
        OptionsScreen screen = assertInstanceOf(OptionsScreen.class, runner.scene().screens().top());
        assertEquals("Game", screen.page());

        // The length is skipped until the turns are timed
        press(runner, MenuActions.DOWN, MenuActions.RIGHT);
        assertEquals(220, options.get(OptionsMenu.CARD_BACK));
        assertTrue(options.isDefault(OptionsMenu.TURN_SECONDS));
        press(runner, MenuActions.UP, MenuActions.VALIDATE, MenuActions.DOWN, MenuActions.RIGHT);
        assertEquals(31, options.get(OptionsMenu.TURN_SECONDS));

        press(runner, MenuActions.BACK, MenuActions.BACK);
        assertTrue(runner.scene().screens().isEmpty());
        options.resetAll();
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }

    @Test
    void theOrderIsTheOneOfThePlugin(SceneRunner runner) {
        EngineOptions options = runner.engine().engine().options();
        assertEquals(List.of("Game", EngineOptionKeys.DISPLAY_PAGE), options.pages().subList(0, 2));
        assertEquals(List.of(EngineOptionKeys.MASTER_VOLUME, OptionsMenu.MUSIC_VOLUME),
                options.page(SoundOptions.PAGE).subList(0, 2));
        assertTrue(runner.engine().engine().resources().isExistingResource(SoundData.class, "card-move"));
    }

    @Test
    void aHueIsReadOnItsSteps() {
        OptionsMenu.HueType type = new OptionsMenu.HueType();
        assertEquals(120, type.read(118));
        assertEquals(350, type.read(900));
        assertThrows(IllegalArgumentException.class, () -> type.read("blue"));
    }
}
