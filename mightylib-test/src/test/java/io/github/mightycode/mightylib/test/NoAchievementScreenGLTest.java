package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** The screen of the achievements in a game that has none. */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class NoAchievementScreenGLTest {
    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    @Test
    void itSaysSoAndCanBeClosed(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded();
        AchievementsScreen screen = runner.scene().screens().open(new AchievementsScreen().setNoneLabel("None yet"));
        runner.frames(3);
        List<String> texts = runner.engine().engine().drawnTexts().last().stream().map(DrawnTexts.Entry::text)
                .collect(Collectors.toList());
        assertTrue(texts.containsAll(List.of("Achievements", "None yet")), texts.toString());
        assertFalse(texts.contains("0 / 0"), texts.toString());
        assertInstanceOf(Button.class, screen.group().selected());
    }
}
