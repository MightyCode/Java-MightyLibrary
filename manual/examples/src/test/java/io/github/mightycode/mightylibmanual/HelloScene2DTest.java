package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

// The example of the home page runs: loaded, drawn; the kit fails the test on an ERROR or a leak when it is left
@MightySceneTest(config = ManualTestConfig.class)
class HelloScene2DTest {
    @Test
    void theSceneRuns(SceneRunner runner) {
        runner.start(HelloScene2D::new).untilLoaded().frames(10);
        assertInstanceOf(HelloScene2D.class, runner.scene());
    }
}
