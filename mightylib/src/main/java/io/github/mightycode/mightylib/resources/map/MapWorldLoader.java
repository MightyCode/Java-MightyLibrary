package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Map;

/**
 * Loads the worlds of tile maps of the resources (MapWorld): every file of the sources whose extension has a reader of
 * worlds (Resources.readers(): Tiled's .world once Tiled.register is called), named by its file name without
 * extension. Registered by the engine: without a reader it finds nothing.
 */
public final class MapWorldLoader extends ResourceLoader {

    @Override
    public Class<? extends DataType> getType() {
        return MapWorld.class;
    }

    @Override
    public String getResourceNameType() {
        return "MapWorld";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new MapWorld(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        if (resources().readers().find(MapWorld.class, path) == null)
            return null;

        return getFileName(path);
    }

    @Override
    public void initWithFile(DataType dataType) {
        if (!(dataType instanceof MapWorld))
            return;

        MapWorld world = (MapWorld) dataType;
        IResourceReader<MapWorld> reader = resources().readers().find(MapWorld.class, world.path());
        if (reader == null)
            throw new ResourceException(world.path() + ": no reader of map worlds for this extension (read: "
                    + String.join(", ", resources().readers().extensions(MapWorld.class)) + ")");

        reader.read(world, resources());
    }
}
