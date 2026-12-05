package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FileMethods;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.Map;
import java.util.Objects;

/**
 * Loads the SVG files of the resources ({@link SVGData}), named after their file without extension, from any folder.
 * Optional: registered by {@code LibraryLoaders.all()}. A file that uses what the reader does not support is read
 * without it, with one WARNING that lists what was left out; a malformed file fails (WARNING) and its users get the
 * fallback.
 */
public final class SVGDataLoader extends ResourceLoader {
    @Override
    public Class<? extends DataType> getType() {
        return SVGData.class;
    }

    @Override
    public String getResourceNameType() {
        return "SVGData";
    }

    @Override
    public void create(Map<String, DataType> data) {
        exploreResourcesFile(data, "");
    }

    @Override
    public void fileDetected(Map<String, DataType> data, String currentPath, String name) {
        data.put(name, new SVGData(name, currentPath));
    }

    @Override
    public String filterFile(String path) {
        if (Objects.equals(getFileExtension(path), ".svg"))
            return getFileName(path);
        return null;
    }

    @Override
    public DataType createFallback() {
        return SVGData.fallback();
    }

    @Override
    protected void initWithFile(DataType dataType) {
        if (!(dataType instanceof SVGData))
            return;
        SVGData data = (SVGData) dataType;
        String content = FileMethods.readString(resources().sources(), data.path());
        SVGDocument document;
        try {
            document = SVGReader.read(content);
        } catch (ResourceException e) {
            throw new ResourceException(data.path() + ": " + e.getMessage(), e);
        }
        if (!document.problems().isEmpty())
            Logger.Warn(Logger.CATEGORY_RESOURCES, warning(data.path(), document));
        data.setDocument(document);
    }

    static String warning(String path, SVGDocument document) {
        return "SVG file " + path + ": not supported or invalid, left out: "
                + SVGData.problemSummary(document.problems());
    }
}
