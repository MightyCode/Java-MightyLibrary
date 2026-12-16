package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.TextFormat;
import org.apiguardian.api.API;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * Reads the text format of the engine for the tile maps (.tilemap): size, layers by category, tile sets by name, and
 * the pixels per unit of the grid of the map (line {@code pixelsPerUnit <number>}, the property pixelsPerUnit of
 * TileMap.pixelsPerUnit; the project's without it).
 */
@API(status = EXPERIMENTAL)
public final class TextTileMapReader implements IResourceReader<TileMap> {
    @Override
    public Class<TileMap> type() {
        return TileMap.class;
    }

    @Override
    public List<String> extensions() {
        return List.of(".tilemap");
    }

    @Override
    public void read(TileMap tileMap, Resources resources) {
        String path = tileMap.path();
        String data = FileMethods.readString(resources.sources(), path);
        String[] parts = data.split("\n");
        int lineIndex = 0;

        Vector2i layerSize = null;
        int numberOfBackLayers, numberOfForLayers;

        TileLayer[] layers = null;

        ArrayList<String> layersCategories = new ArrayList<>();
        ArrayList<Integer> layersCategoriesBeginIndex = new ArrayList<>();
        // 0: not declared, the pixels per unit of the project
        float pixelsPerUnit = 0f;

        while (lineIndex < parts.length) {
            String[] linePart = parts[lineIndex].trim().split(" ");

            ++lineIndex;
            int lineNumber = lineIndex;
            if (linePart.length == 0)
                continue;

            switch (linePart[0]) {
                case "tileset": {
                    String tilesetName = TextFormat.word(linePart, 1, path, lineNumber, "tileset name");
                    TileSet tileset = resources.getResource(TileSet.class, tilesetName);
                    int startId = 0;

                    if (linePart.length >= 3)
                        startId = TextFormat.integer(linePart, 2, path, lineNumber, "first tile id") - 1;

                    tileMap.addTileset(tileset, startId);
                    break;
                }
                case "pixelsPerUnit": {
                    pixelsPerUnit = TextFormat.decimal(linePart, 1, path, lineNumber, "pixels per unit");
                    if (!(pixelsPerUnit > 0f) || Float.isInfinite(pixelsPerUnit))
                        throw TextFormat.error(path, lineNumber, "the pixels per unit must be a number > 0");
                    break;
                }
                case "layerSize": {
                    layerSize = new Vector2i(
                            TextFormat.integer(linePart, 1, path, lineNumber, "map width"),
                            TextFormat.integer(linePart, 2, path, lineNumber, "map height"));
                    if (layerSize.x < 0 || layerSize.y < 0)
                        throw TextFormat.error(path, lineNumber, "the map size can't be negative");
                    break;
                }
                case "layerNumber": {
                    numberOfBackLayers = TextFormat.integer(linePart, 1, path, lineNumber, "number of back layers");
                    numberOfForLayers = TextFormat.integer(linePart, 2, path, lineNumber, "number of front layers");
                    if (numberOfBackLayers < 0 || numberOfForLayers < 0)
                        throw TextFormat.error(path, lineNumber, "the number of layers can't be negative");

                    layers = new TileLayer[numberOfBackLayers + numberOfForLayers];
                    break;
                }
                case "layerCategory": {
                    layersCategories.add(TextFormat.word(linePart, 1, path, lineNumber, "category name"));
                    if (linePart.length >= 3)
                        layersCategoriesBeginIndex.add(TextFormat.integer(linePart, 2, path, lineNumber, "category first layer"));
                    else
                        layersCategoriesBeginIndex.add(0);

                    break;
                }
                case "layer": {
                    int layerNumber = TextFormat.integer(linePart, 1, path, lineNumber, "layer number");

                    if (layers == null || layerSize == null)
                        throw TextFormat.error(path, lineNumber,
                                "the map size and the number of layers must come before the layers");
                    if (layerNumber < 0 || layerNumber >= layers.length)
                        throw TextFormat.error(path, lineNumber, "layer " + layerNumber
                                + " is out of range (" + layers.length + " layers)");

                    layers[layerNumber] = new TileLayer(layerSize);

                    for (int y = 0; y < layerSize.y; ++y) {
                        if (lineIndex >= parts.length)
                            throw TextFormat.error(path, parts.length, "layer " + layerNumber
                                    + " needs " + layerSize.y + " rows, found " + y);

                        String[] Xs = parts[lineIndex].trim().split(" ");
                        if (Xs.length < layerSize.x)
                            throw TextFormat.error(path, lineIndex + 1, "row needs " + layerSize.x
                                    + " tiles, found " + Xs.length);

                        for (int x = 0; x < layerSize.x; ++x) {
                            layers[layerNumber].setTileType(x, y,
                                    TextFormat.integer(Xs, x, path, lineIndex + 1, "tile id") - 1);
                        }

                        lineIndex += 1;
                    }
                    break;
                }
                default:
                    // Unknown lines are ignored
                    break;
            }
        }

        if (layers == null || layerSize == null)
            throw new ResourceException("bad format in " + path + ": missing layerSize or layerNumber");

        for (int i = 0; i < layers.length; ++i)
            if (layers[i] == null)
                throw new ResourceException("bad format in " + path + ": layer " + i + " is not described");

        if (pixelsPerUnit > 0f)
            tileMap.setProperties(MapProperties.builder().decimal("pixelsPerUnit", pixelsPerUnit).build());
        tileMap.setInformation(layerSize, layers,
                layersCategories.toArray(new String[0]),
                layersCategoriesBeginIndex.stream().mapToInt(i -> i).toArray());
    }
}
