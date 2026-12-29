package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.WholeJson;

/**
 * Says if the content of a {@link SafeFile} is whole or damaged (truncated, filled with zeros), whoever wrote it. It
 * looks at the form only: a save of a later version of the game is not damaged. Called on any thread.
 */
@FunctionalInterface
public interface IContentCheck {
    /** One JSON object, in UTF-8. */
    IContentCheck JSON = WholeJson::Parse;

    /**
     * Returns normally for a whole content; any RuntimeException says that it is damaged, its message why. The array
     * must not be changed nor kept.
     */
    void check(byte[] content);
}
