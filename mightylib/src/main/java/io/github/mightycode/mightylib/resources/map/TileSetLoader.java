package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Map;

/**
 * Loads the tile sets of the resources (TileSet): every file of the sources whose extension has a reader of tile sets
 * (Resources.readers(): the text format of the engine, those the plugins register), named by its file name without
 * extension.
 */
public final class TileSetLoader extends ResourceLoader {

    @Override
    public Class<? extends DataType> getType() {
        return TileSet.class;
    }

    @Override
    public String getResourceNameType() {
        return "TileSet";
    }

    @Override
    public void create(Map<String, DataType> data){
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new TileSet(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        if (resources().readers().find(TileSet.class, path) == null)
            return null;

        return getFileName(path);
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof TileSet))
            return;

        TileSet tileset = (TileSet) dataType;
        IResourceReader<TileSet> reader = resources().readers().find(TileSet.class, tileset.path());
        if (reader == null)
            throw new ResourceException(tileset.path() + ": no reader of tile sets for this extension (read: "
                    + String.join(", ", resources().readers().extensions(TileSet.class)) + ")");

        reader.read(tileset, resources());
    }
}
