package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.IContentCheck;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

// The number of the layout of the file of a save, and what a file must hold not to be damaged
final class SaveFormat {
    static final String KEY = "format";
    static final int CURRENT = 1;

    // A save of a later format is whole: its copy, older, must not be read in its place
    // Called at each reading and at each write: no code of the game (conversion, object) runs here
    static final IContentCheck CHECK = content -> {
        IContentCheck.JSON.check(content);
        JSONObject json = Parse(content);
        if (Of(json) <= CURRENT)
            GameSave.FromJson(json);
    };

    private SaveFormat() {}

    static JSONObject Parse(byte[] content) {
        return new JSONObject(new String(content, StandardCharsets.UTF_8));
    }

    // The format of the file, at least 1; an IllegalArgumentException when it has none: not a save
    static long Of(JSONObject json) {
        Object format = json.opt(KEY);
        if ((format instanceof Integer || format instanceof Long) && ((Number) format).longValue() >= 1)
            return ((Number) format).longValue();
        throw new IllegalArgumentException("Not a save: \"" + KEY + "\" is " + format + ", not an integer from 1");
    }

    static int Version(JSONObject section, String namespace) {
        Object version = section.opt("version");
        if (version instanceof Integer && (Integer) version >= SaveSection.FIRST_VERSION)
            return (Integer) version;
        throw new IllegalArgumentException("Not a save: the version of the section " + namespace + " is " + version
                + ", not an integer from " + SaveSection.FIRST_VERSION);
    }
}
