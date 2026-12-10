package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.registry.EngineRegistry;

import java.util.Arrays;

/**
 * Registers the reading of the files of Tiled for a game: the readers of the tile sets (.tsj) for the loader of the
 * tile sets of the library (LibraryLoaders.all() registers it), the loader of the projects (.tiled-project). The
 * classes and enums of the given projects complete the elements of the files: a class, a template, an object writes
 * only the values that differ from its class. Called once, by the plugin of the game.
 */
public final class Tiled {
    private Tiled() {}

    /**
     * Registers the readers in this registry (the plugin of the game, in its register).
     * @param projectPaths logical paths of the projects (.tiled-project) whose classes complete the elements, merged
     *                     in this order (a later one wins); none: the values of the files only
     */
    public static void register(EngineRegistry registry, String... projectPaths) {
        TiledProjects projects = new TiledProjects(Arrays.asList(projectPaths));
        registry.resources().add(new TiledProjectLoader());
        registry.resources().reader(new TiledTileSetReader(projects));
    }
}
