package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The command camera sees the cameras of the targeted window: those of the scene for the main window, those
 * registered in its WindowView for a window opened by a context, and drives them there.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class CameraCommandGLTest {
    static final class OpeningScene extends Scene {
        CameraView view;
        WindowContext opened;

        @Override
        public void launch(String[] args) {
            view = new CameraView();
            opened = openWindow(new WindowConfig("Cameras").setSize(64, 64), view);
        }
    }

    // Its main 2D camera renamed, as a game whose view follows a player
    static final class CameraView extends WindowView {
        @Override
        protected void launch(String[] args) {
            camera2D().setPixelsPerUnit(16f);
            registerCamera(camera2D(), "follow");
        }
    }

    // As the console or the debug server (Commands.submit): on the window chosen by the command window, while the
    // lines run by the kit are the code of its scene, on the main window
    private static CommandResult submit(SceneRunner runner, String line) {
        CompletableFuture<CommandResult> result = runner.engine().engine().commands().submit(line);
        for (int frame = 0; frame < 10 && !result.isDone(); ++frame)
            runner.frames(1);
        assertTrue(result.isDone(), line);
        return result.join();
    }

    private static List<String> names(CommandResult result) {
        assertTrue(result.isSuccess(), result.getMessage());
        JSONArray cameras = result.getData().getJSONArray("cameras");
        List<String> names = new ArrayList<>();
        for (int i = 0; i < cameras.length(); ++i)
            names.add(cameras.getJSONObject(i).getString("name"));
        return names;
    }

    @Test
    void theCamerasOfTheTargetedWindowAreListedAndDriven(SceneRunner runner) {
        OpeningScene scene = new OpeningScene();
        runner.start(() -> scene).untilLoaded();
        runner.frames(2);

        CommandResult main = runner.execute("camera");
        assertEquals("scene", main.getData().getString("view"));
        assertFalse(names(main).contains("follow"), "the main window shows the cameras of its scene");

        assertTrue(submit(runner, "window Cameras").isSuccess());
        CommandResult second = submit(runner, "camera");
        assertEquals("CameraView", second.getData().getString("view"));
        assertEquals(List.of("main3D", "follow"), names(second));

        CommandResult moved = submit(runner, "camera follow move 3 4");
        assertTrue(moved.isSuccess(), moved.getMessage());
        assertEquals(3f, scene.view.camera2D().getCamPosRef().x, 1e-4f);
        assertEquals(4f, scene.view.camera2D().getCamPosRef().y, 1e-4f);
        JSONObject follow = submit(runner, "camera follow").getData();
        assertEquals(16.0, follow.getDouble("ppu"), 1e-6);

        assertTrue(submit(runner, "window main").isSuccess());
        assertFalse(submit(runner, "camera follow").isSuccess(), "the scene has no camera follow");
    }
}
