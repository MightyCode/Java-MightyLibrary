package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.TextFormat;
import org.apiguardian.api.API;
import org.joml.Vector2i;

import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Reads the text format of the engine for the tile sets (.tileset): texture by name, tile size, animations,
 * rotation and flip flags.
 */
@API(status = EXPERIMENTAL)
public final class TextTileSetReader implements IResourceReader<TileSet> {
    @Override
    public Class<TileSet> type() {
        return TileSet.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".tileset");
    }

    @Override
    public void read(TileSet tileset, Resources resources) {
        String path = tileset.path();
        String data = FileMethods.readString(resources.sources(), path);
        String[] parts = data.split("\n");

        String texture = null;
        Vector2i tileSize = null;

        boolean parameterFlip = false;
        boolean parameterRotation = false;

        int lineIndex = 0;
        while (lineIndex < parts.length) {
            String line = parts[lineIndex].trim();
            String[] lineParts = line.split(" ");
            int lineNumber = lineIndex + 1;

            switch (lineParts[0]) {
                case "texture": {
                    texture = TextFormat.word(lineParts, 1, path, lineNumber, "texture name");
                    break;
                }
                case "tilesize": {
                    tileSize = new Vector2i(
                            TextFormat.integer(lineParts, 1, path, lineNumber, "tile width"),
                            TextFormat.integer(lineParts, 2, path, lineNumber, "tile height"));
                    break;
                }
                case "animation": {
                    int numberAnimation = TextFormat.integer(lineParts, 1, path, lineNumber, "number of animations");

                    for (int i = 0; i < numberAnimation; ++i){
                        lineIndex += 1;
                        if (lineIndex >= parts.length)
                            throw TextFormat.error(path, parts.length, "expected " + numberAnimation
                                    + " animations, found " + i);
                        lineNumber = lineIndex + 1;
                        lineParts = parts[lineIndex].trim().split(" ");

                        // Each information is tileId, then pairs of (tileId, duration)
                        if ((lineParts.length - 1) % 2 != 0)
                            throw TextFormat.error(path, lineNumber, "an animation is a tile id then (tile id, duration) pairs");

                        TileSet.TileAnimation tileAnimation = new TileSet.TileAnimation(
                                TextFormat.integer(lineParts, 0, path, lineNumber, "animated tile id"),
                                (lineParts.length - 1) / 2
                        );

                        for (int j = 1; j < lineParts.length; j += 2){
                            tileAnimation.ids[j / 2] = TextFormat.integer(lineParts, j, path, lineNumber, "frame tile id");
                            tileAnimation.times[j / 2] = TextFormat.decimal(lineParts, j + 1, path, lineNumber, "frame duration");
                        }

                        tileset.addAnimation(tileAnimation.refId, tileAnimation);
                    }
                    break;
                }
                case "parameter": {
                    TextFormat.word(lineParts, 2, path, lineNumber, "rotation and flip flags");
                    parameterRotation = Boolean.parseBoolean(lineParts[1]);
                    parameterFlip = Boolean.parseBoolean(lineParts[2]);
                    break;
                }
                default:
                    // Unknown lines are ignored
                    break;
            }

            ++lineIndex;
        }

        if (texture == null || tileSize == null)
            return;

        tileset.setTileSize(texture, tileSize);

        tileset.setTileParameters(parameterRotation, parameterFlip);
    }
}
