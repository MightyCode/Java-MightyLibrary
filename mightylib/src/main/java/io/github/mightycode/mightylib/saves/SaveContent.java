package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.IContentCheck;
import io.github.mightycode.mightylib.main.internal.WholeJson;
import org.json.JSONObject;

// The check of one reading of a file, as SaveFormat.CHECK, which keeps what it parsed: a save of some hundreds of KiB
// is parsed once, not once more by who reads it. One reading, on one thread
final class SaveContent implements IContentCheck {
    private final SaveDeclarations declarations;
    private long format;
    private GameSave save;

    SaveContent(SaveDeclarations declarations) {
        this.declarations = declarations;
    }

    // The file, then its copy if it is damaged: the last one checked without exception is the one given to the reader
    @Override
    public void check(byte[] content) {
        save = null;
        JSONObject json = WholeJson.Parse(content);
        format = SaveFormat.Of(json);
        if (format <= SaveFormat.CURRENT)
            save = GameSave.FromJson(json, declarations);
    }

    long format() {
        return format;
    }

    // As the file holds it, neither converted nor its objects read; null for a later format
    GameSave save() {
        return save;
    }
}
