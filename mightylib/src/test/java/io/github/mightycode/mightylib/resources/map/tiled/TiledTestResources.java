package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

// A Resources over the Tiled files of the tests (test resources "tiled/"), with the loaders the readers need
final class TiledTestResources {
    final TileSetLoader tileSets = new TileSetLoader();
    final TileMapLoader tileMaps = new TileMapLoader();
    final Resources resources;
    private final List<ResourceLoader> others;

    TiledTestResources(List<ResourceLoader> others, IResourceReader<?>... readers) {
        this(TestFiles.path("tiled"), others, readers);
    }

    TiledTestResources(Path root, List<ResourceLoader> others, IResourceReader<?>... readers) {
        this.others = others;
        List<ResourceLoader> loaders = new ArrayList<>(List.of(new TextureDataLoader(), tileSets, tileMaps));
        loaders.addAll(others);
        resources = new Resources(new Resources.AllResourcesMethod(), 1,
                ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(root)).build(), loaders,
                ResourceReaders.of(List.of(readers)));
        resources.init();
    }

    // The loader of the projects among the others, null if none
    TiledProjectLoader projectLoader() {
        for (ResourceLoader loader : others)
            if (loader instanceof TiledProjectLoader)
                return (TiledProjectLoader) loader;
        return null;
    }

    // The problems (WARNING, ERROR) logged during the action
    static List<LogEntry> problemsOf(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().ordinal() >= io.github.mightycode.mightylib.utils.ELogLevel.WARNING.ordinal())
                entries.add(entry);
        };
        Logger.AddListener(listener);
        try {
            action.run();
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries;
    }
}
