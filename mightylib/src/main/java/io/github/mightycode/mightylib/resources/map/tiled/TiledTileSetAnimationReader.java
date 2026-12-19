package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileSetAnimations;
import io.github.mightycode.mightylib.resources.texture.TextureData;

import java.util.List;
import java.util.Objects;

/**
 * Reads a tile set of Tiled (.tsj) as a set of animations: the texture of the tile set and a clip per tile
 * ({@link TileSetAnimations}: its animation of Tiled, or the tile alone), so that an entity made from a tile object is
 * drawn by its tile. Registered by {@link Tiled#register}, beside the reader of the tile sets: the same file is both a
 * tile set and a set of animations of its name; the clips are made only when the set is loaded.
 */
public final class TiledTileSetAnimationReader implements IResourceReader<AnimationSetData> {
    private final TiledProjects projects;

    // Without project: the values of the files only
    public TiledTileSetAnimationReader() {
        this(TiledProjects.NONE);
    }

    TiledTileSetAnimationReader(TiledProjects projects) {
        this.projects = Objects.requireNonNull(projects, "projects");
    }

    @Override
    public Class<AnimationSetData> type() {
        return AnimationSetData.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".tsj");
    }

    @Override
    public void read(AnimationSetData data, Resources resources) {
        String path = data.path();
        TiledClasses classes = projects.classes(data, resources);
        // Read outside the registry: its tiles counted from the file (columns, tilecount), not from its texture
        TileSet tileSet = new TileSet(data.getDataName(), path);
        TextureData texture = TiledTileSets.fill(tileSet, FileMethods.readJSONObject(resources.sources(), path), path,
                resources, classes, TiledTileSets.EUse.ANIMATIONS);
        data.setContent(texture.getDataName(), TileSetAnimations.clips(tileSet));
    }
}
