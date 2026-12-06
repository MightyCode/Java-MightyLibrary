package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.Collections;
import java.util.List;

/**
 * Immutable clip path of an SVG file: the union of its shapes cuts what it clips. The shapes are in the space of the
 * clipped node ({@link ESVGUnits#USER_SPACE_ON_USE}) or of its bounding box ({@link ESVGUnits#OBJECT_BOUNDING_BOX}),
 * moved by {@link #transform()}; each shape has its own transformation (a {@code <use>} already applied) and its
 * {@link SVGStyle#clipRule()}.
 */
public final class SVGClipPath {
    private final String id;
    private final ESVGUnits units;
    private final Matrix3x2f transform;
    private final List<SVGShape> shapes;

    SVGClipPath(String id, ESVGUnits units, Matrix3x2f transform, List<SVGShape> shapes) {
        this.id = id;
        this.units = units;
        this.transform = transform;
        this.shapes = Collections.unmodifiableList(shapes);
    }

    public String id() {
        return id;
    }

    public ESVGUnits units() {
        return units;
    }

    /** The {@code transform} of the {@code <clipPath>} (read only). */
    public Matrix3x2fc transform() {
        return transform;
    }

    /** Shapes of the clip path (unmodifiable); empty: everything is cut. */
    public List<SVGShape> shapes() {
        return shapes;
    }

    long estimatedBytes() {
        long bytes = 96L;
        for (SVGShape shape : shapes)
            bytes += shape.estimatedBytes();
        return bytes;
    }

    @Override
    public String toString() {
        return "clipPath #" + id + " (" + shapes.size() + " shapes)";
    }
}
