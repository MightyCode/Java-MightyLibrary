package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// The knight of the export of Aseprite: walks and turns with the arrows, attacks on Space, back to idle; the events of
// the frames reach the entity in their order
@MightySceneTest(config = DemoTestConfig.class)
class AnimationEvents2DTest {
    @Test
    void theStateMachineAndTheEventsFollowTheInputs(SceneRunner runner) {
        runner.start("AnimationEvents2D").untilLoaded();
        AnimationEvents2D scene = assertInstanceOf(AnimationEvents2D.class, runner.scene());
        runner.frames(2);
        assertEquals("idle", scene.state());
        float start = scene.knightX();

        runner.hold(ActionId.MOVE_LEFT_2D).frames(40);
        assertEquals("walk", scene.state());
        assertTrue(scene.isTurnedLeft());
        assertTrue(scene.knightX() < start);
        assertTrue(scene.events().stream().anyMatch(event -> event.endsWith("walk frame 1: step")), scene.events()
                .toString());

        runner.release(ActionId.MOVE_LEFT_2D).frames(2);
        assertEquals("idle", scene.state());
        float stopped = scene.knightX();

        runner.key(GLFW_KEY_SPACE, 1).frames(2);
        assertEquals("attack", scene.state());
        runner.hold(ActionId.MOVE_RIGHT_2D).frames(10);
        assertEquals(stopped, scene.knightX(), "no move during the attack");
        assertTrue(scene.isTurnedLeft(), "not turned during the attack");
        runner.release(ActionId.MOVE_RIGHT_2D).frames(40);
        assertEquals("idle", scene.state(), "back at the end of the attack");
        List<String> events = scene.events();
        int swing = indexOf(events, "attack frame 1: swing");
        int hit = indexOf(events, "attack frame 2: hit");
        int end = indexOf(events, "attack: end");
        assertTrue(end < hit && hit < swing, "newest first: " + events);
    }

    private static int indexOf(List<String> events, String suffix) {
        for (int i = 0; i < events.size(); ++i) {
            if (events.get(i).endsWith(suffix))
                return i;
        }
        fail(suffix + " not in " + events);
        return -1;
    }
}
