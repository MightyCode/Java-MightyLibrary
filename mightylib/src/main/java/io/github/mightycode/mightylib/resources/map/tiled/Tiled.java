package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.registry.EngineRegistry;

import java.util.Arrays;

/**
 * Registers the reading of the files of Tiled for a game: the readers of the maps (.tmj) and of the tile sets (.tsj)
 * for the loaders of the maps and the tile sets of the library (LibraryLoaders.all() registers them), the reader of
 * the tile sets as sets of animations (a clip per tile, {@link TiledTileSetAnimationReader}), the reader of
 * the worlds (.world) for the loader of the worlds of the engine, the loaders of the projects (.tiled-project) and of
 * the object templates (.tj). The classes and enums of the given projects
 * complete the elements of the files: a class, a template, an object writes only the values that differ from its
 * class. Called once, by the plugin of the game.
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
        registry.resources().add(new TiledTemplateLoader());
        registry.resources().reader(new TiledTileSetReader(projects));
        registry.resources().reader(new TiledTileSetAnimationReader(projects));
        registry.resources().reader(new TiledMapReader(projects));
        registry.resources().reader(new TiledWorldReader());
    }
}
