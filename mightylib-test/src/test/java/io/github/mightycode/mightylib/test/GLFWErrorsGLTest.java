package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.lwjgl.glfw.GLFW.glfwGetCurrentContext;
import static org.lwjgl.glfw.GLFW.glfwGetWindowAttrib;

// An error of GLFW reaches the Logger channel (the error callback of the engine), not the standard error stream
@MightySceneTest(config = SceneRunnerTest.Config.class)
class GLFWErrorsGLTest {
    @Test
    void aMisuseOfGLFWIsAnErrorOfTheChannel(SceneRunner runner) {
        runner.frames(1);
        runner.engine().expectProblem(ELogLevel.ERROR, "GLFW INVALID_ENUM: .*");

        // No window attribute has this value
        assertEquals(0, glfwGetWindowAttrib(glfwGetCurrentContext(), 0x7fff0000));
    }
}
