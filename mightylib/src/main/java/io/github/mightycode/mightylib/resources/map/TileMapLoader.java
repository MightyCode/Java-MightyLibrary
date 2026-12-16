package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Map;

/**
 * Loads the tile maps of the resources (TileMap): every file of the sources whose extension has a reader of tile maps
 * (Resources.readers(): the text format of the engine, those the plugins register), named by its file name without
 * extension.
 */
public final class TileMapLoader extends ResourceLoader {

    @Override
    public Class<? extends DataType> getType() {
        return TileMap.class;
    }

    @Override
    public String getResourceNameType() {
        return "TileMap";
    }

    @Override
    public void create(Map<String, DataType> data){
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new TileMap(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        if (resources().readers().find(TileMap.class, path) == null)
            return null;

        return getFileName(path);
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof TileMap))
            return;

        TileMap tileMap = (TileMap) dataType;
        IResourceReader<TileMap> reader = resources().readers().find(TileMap.class, tileMap.path());
        if (reader == null)
            throw new ResourceException(tileMap.path() + ": no reader of tile maps for this extension (read: "
                    + String.join(", ", resources().readers().extensions(TileMap.class)) + ")");

        reader.read(tileMap, resources());
    }
}
