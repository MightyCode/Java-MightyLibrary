package io.github.mightycode.mightylib.main;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.nio.charset.StandardCharsets;

/**
 * Says if the content of a {@link SafeFile} is whole or damaged (truncated, filled with zeros), whoever wrote it. It
 * looks at the form only: a save of a later version of the game is not damaged. Called on any thread.
 */
@FunctionalInterface
public interface IContentCheck {
    /** One JSON object, in UTF-8. */
    IContentCheck JSON = IContentCheck::CheckJson;

    /**
     * Returns normally for a whole content; any RuntimeException says that it is damaged, its message why. The array
     * must not be changed nor kept.
     */
    void check(byte[] content);

    private static void CheckJson(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        // Read as the end of the text by the parser
        if (text.indexOf('\0') >= 0)
            throw new JSONException("A zero in the text");

        JSONTokener tokener = new JSONTokener(text);
        JSONObject ignored = new JSONObject(tokener);
        if (tokener.nextClean() != 0)
            throw tokener.syntaxError("Text after the end of the object");
    }
}
