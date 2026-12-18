package io.github.mightycode.mightylib.tweaks;

import java.security.CodeSource;
import java.util.Set;

// What the declaration gives to a handle: identifier, slot number of a global or group of an instance tweak, place of
// the declaration
final class TweakKey {
    // The classes of the declaration, skipped to find the line of the game that declares
    private static final Set<Class<?>> DECLARING = Set.of(Tweaks.class, TweakKey.class, TweakRegistry.class,
            TweakGroup.class);
    private static final String ENGINE_PACKAGE = "io.github.mightycode.mightylib.";
    // Where the classes of the engine are loaded from (its jar, its classes folder): the tests and the game load theirs
    // from elsewhere; null when unknown
    private static final String ENGINE_LOCATION = LocationOf(Tweaks.class);

    final String id;
    final int index;
    final TweakGroup group;
    final String site;

    // A global tweak
    TweakKey(String id, int index, String site) {
        this.id = id;
        this.index = index;
        this.group = null;
        this.site = site;
    }

    // A tweak of a group
    TweakKey(String id, TweakGroup group, String site) {
        this.id = id;
        this.index = -1;
        this.group = group;
        this.site = site;
    }

    /**
     * The first caller outside of the engine, "File.java:42 (package.Class)", null when unknown: the line of the game
     * to change, also when the engine declares for it (a world created by the game, its gravity set by the game).
     * Captured at the declaration of a tweak of a group (always: the mode is only known with an engine) and at its new
     * default.
     */
    static String CaptureSite() {
        return CaptureSite(true);
    }

    /**
     * The line of the static field of a global, "File.java:42 (package.Class)", null when unknown: that of the engine
     * when the engine declares it (its default changes there), not the first line of the game that loaded its class.
     * Captured at the declaration (always: a global is declared before any engine).
     */
    static String CaptureGlobalSite() {
        return CaptureSite(false);
    }

    private static String CaptureSite(boolean skipEngine) {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .filter(frame -> !DECLARING.contains(frame.getDeclaringClass())
                        && !Tweak.class.isAssignableFrom(frame.getDeclaringClass())
                        && !(skipEngine && isEngineCode(frame.getDeclaringClass())))
                .findFirst()
                .map(frame -> (frame.getFileName() != null ? frame.getFileName() : "?") + ":"
                        + frame.getLineNumber() + " (" + frame.getClassName() + ")")
                .orElse(null));
    }

    // A class of the engine: in its packages and loaded from its location (a game packed with the engine in one jar
    // keeps its own packages)
    private static boolean isEngineCode(Class<?> type) {
        return ENGINE_LOCATION != null && type.getName().startsWith(ENGINE_PACKAGE)
                && ENGINE_LOCATION.equals(LocationOf(type));
    }

    private static String LocationOf(Class<?> type) {
        try {
            CodeSource source = type.getProtectionDomain().getCodeSource();
            return source == null || source.getLocation() == null ? null : source.getLocation().toString();
        } catch (SecurityException e) {
            return null;
        }
    }
}
