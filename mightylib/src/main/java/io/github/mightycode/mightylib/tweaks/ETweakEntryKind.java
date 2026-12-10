package io.github.mightycode.mightylib.tweaks;

/** What an entry of the tweaks is ({@link ITweakEntry#kind()}): a value, a monitor or a button. */
public enum ETweakEntryKind {
    /** A {@link Tweak}: a value read by the game, changed by the command {@code tweak} or the debug window. */
    VALUE,
    /** A {@link TweakMonitor}: a value of the game observed, read only. */
    MONITOR,
    /** A {@link TweakButton}: an action of the game run on demand. */
    BUTTON
}
