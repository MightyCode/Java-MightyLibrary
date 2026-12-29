package io.github.mightycode.mightylib.main.internal;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.nio.charset.StandardCharsets;

/** The reading of a file that holds one JSON object: what is cut, filled with zeros or followed by a text is refused. */
public final class WholeJson {
    private WholeJson() {}

    /** @throws JSONException when the content, in UTF-8, is not one whole object */
    public static JSONObject Parse(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        // Read as the end of the text by the parser
        if (text.indexOf('\0') >= 0)
            throw new JSONException("A zero in the text");

        JSONTokener tokener = new JSONTokener(text);
        JSONObject json = new JSONObject(tokener);
        if (tokener.nextClean() != 0)
            throw tokener.syntaxError("Text after the end of the object");
        return json;
    }
}
