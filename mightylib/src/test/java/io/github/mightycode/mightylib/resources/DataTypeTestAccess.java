package io.github.mightycode.mightylib.resources;

import org.json.JSONObject;

// Puts a data in the loaded state without a Resources: for the tests of the data that only need to be loaded
// to change their behavior (the changes of a loaded map are tracked); reaches the protected hooks of a data
public final class DataTypeTestAccess {
    private DataTypeTestAccess() {
    }

    public static void markLoaded(DataType data) {
        data.loadDone(true);
    }

    // Read, then no longer wanted before its load
    public static void cancelPreload(DataType data) {
        data.setPreloaded();
        data.discard();
    }

    public static DataType reloadCopy(DataType data) {
        return data.createReloadCopy();
    }

    // A hot reload: the copy becomes the content of the data, its version increased
    public static void takeReloadedContent(DataType data, DataType copy) {
        data.takeReloadedContent(copy);
    }

    // True while the data reads a new version apart (hot reload)
    public static boolean isReloading(DataType data) {
        return data.reloadCopy != null || data.reloadWanted;
    }

    // What the resource watcher does for the files created since the start, every data accepted
    public static void discoverNewFiles(Resources resources) {
        resources.discoverNewFiles((type, data) -> true);
    }

    public static void describeDetails(DataType data, JSONObject details) {
        data.describeDetails(details);
    }

    // A copy of the references held on the data now (main thread)
    public static java.util.List<String> references(DataType data) {
        synchronized (data.references) {
            return new java.util.ArrayList<>(data.references);
        }
    }

    // The dependencies the data declared
    public static java.util.List<DataType> dependencies(DataType data) {
        return data.getDependencies();
    }

    // The loose dependencies the data declared
    public static java.util.List<DataType> looseDependencies(DataType data) {
        return data.getLooseDependencies();
    }
}
