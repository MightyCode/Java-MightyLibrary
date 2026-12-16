package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.resources.IResourceReader;
import io.github.mightycode.mightylib.resources.Resources;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;

// Readers of the tests, for the tests of other packages (registry)
public final class MapReadersTestAccess {
    private MapReadersTestAccess() {}

    // Reads ".fakemap" files: a map of 2 x 1 tiles, one layer
    public static final class FakeMapReader implements IResourceReader<TileMap> {
        public final List<String> read = new ArrayList<>();

        @Override
        public Class<TileMap> type() {
            return TileMap.class;
        }

        @Override
        public List<String> extensions() {
            return List.of(".FakeMap");
        }

        @Override
        public void read(TileMap data, Resources resources) {
            read.add(data.path());
            Vector2i size = new Vector2i(2, 1);
            data.setInformation(size, new TileLayer[]{new TileLayer(size)}, null, null);
        }
    }
}
