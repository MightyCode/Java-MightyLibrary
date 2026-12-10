package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceLoader;

import java.util.Locale;
import java.util.Map;

/**
 * Loads the projects of Tiled of the sources (.tiled-project, TiledProject), named by their file name without
 * extension. Registered by Tiled.register.
 */
public final class TiledProjectLoader extends ResourceLoader {
    static final String EXTENSION = ".tiled-project";

    @Override
    public Class<? extends DataType> getType() {
        return TiledProject.class;
    }

    @Override
    public String getResourceNameType() {
        return "TiledProject";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new TiledProject(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        // Without case, like the extensions of the readers (ResourceReaders)
        return path.toLowerCase(Locale.ROOT).endsWith(EXTENSION) ? getFileName(path) : null;
    }

    @Override
    protected void initWithFile(DataType dataType) {
        if (!(dataType instanceof TiledProject))
            return;

        TiledProject project = (TiledProject) dataType;
        project.setClasses(TiledClasses.parse(FileMethods.readJSONObject(resources().sources(), project.path()),
                project.path()));
    }
}
