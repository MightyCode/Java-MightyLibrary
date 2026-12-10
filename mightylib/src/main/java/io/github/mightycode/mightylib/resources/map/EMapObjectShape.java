package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The shape of a {@link MapObject} or a {@link TileShape}: its box is always given, its points for a polygon or a
 * polyline.
 */
@API(status = EXPERIMENTAL)
public enum EMapObjectShape {
    RECTANGLE,
    // A box of size 0
    POINT,
    // The ellipse inscribed in the box
    ELLIPSE,
    // Closed, its points relative to the top left of the box
    POLYGON,
    // Open, its points relative to the top left of the box
    POLYLINE,
    // A tile of a tile set drawn in the box (objects only)
    TILE
}
