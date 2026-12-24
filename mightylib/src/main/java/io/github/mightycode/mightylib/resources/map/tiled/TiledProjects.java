package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.source.ResourceSources;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// The projects of Tiled a game declares, by logical path, merged in their order (a later one wins)
final class TiledProjects {
    static final TiledProjects NONE = new TiledProjects(Collections.emptyList());

    private final List<String> paths;
    // The last classes made and the text of the projects they come from, shared by every file read until one changes
    private List<String> readTexts = Collections.emptyList();
    private TiledClasses readClasses = TiledClasses.NONE;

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
     * it again). Read from the files: a dependency is loaded after the data that needs it is read; the same classes
     * as long as their text is the same. Any thread.
     * @throws ResourceException naming a declared project absent from the sources
     */
    TiledClasses classes(DataType reader, Resources resources) {
        if (paths.isEmpty())
            return TiledClasses.NONE;

        List<String> texts = new ArrayList<>(paths.size());
        for (String path : paths) {
            TiledProject project = resources.getResourceByPath(TiledProject.class, path);
            if (project == null)
                throw new ResourceException("the Tiled project " + path + " declared by the game is not in the"
                        + " sources");

            reader.addDependency(project);
            texts.add(FileMethods.readString(resources.sources(), path));
        }
        return classesOf(texts);
    }

    // Under the lock: the workers that read the maps of a batch wait for one parsing instead of doing it each
    private synchronized TiledClasses classesOf(List<String> texts) {
        if (texts.equals(readTexts))
            return readClasses;

        List<TiledClasses> projects = new ArrayList<>(paths.size());
        for (int i = 0; i < paths.size(); ++i)
            projects.add(parse(texts.get(i), paths.get(i)));

        readClasses = TiledClasses.merge(projects);
        readTexts = texts;
        return readClasses;
    }

    private static TiledClasses parse(String text, String path) {
        JSONObject project;
        try {
            project = new JSONObject(text);
        } catch (JSONException e) {
            throw new ResourceException("invalid JSON in " + path, e);
        }
        return TiledClasses.parse(project, path);
    }
}
