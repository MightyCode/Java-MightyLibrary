// Flash of a draw: its color mixed towards the color of the flash (sRGB, the amount in the alpha: 0 unchanged, 1 the
// flash alone), its alpha kept. In the color space of the draw, like the tint. Uses utils/colorSpace.glsl, included
// before it. Replaceable by a higher source (game, mod): keep the name of the function.
vec4 flashed(vec4 color, vec4 flashColor) {
    return vec4(mix(color.rgb, colorIn(flashColor.rgb), flashColor.a), color.a);
}
