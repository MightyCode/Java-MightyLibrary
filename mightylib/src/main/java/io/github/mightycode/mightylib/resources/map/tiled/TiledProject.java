package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import io.github.mightycode.mightylib.resources.map.MapProperties;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * A project of Tiled (.tiled-project) as a resource: its classes (members, defaults, what they are used as) and enums.
 * The readers of the maps and the tile sets read the projects the game declares (Tiled.register), each a dependency
 * of what they read: a project saved again reads them again.
 */
public final class TiledProject extends SingleSourceDataType {
    private volatile TiledClasses classes = TiledClasses.NONE;

    public TiledProject(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    void setClasses(TiledClasses classes) {
        this.classes = classes;
    }

    @Override
    protected DataType createReloadCopy() {
        return new TiledProject(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        TiledProject other = (TiledProject) copy;
        TiledClasses previous = classes;
        classes = other.classes;
        other.classes = previous;
    }

    @Override
    protected boolean internLoad() {
        return true;
    }

    @Override
    protected void internUnload() {
        classes = TiledClasses.NONE;
    }

    // The classes of the project, in its order
    public Set<String> classNames() {
        return classes.classNames();
    }

    // The default values of a class (its members), EMPTY for an unknown class
    public MapProperties classDefaults(String className) {
        return classes.defaults(className);
    }

    // What a class can be used as ("map", "layer", "object", "tile", "tileset", "property"...), empty if unknown
    public Set<String> classUsage(String className) {
        TiledClasses.ClassType type = classes.classType(className);
        return type == null ? Collections.emptySet() : type.useAs;
    }

    // The enums of the project, in its order
    public Set<String> enumNames() {
        return classes.enumNames();
    }

    // The values of an enum, empty if unknown
    public List<String> enumValues(String enumName) {
        TiledClasses.EnumType type = classes.enumType(enumName);
        return type == null ? Collections.emptyList() : type.values;
    }

    // True if the values of the enum are stored as integers (their index, or flags), false as text or if unknown
    public boolean enumStoredAsInt(String enumName) {
        TiledClasses.EnumType type = classes.enumType(enumName);
        return type != null && type.storedAsInt;
    }

    TiledClasses classes() {
        return classes;
    }
}
