package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;

import java.util.Collections;
import java.util.List;

/**
 * Immutable group of an SVG file and its children in drawing order: a {@code <g>}, the root {@code <svg>}, an
 * {@code <a>}, a {@code <use>} (whose only child is the copy of what it refers to) or the {@code <symbol>} it shows.
 */
public final class SVGGroup extends SVGNode {
    private final List<SVGNode> children;

    SVGGroup(String id, String element, Matrix3x2f transform, SVGStyle style, List<SVGNode> children) {
        super(id, element, transform, style);
        this.children = Collections.unmodifiableList(children);
        for (SVGNode child : children)
            child.setParent(this);
    }

    /** The children in drawing order (unmodifiable). */
    public List<SVGNode> children() {
        return children;
    }

    @Override
    int countNodes() {
        int count = 1;
        for (SVGNode child : children)
            count += child.countNodes();
        return count;
    }

    @Override
    long estimatedBytes() {
        long bytes = 96L + children.size() * 8L;
        for (SVGNode child : children)
            bytes += child.estimatedBytes();
        return bytes;
    }
}
