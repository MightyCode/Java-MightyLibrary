package io.github.mightycode.mightylib.resources.svg;

/**
 * The transformation of an {@code <animateTransform>}, with the meaning of the 3 floats of each value: translate
 * (tx, ty, unused), scale (sx, sy, unused), rotate (angle in degrees, cx, cy), skewX and skewY (angle in degrees,
 * unused, unused).
 */
public enum ESVGTransformType {
    TRANSLATE,
    SCALE,
    ROTATE,
    SKEW_X,
    SKEW_Y
}
