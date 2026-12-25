package io.github.mightycode.mightylib.algorithms.wavefunctioncollapse;

import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import org.joml.Vector2i;

import java.util.*;

public final class WaveFunctionCollapseGrid {
    private final TileMap map;
    private final Vector2i mapSize;

    private final WaveCollapseRules rule;

    private final List<Integer>[][] availableTiles;

    private final Random random;

    private boolean finished = false;
    private final Map<Integer, List<Vector2i>> minimumPossibleTilePositions;

    /**
     * An empty grid; every choice is drawn from this generator: the same seed gives the same map.
     */
    public WaveFunctionCollapseGrid(WaveCollapseRules rule, TileMap map, Vector2i mapSize, Random random) {
        this.random = Objects.requireNonNull(random, "random");
        this.rule = rule;
        this.map = map;
        this.mapSize = mapSize;

        TileLayer layer = new TileLayer(mapSize);

        TileLayer[] layers = new TileLayer[1];
        layers[0] = layer;

        map.setInformation(mapSize, layers, null, null);
        // A new layer is filled with the tile 0: the cells are empty until they are collapsed
        for (int y = 0; y < mapSize.y; ++y)
            for (int x = 0; x < mapSize.x; ++x)
                layer.setTileType(x, y, -1);

        availableTiles = newTileLists(mapSize.y, mapSize.x);
        for (int y = 0; y < mapSize.y; ++y) {
            for (int x = 0; x < mapSize.x; ++x) {
                availableTiles[y][x] = new ArrayList<>();
            }
        }

        minimumPossibleTilePositions = new TreeMap<>();

        init();
    }

    private void init() {
        Set<Integer> listOfTile = rule.getInitialRule().getAvailableIds(WaveCollapseRules.Rule.initialPosition());
        minimumPossibleTilePositions.clear();
        List<Vector2i> positions = new ArrayList<>();

        // Add all possible tiles to each cell
        for (int y = 0; y < mapSize.y; ++y) {
            for (int x = 0; x < mapSize.x; ++x) {
                // Copy the list of tile
                availableTiles[y][x].clear();
                availableTiles[y][x].addAll(listOfTile);
                positions.add(new Vector2i(x, y));
            }
        }

        minimumPossibleTilePositions.put(listOfTile.size(), positions);
    }

    public void reset(){
        for (int x = 0; x < mapSize.x; ++x) {
            for (int y = 0; y < mapSize.y; ++y) {
                map.setTileType(0, x, y, -1);
            }
        }

        init();

        finished = false;
    }

    public void forceTileType(int x, int y, int tileId){
        // The cell is decided: it must not be drawn again by the algorithm
        List<Vector2i> sameSize = minimumPossibleTilePositions.get(availableTiles[y][x].size());
        if (sameSize != null) {
            sameSize.removeIf(pos -> pos.x == x && pos.y == y);
            if (sameSize.isEmpty())
                minimumPossibleTilePositions.remove(availableTiles[y][x].size());
        }

        setTileAt(x, y, tileId);
    }

    private void setTileAt(int x, int y, int tileId){
        map.setTileType(0, x, y, tileId);

        if (tileId != -1) {
            availableTiles[y][x].clear();

            WaveCollapseRules.Rule ruleToApply = rule.getRule(tileId);

            for (Vector2i direction : ruleToApply.getDirections()) {
                // Only keep for the direction tile the corresponding list
                Set<Integer> availableTile = ruleToApply.getAvailableIds(direction);

                Vector2i newPos = new Vector2i(x, y).add(direction);

                if (newPos.x < 0 || newPos.x >= mapSize.x || newPos.y < 0 || newPos.y >= mapSize.y)
                    continue;

                if (!availableTiles[newPos.y][newPos.x].isEmpty()) {
                    int oldSize = availableTiles[newPos.y][newPos.x].size();

                    availableTiles[newPos.y][newPos.x].retainAll(availableTile);

                    int newSize = availableTiles[newPos.y][newPos.x].size();

                    if (oldSize != newSize) {
                        // For all element in map with old size, remove the position if vector x and y match
                        List<Vector2i> positions = minimumPossibleTilePositions.get(oldSize);

                        for (int i = 0; i < positions.size(); ++i) {
                            Vector2i pos = positions.get(i);

                            if (pos.x == newPos.x && pos.y == newPos.y) {
                                positions.remove(i);
                                break;
                            }
                        }

                        if (positions.isEmpty())
                            minimumPossibleTilePositions.remove(oldSize);

                        // Add the new position to the new size list
                        if (!minimumPossibleTilePositions.containsKey(newSize))
                            minimumPossibleTilePositions.put(newSize, new ArrayList<>());

                        minimumPossibleTilePositions.get(newSize).add(newPos);

                    }
                }
            }
        }
    }

    private Vector2i getNextTileToCompute(){
        // Return a tile from the minimum key of the map

        if (minimumPossibleTilePositions.isEmpty())
            return null;

        Map.Entry<Integer, List<Vector2i>> minimum = minimumPossibleTilePositions.entrySet().iterator().next();
        int minKey = minimum.getKey();
        List<Vector2i> positions = minimum.getValue();
        if (positions.isEmpty())
            return null;

        // Take and remove
        int index = random.nextInt(positions.size());
        Vector2i pos = positions.get(index);
        positions.remove(index);

        if (positions.isEmpty())
            minimumPossibleTilePositions.remove(minKey);

        return pos;
    }

    public void waveFunctionAlgorithm() {
        Vector2i currentPosition = getNextTileToCompute();

        while (currentPosition != null){
            int chosenTile = -1;

            if (!availableTiles[currentPosition.y][currentPosition.x].isEmpty())
                chosenTile = availableTiles[currentPosition.y][currentPosition.x].get(
                        random.nextInt(availableTiles[currentPosition.y][currentPosition.x].size()));

            setTileAt(currentPosition.x, currentPosition.y, chosenTile);

            // Select the minimum available point by its list size, if there is no available point, return null
            currentPosition = getNextTileToCompute();
        }

        finished = true;
    }

    // Generic arrays can't be created directly
    @SuppressWarnings("unchecked")
    private static List<Integer>[][] newTileLists(int height, int width) {
        return new ArrayList[height][width];
    }

    // Collapses n cells (fewer when there are not enough left)
    public void waveFunctionAlgorithmStep(int n) {
        for (int i = 0; i < n; ++i) {
            Vector2i currentPosition = getNextTileToCompute();
            if (currentPosition == null) {
                finished = true;
                return;
            }

            int chosenTile = -1;

            if (!availableTiles[currentPosition.y][currentPosition.x].isEmpty())
                chosenTile = availableTiles[currentPosition.y][currentPosition.x].get(
                        random.nextInt(availableTiles[currentPosition.y][currentPosition.x].size()));

            setTileAt(currentPosition.x, currentPosition.y, chosenTile);
        }
    }

    public boolean isFinished(){
        return finished;
    }
}
