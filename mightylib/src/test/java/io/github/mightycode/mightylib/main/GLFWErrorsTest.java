package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.lwjgl.glfw.GLFW.*;

// The level of each GLFW error code in the Logger channel: a misuse or a failure is an error, a feature the machine
// lacks a warning
class GLFWErrorsTest {
    @Test
    void aMisuseOrAFailureIsAnError() {
        int[] errors = {GLFW_NOT_INITIALIZED, GLFW_NO_CURRENT_CONTEXT, GLFW_INVALID_ENUM, GLFW_INVALID_VALUE,
                GLFW_OUT_OF_MEMORY, GLFW_PLATFORM_ERROR, GLFW_NO_WINDOW_CONTEXT};
        for (int code : errors)
            assertEquals(ELogLevel.ERROR, GLFWErrors.level(code), GLFWErrors.name(code));
    }

    @Test
    void aMissingFeatureIsAWarning() {
        int[] warnings = {GLFW_API_UNAVAILABLE, GLFW_VERSION_UNAVAILABLE, GLFW_FORMAT_UNAVAILABLE,
                GLFW_CURSOR_UNAVAILABLE, GLFW_FEATURE_UNAVAILABLE, GLFW_FEATURE_UNIMPLEMENTED,
                GLFW_PLATFORM_UNAVAILABLE};
        for (int code : warnings)
            assertEquals(ELogLevel.WARNING, GLFWErrors.level(code), GLFWErrors.name(code));
    }

    @Test
    void anUnknownCodeIsAnErrorNamedByItsValue() {
        assertEquals(ELogLevel.ERROR, GLFWErrors.level(0x1ffff));
        assertEquals("0x1ffff", GLFWErrors.name(0x1ffff));
        assertEquals("INVALID_ENUM", GLFWErrors.name(GLFW_INVALID_ENUM));
    }
}
