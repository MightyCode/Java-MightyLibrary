package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.TileSet;

import java.util.List;
import java.util.Objects;

/**
 * Reads the tile sets of Tiled (.tsj): the image (a texture of textures.json found by its path), the size of the
 * tiles, the properties and class of the tile set and of each tile (completed by the classes of the projects), the
 * zones of the tiles and their animations. Each tile takes 16 ids, for the flips and rotations of the maps of Tiled.
 * A collection of images, a margin or a spacing are refused.
 */
public final class TiledTileSetReader implements IResourceReader<TileSet> {
    private final TiledProjects projects;

    // Without project: the values of the files only
    public TiledTileSetReader() {
        this(TiledProjects.NONE);
    }

    TiledTileSetReader(TiledProjects projects) {
        this.projects = Objects.requireNonNull(projects, "projects");
    }

    @Override
    public Class<TileSet> type() {
        return TileSet.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".tsj");
    }

    @Override
    public void read(TileSet tileSet, Resources resources) {
        String path = tileSet.path();
        TiledClasses classes = projects.classes(tileSet, resources);
        TiledTileSets.fill(tileSet, FileMethods.readJSONObject(resources.sources(), path), path, resources, classes,
                TiledTileSets.EUse.RESOURCE);
    }
}
