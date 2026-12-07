package io.github.mightycode.mightylib.main.internal;


import io.github.mightycode.mightylib.utils.Logger;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The windowing system GLFW runs on, and what it allows. Wayland lets the compositor place the windows: a program
 * can neither read nor set their position, nor make one float above the others, nor give it an icon (GLFW reports
 * GLFW_FEATURE_UNAVAILABLE). The engine asks here before such calls instead of letting them fail.
 * The system property named by PROPERTY (-Dmightylib.glfw.platform=x11|wayland|win32|cocoa|null) chooses the platform,
 * otherwise GLFW takes the best one (Wayland in a Wayland session).
 */
public final class WindowPlatform {
    public static final String PROPERTY = "mightylib.glfw.platform";

    // Written after each glfwInit of the process, read by the windows of every engine: GLFW may run on another thread
    // after a glfwTerminate
    private static volatile int platform = GLFW_ANY_PLATFORM;

    // glfwInit calls of the process. Under Wayland, libdecor (window decorations) loads its GTK plugin at the first
    // one, and GTK cannot be initialized again once glfwTerminate unloaded it (crash or hang in gtk_init_check): the
    // next ones (test kit, an engine created again) go without libdecor
    private static final AtomicInteger INITS = new AtomicInteger();

    private WindowPlatform() {}

    // Before glfwInit: libdecor only at the first one, and the platform asked by the system property, if any and supported
    public static void applyInitHint() {
        int previousInits = INITS.getAndIncrement();
        glfwInitHint(GLFW_WAYLAND_LIBDECOR, LibdecorHint(previousInits));
        if (previousInits == 1)
            Logger.Info(Logger.CATEGORY_ENGINE, "GLFW initialized again in this process: Wayland windows without libdecor decorations");

        String wanted = System.getProperty(PROPERTY);
        if (wanted == null || wanted.isEmpty())
            return;

        int hint = Parse(wanted);
        if (hint == GLFW_ANY_PLATFORM) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "Unknown " + PROPERTY + " \"" + wanted + "\": GLFW chooses the platform");
            return;
        }
        if (!glfwPlatformSupported(hint)) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "GLFW platform \"" + wanted + "\" not supported here: GLFW chooses the platform");
            return;
        }

        glfwInitHint(GLFW_PLATFORM, hint);
    }

    // After glfwInit
    public static void readPlatform() {
        platform = glfwGetPlatform();
        Logger.Info(Logger.CATEGORY_ENGINE, "GLFW platform : " + Name());
    }

    // GLFW_WAYLAND_LIBDECOR hint for a glfwInit after previousInits others in the process
    public static int LibdecorHint(int previousInits) {
        return previousInits == 0 ? GLFW_WAYLAND_PREFER_LIBDECOR : GLFW_WAYLAND_DISABLE_LIBDECOR;
    }

    public static int Parse(String name) {
        switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "x11": return GLFW_PLATFORM_X11;
            case "wayland": return GLFW_PLATFORM_WAYLAND;
            case "win32": return GLFW_PLATFORM_WIN32;
            case "cocoa": return GLFW_PLATFORM_COCOA;
            case "null": return GLFW_PLATFORM_NULL;
            default: return GLFW_ANY_PLATFORM;
        }
    }

    public static String Name() {
        switch (platform) {
            case GLFW_PLATFORM_X11: return "X11";
            case GLFW_PLATFORM_WAYLAND: return "Wayland";
            case GLFW_PLATFORM_WIN32: return "Win32";
            case GLFW_PLATFORM_COCOA: return "Cocoa";
            case GLFW_PLATFORM_NULL: return "Null";
            default: return "unknown";
        }
    }

    public static boolean IsWayland() { return platform == GLFW_PLATFORM_WAYLAND; }

    // Window position readable and settable (centering, coming back to a place, screen of a window)
    public static boolean CanPlaceWindows() { return !IsWayland(); }

    // A window kept above the others (dialogs above their parent outside Windows)
    public static boolean CanFloatWindows() { return !IsWayland(); }

    public static boolean CanSetWindowIcon() { return !IsWayland(); }
}
