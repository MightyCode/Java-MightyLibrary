package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Set;
import java.util.function.Consumer;

// The properties of a map object as a factory of the engine reads them: an unknown or invalid one is a WARNING that
// names the object, its default kept
final class MapObjectProperties {
    private final String kind;
    private final MapObject object;
    private final MapProperties properties;

    // kind: what the messages call the object ("Sound" object 3); a property that is not known is told at once
    MapObjectProperties(String kind, MapObject object, Set<String> known) {
        this.kind = kind;
        this.object = object;
        properties = object.properties();
        for (String name : properties.names()) {
            if (!known.contains(name))
                warn("unknown property " + name + ", ignored");
        }
    }

    boolean has(String name) {
        return properties.has(name);
    }

    // The text of a property, null when it is absent, empty or not a string (the resource of a file property would not
    // be loaded with the map)
    String text(String name) {
        String text = properties.type(name) == EPropertyType.STRING ? properties.getString(name, "") : "";
        return text.isEmpty() ? null : text;
    }

    boolean bool(String name, boolean defaultValue) {
        if (!properties.has(name))
            return defaultValue;
        if (properties.type(name) == EPropertyType.BOOL)
            return properties.getBool(name, defaultValue);
        warn(name + " is not a boolean, " + defaultValue + " kept");
        return defaultValue;
    }

    // Given to a setting, which refuses the values that mean nothing
    void number(String name, Consumer<Float> setting) {
        if (!properties.has(name))
            return;
        EPropertyType type = properties.type(name);
        if (type != EPropertyType.FLOAT && type != EPropertyType.INT) {
            warn(name + " is not a number, its default kept");
            return;
        }
        try {
            setting.accept(properties.getFloat(name, Float.NaN));
        } catch (IllegalArgumentException e) {
            warn(name + ": " + e.getMessage() + "; its default kept");
        }
    }

    void warn(String message) {
        Logger.Warn(Logger.CATEGORY_ENTITIES, kind + " object " + object.id()
                + (object.name().isEmpty() ? "" : " (" + object.name() + ")") + ": " + message);
    }
}
