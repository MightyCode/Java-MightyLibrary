// A color lookup table held by a 2D texture (LutStrip): size slices of size x size texels side by side, red to the
// right and green downwards in a slice, blue from one slice to the next. The table maps sRGB encoded colors: its
// texture is declared linear (data, never decoded). The two nearest slices are mixed; the first mip level is read,
// whatever the filter of the texture.
// Replaceable by a higher source (game, mod): keep the names.
vec3 lutColor(sampler2D lut, float size, vec3 color) {
    color = clamp(color, 0.0, 1.0);
    float blue = color.b * (size - 1.0);
    float slice = min(floor(blue), size - 2.0);
    // The middle of the texels of the first and of the last color of a slice
    vec2 inSlice = (color.rg * (size - 1.0) + 0.5) / size;
    vec3 low = textureLod(lut, vec2((slice + inSlice.x) / size, inSlice.y), 0.0).rgb;
    vec3 high = textureLod(lut, vec2((slice + 1.0 + inSlice.x) / size, inSlice.y), 0.0).rgb;
    return mix(low, high, blue - slice);
}

// A table parameter of a full screen effect (ScreenEffect2D.lut, uniforms name, nameFrom, nameSizes, nameMix): the
// table it fades from (sizes.y) mixed with its own (sizes.x), which is read alone once the fade is over (1)
vec3 lutFaded(sampler2D lut, sampler2D from, vec2 sizes, float fade, vec3 color) {
    vec3 graded = lutColor(lut, sizes.x, color);
    if (fade < 1.0)
        graded = mix(lutColor(from, sizes.y, color), graded, fade);
    return graded;
}
