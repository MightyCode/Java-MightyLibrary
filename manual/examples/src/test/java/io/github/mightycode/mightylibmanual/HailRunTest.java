package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.replay.ReplayReport;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The example of the guide Replays: a run played again, from the memory and from its file
@MightySceneTest(config = ManualTestConfig.class)
class HailRunTest {
    @AfterEach
    void stopRecording(SceneRunner runner) {
        runner.engine().engine().replays().setRecording(false);
    }

    // @start region=replayable
    @Test
    void aRunIsPlayedAgainIdentically(SceneRunner runner) {
        runner.record().start(HailRun::new).untilLoaded();
        runner.key(GLFW_KEY_LEFT, 40).ticks(300);
        runner.key(GLFW_KEY_RIGHT, 90).ticks(300);
        int flowers = ((HailRun) runner.scene()).flowers();

        runner.assertReplayable(HailRun::new);
        assertEquals(flowers, ((HailRun) runner.scene()).flowers());
    }
    // @end

    @Test
    void theFileOfATester(SceneRunner runner, @TempDir Path folder) throws IOException {
        runner.record().start(HailRun::new).untilLoaded();
        runner.key(GLFW_KEY_LEFT, 40).ticks(300).key(GLFW_KEY_F9, 1).ticks(2);
        Path file = folder.resolve("bug.replay");
        runner.engine().engine().replays().read("bug").write(file);

        // @start region=file
        Replay replay = Replay.Read(file);
        ReplayReport report = runner.replay(replay, HailRun::new);
        assertTrue(report.isIdentical(), report.toString());
        // @end
        // The tick of the key was not over when it was written
        assertEquals(300, report.ticks());
    }
}
