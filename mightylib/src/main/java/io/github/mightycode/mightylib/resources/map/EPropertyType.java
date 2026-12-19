package io.github.mightycode.mightylib.resources.map;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The type of a value of {@link MapProperties}.
 */
@API(status = EXPERIMENTAL)
public enum EPropertyType {
    BOOL,
    INT,
    FLOAT,
    STRING,
    // A color, 0xAARRGGBB
    COLOR,
    // A logical path of the sources, resolved relative to the file that writes it
    FILE,
    // The id of an object of the same map (TileMap.object), 0 for none
    OBJECT,
    // Nested properties (MapProperties of a class)
    CLASS,
    // Values without names, in order, of any type (MapPropertyList)
    LIST
}
