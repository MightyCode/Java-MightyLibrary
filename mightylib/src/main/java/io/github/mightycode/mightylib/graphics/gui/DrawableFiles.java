package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.utils.Logger;

// The files the drawings show: a drawing of the GUI does not load its file, the batch of the scene does
final class DrawableFiles {
    private DrawableFiles() {}

    // WARNING when nothing loads this file (not loaded, and wanted by no batch, owner or data): its drawing would stay
    // empty or show the fallback without a word. A file still loading or failed has its own messages. True when warned
    static boolean WarnIfNotLoaded(DataType file, Class<? extends IGUIDrawable> drawable) {
        if (file.isLoaded() || file.isReferenced())
            return false;

        Logger.Warn(Logger.CATEGORY_RESOURCES, drawable.getSimpleName() + ": the file " + file.getDataName()
                + " is drawn but not loaded, add it to a batch of the scene");
        return true;
    }
}
