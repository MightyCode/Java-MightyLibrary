package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A layer of objects of a tile map ({@link MapObject}), read only: the game makes its entities of them, and draws
 * them between the tile layers before and after it.
 */
@API(status = EXPERIMENTAL)
public final class ObjectLayer extends MapLayer {
    private final List<MapObject> objects;

    public ObjectLayer(Attributes attributes, List<MapObject> objects) {
        super(attributes);
        this.objects = Collections.unmodifiableList(new ArrayList<>(objects));
    }

    // In the order of the file; unmodifiable
    public List<MapObject> objects() {
        return objects;
    }
}
