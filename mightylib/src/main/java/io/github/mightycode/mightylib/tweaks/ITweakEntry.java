package io.github.mightycode.mightylib.tweaks;

/**
 * What the debug tools show of the tweaks, in the order of declaration: a tweakable value ({@link Tweak}), and in a
 * group ({@link TweakGroup}) a monitor ({@link TweakMonitor}) or a button ({@link TweakButton}). The identifier gives
 * its place in the tree of the tweaks: {@code game:player.speed} is the entry {@code speed} of the node
 * {@code game:player}, {@code world#2.debug.draw} the entry {@code draw} of the node {@code world#2.debug}.
 */
public interface ITweakEntry {
    /** The identifier: {@code namespace:path} for a global value, {@code group.name} in a group. */
    String id();

    /** The last part of the identifier, as the debug window names the entry ({@code speed}, {@code draw}). */
    String name();

    ETweakEntryKind kind();

    /** The group of the entry, {@code null} for a global value. */
    TweakGroup group();

    /** What the entry does, shown by the command and the debug window; empty by default. */
    String description();

    /** Where the entry is declared, {@code File.java:42 (package.Class)}; {@code null} when unknown. */
    String site();
}
