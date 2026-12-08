package io.github.mightycode.mightylib.tweaks;

import java.util.Set;

// What the declaration gives to a handle: identifier, slot number of a global, place of the declaration
final class TweakKey {
    // The classes of the declaration, skipped to find the line of the game that declares
    private static final Set<Class<?>> DECLARING = Set.of(Tweaks.class, TweakKey.class, TweakRegistry.class);

    final String id;
    final int index;
    final String site;

    TweakKey(String id, int index, String site) {
        this.id = id;
        this.index = index;
        this.site = site;
    }

    /**
     * The first caller outside of the classes of the tweaks, "File.java:42 (package.Class)", null when unknown: once,
     * at the declaration (always captured: the mode is only known with an engine, and a global is declared before).
     */
    static String CaptureSite() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                .filter(frame -> !DECLARING.contains(frame.getDeclaringClass())
                        && !Tweak.class.isAssignableFrom(frame.getDeclaringClass()))
                .findFirst()
                .map(frame -> (frame.getFileName() != null ? frame.getFileName() : "?") + ":"
                        + frame.getLineNumber() + " (" + frame.getClassName() + ")")
                .orElse(null));
    }
}
