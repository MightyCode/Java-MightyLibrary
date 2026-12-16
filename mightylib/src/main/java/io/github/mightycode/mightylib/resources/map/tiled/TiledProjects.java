package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.source.ResourceSources;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// The projects of Tiled a game declares, by logical path, merged in their order (a later one wins)
final class TiledProjects {
    static final TiledProjects NONE = new TiledProjects(Collections.emptyList());

    private final List<String> paths;

    TiledProjects(List<String> paths) {
        List<String> logical = new ArrayList<>(paths.size());
        for (String path : paths)
            logical.add(ResourceSources.normalize(path));
        this.paths = Collections.unmodifiableList(logical);
    }

    List<String> paths() {
        return paths;
    }

    /**
     * The classes of the projects for a data read now, each project a dependency of it (a project saved again reads
     * it again). Read from the files: a dependency is loaded after the data that needs it is read.
     * @throws ResourceException naming a declared project absent from the sources
     */
    TiledClasses classes(DataType reader, Resources resources) {
        if (paths.isEmpty())
            return TiledClasses.NONE;

        List<TiledClasses> projects = new ArrayList<>(paths.size());
        for (String path : paths) {
            TiledProject project = resources.getResourceByPath(TiledProject.class, path);
            if (project == null)
                throw new ResourceException("the Tiled project " + path + " declared by the game is not in the"
                        + " sources");

            reader.addDependency(project);
            projects.add(TiledClasses.parse(FileMethods.readJSONObject(resources.sources(), path), path));
        }
        return TiledClasses.merge(projects);
    }
}
