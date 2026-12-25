package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

/** The kind of value of a parameter of a full screen effect: how it is given, sent to the shader and faded. */
public enum EScreenEffectParameter {
    /** One number between two bounds (uniform float). */
    NUMBER,
    /** Two to four numbers (uniform vec2, vec3 or vec4). */
    VECTOR,
    /** An sRGB color and its alpha (uniform vec4, as given: not decoded). */
    COLOR,
    /** A color lookup table: the name of a texture holding a strip of slices ({@link LutStrip}). */
    LUT
}
