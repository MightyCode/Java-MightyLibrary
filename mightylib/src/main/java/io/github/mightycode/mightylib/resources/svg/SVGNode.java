package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Immutable node of the tree of an SVG file: a group ({@link SVGGroup}) or a shape ({@link SVGShape}), with its id,
 * its transformation in the space of its parent and its computed style.
 */
public abstract class SVGNode {
    private final String id;
    private final String element;
    private final Matrix3x2f transform;
    private final SVGStyle style;
    // Set once by the group that receives the node, before the document is published
    private SVGGroup parent;

    SVGNode(String id, String element, Matrix3x2f transform, SVGStyle style) {
        this.id = id;
        this.element = element;
        this.transform = transform;
        this.style = style;
    }

    void setParent(SVGGroup parent) {
        this.parent = parent;
    }

    /**
     * The {@code id} attribute, null when none. A node copied by a {@code <use>} keeps the id of its original, but only
     * the original is found by {@link SVGDocument#find(String)}.
     */
    public String id() {
        return id;
    }

    /** Name of the element in the file: "g", "use", "rect", "path"... */
    public String element() {
        return element;
    }

    /** Transformation from the space of this node to the one of its parent (read only). */
    public Matrix3x2fc transform() {
        return transform;
    }

    public SVGStyle style() {
        return style;
    }

    /** The group that holds this node, null for the root and for the shapes of a {@link SVGClipPath}. */
    public SVGGroup parent() {
        return parent;
    }

    /** Shortcut for {@code style().opacity()}. */
    public float opacity() {
        return style.opacity();
    }

    /** Shortcut for {@code style().displayed()}: false when this node and its content are not drawn. */
    public boolean displayed() {
        return style.displayed();
    }

    // Nodes of the subtree, this one included
    abstract int countNodes();

    abstract long estimatedBytes();

    @Override
    public String toString() {
        return id == null ? element : element + " #" + id;
    }
}
