package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Locale;
import java.util.Map;

/**
 * Loads the object templates of Tiled of the sources (.tj, TiledTemplate), named by their file name without
 * extension; reading one checks its file. Registered by Tiled.register.
 */
public final class TiledTemplateLoader extends ResourceLoader {
    static final String EXTENSION = ".tj";

    @Override
    public Class<? extends DataType> getType() {
        return TiledTemplate.class;
    }

    @Override
    public String getResourceNameType() {
        return "TiledTemplate";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new TiledTemplate(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        // Without case, like the extensions of the readers (ResourceReaders)
        return path.toLowerCase(Locale.ROOT).endsWith(EXTENSION) ? getFileName(path) : null;
    }

    @Override
    protected void initWithFile(DataType dataType) {
        if (!(dataType instanceof TiledTemplate))
            return;

        TiledTemplate template = (TiledTemplate) dataType;
        if (!FileMethods.readJSONObject(resources().sources(), template.path()).has("object"))
            throw TiledFormat.error(template.path(), "a template without object");
    }
}
