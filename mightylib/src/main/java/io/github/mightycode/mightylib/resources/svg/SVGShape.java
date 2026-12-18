package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import org.joml.Matrix3x2f;

/**
 * Immutable shape of an SVG file: its path in the space of the node and its style. A rectangle, a circle or any basic
 * shape is already a path; {@link #element()} keeps its name.
 */
public final class SVGShape extends SVGNode {
    private final VectorPath path;
    private final SVGBasicShape basicShape;

    SVGShape(String id, String element, Matrix3x2f transform, SVGStyle style, VectorPath path,
             SVGBasicShape basicShape) {
        super(id, element, transform, style);
        this.path = path;
        this.basicShape = basicShape;
    }

    /** Never null, empty for a shape that draws nothing (zero size). */
    public VectorPath path() {
        return path;
    }

    /** The basic shape the element was written as with its lengths, null for a {@code <path>}. */
    public SVGBasicShape basicShape() {
        return basicShape;
    }

    @Override
    int countNodes() {
        return 1;
    }

    // The path may be shared by copies of a <use>: counted for each
    @Override
    long estimatedBytes() {
        return 96L + 64L + path.commandCount() + path.coordinateCount() * 4L
                + (basicShape == null ? 0 : basicShape.estimatedBytes());
    }
}
