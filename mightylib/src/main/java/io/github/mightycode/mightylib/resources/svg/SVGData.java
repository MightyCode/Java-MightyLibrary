package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.SingleSourceDataType;
import org.json.JSONObject;

import java.util.Map;

/**
 * An SVG file as a resource: its tree ({@link SVGDocument}), read on the workers, reloaded while the previous version
 * stays usable. No GL element: the renderers draw the tree. The fallback (named {@link Resources#FALLBACK_NAME}) is a
 * 16 x 16 black and magenta checkerboard.
 */
public final class SVGData extends SingleSourceDataType {
    // Written by the loader on a worker, read on any thread once loaded
    private volatile SVGDocument document;
    // The fallback: its document is generated, never read from a file
    private final boolean generated;

    public SVGData(String name, String path) {
        this(name, path, false);
    }

    private SVGData(String name, String path, boolean generated) {
        super(TYPE_SET_UP.THREAD_CONTEXT, name, path);
        this.generated = generated;
    }

    static SVGData fallback() {
        return new SVGData(Resources.FALLBACK_NAME, null, true);
    }

    // The loader gives the tree it read
    void setDocument(SVGDocument document) {
        this.document = document;
    }

    /** The tree of the file, never null once the data is loaded; null before, or after it is unloaded. */
    public SVGDocument document() {
        return document;
    }

    @Override
    protected boolean internLoad() {
        if (generated && document == null)
            document = FallbackSVG.document();
        return document != null;
    }

    @Override
    protected void internUnload() {
        document = null;
    }

    // Read but no longer wanted before being loaded: the tree read by the loader is not kept
    @Override
    protected void internCancelPreload() {
        if (!generated)
            document = null;
    }

    @Override
    protected DataType createReloadCopy() {
        return generated ? null : new SVGData(getDataName(), path());
    }

    @Override
    protected void swapContent(DataType copy) {
        SVGData other = (SVGData) copy;
        SVGDocument previous = document;
        document = other.document;
        other.document = previous;
    }

    @Override
    public long estimatedCpuBytes() {
        SVGDocument current = document;
        return current != null ? current.estimatedBytes() : super.estimatedCpuBytes();
    }

    @Override
    protected void describeDetails(JSONObject details) {
        SVGDocument current = document;
        if (current == null)
            return;
        details.put("size", current.width() + " x " + current.height());
        if (current.hasViewBox())
            details.put("viewBox", current.viewBoxX() + " " + current.viewBoxY() + " " + current.viewBoxWidth() + " "
                    + current.viewBoxHeight());
        details.put("nodes", current.nodeCount());
        details.put("paths", current.pathCount());
        details.put("coordinates", current.coordinateCount());
        details.put("gradients", current.gradients().size());
        details.put("clipPaths", current.clipPaths().size());
        if (!current.problems().isEmpty())
            details.put("unsupported", problemSummary(current.problems()));
    }

    // "element <text> (x2), property filter": the problems of a document in one line
    static String problemSummary(Map<String, Integer> problems) {
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Integer> entry : problems.entrySet()) {
            if (builder.length() > 0)
                builder.append(", ");
            builder.append(entry.getKey());
            if (entry.getValue() > 1)
                builder.append(" (x").append(entry.getValue()).append(')');
        }
        return builder.toString();
    }
}
