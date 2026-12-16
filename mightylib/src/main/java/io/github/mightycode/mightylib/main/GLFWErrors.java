package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.glfw.GLFWErrorCallback;

import static org.lwjgl.glfw.GLFW.*;

// The errors of GLFW go to the Logger channel: a misuse or a failure is an ERROR, a feature the machine or the
// platform lacks is a WARNING (the engine reports what it could not do because of it, window creation...)
final class GLFWErrors {
    private GLFWErrors() {}

    static GLFWErrorCallback callback() {
        return GLFWErrorCallback.create((code, description) ->
                Logger.Log(level(code), Logger.CATEGORY_ENGINE,
                        "GLFW " + name(code) + ": " + GLFWErrorCallback.getDescription(description), null));
    }

    static ELogLevel level(int code) {
        switch (code) {
            case GLFW_API_UNAVAILABLE:
            case GLFW_VERSION_UNAVAILABLE:
            case GLFW_FORMAT_UNAVAILABLE:
            case GLFW_CURSOR_UNAVAILABLE:
            case GLFW_FEATURE_UNAVAILABLE:
            case GLFW_FEATURE_UNIMPLEMENTED:
            case GLFW_PLATFORM_UNAVAILABLE:
                return ELogLevel.WARNING;
            default:
                return ELogLevel.ERROR;
        }
    }

    static String name(int code) {
        switch (code) {
            case GLFW_NOT_INITIALIZED: return "NOT_INITIALIZED";
            case GLFW_NO_CURRENT_CONTEXT: return "NO_CURRENT_CONTEXT";
            case GLFW_INVALID_ENUM: return "INVALID_ENUM";
            case GLFW_INVALID_VALUE: return "INVALID_VALUE";
            case GLFW_OUT_OF_MEMORY: return "OUT_OF_MEMORY";
            case GLFW_API_UNAVAILABLE: return "API_UNAVAILABLE";
            case GLFW_VERSION_UNAVAILABLE: return "VERSION_UNAVAILABLE";
            case GLFW_PLATFORM_ERROR: return "PLATFORM_ERROR";
            case GLFW_FORMAT_UNAVAILABLE: return "FORMAT_UNAVAILABLE";
            case GLFW_NO_WINDOW_CONTEXT: return "NO_WINDOW_CONTEXT";
            case GLFW_CURSOR_UNAVAILABLE: return "CURSOR_UNAVAILABLE";
            case GLFW_FEATURE_UNAVAILABLE: return "FEATURE_UNAVAILABLE";
            case GLFW_FEATURE_UNIMPLEMENTED: return "FEATURE_UNIMPLEMENTED";
            case GLFW_PLATFORM_UNAVAILABLE: return "PLATFORM_UNAVAILABLE";
            default: return "0x" + Integer.toHexString(code);
        }
    }
}
