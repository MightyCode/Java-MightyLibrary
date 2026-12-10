package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;

/**
 * An object template of Tiled (.tj) as a resource: an object (and the tile set of a tile object) that the objects of
 * the maps start from, writing only what they change. A dependency of the maps that use it: a template saved again
 * reads them again. The maps read its file when they are read.
 */
public final class TiledTemplate extends SingleSourceDataType {
    public TiledTemplate(String dataName, String path) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName, path);
    }

    @Override
    protected DataType createReloadCopy() {
        return new TiledTemplate(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        // Nothing kept: the maps read the file
    }

    @Override
    protected boolean internLoad() {
        return true;
    }

    @Override
    protected void internUnload() {
        // Nothing kept
    }
}
