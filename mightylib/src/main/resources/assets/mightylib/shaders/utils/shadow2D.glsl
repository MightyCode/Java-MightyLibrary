// Shadows of the 2D lighting (Lighting2D, Light2D.setShadows): the occlusion image of the lighting on the sampler
// mlOcclusion (one channel, a red above one half where the light stops, Lighting2D.OCCLUSION_UNIT for the lights of
// the engine), its texture cleared to 0 outside the part drawn. Coordinates in texels of that texture (x right, y up
// from its bottom row, 1 per texel: IOcclusion2D.toOcclusion). Replaceable by a higher source (game, mod): keep the
// name of the function.
uniform sampler2D mlOcclusion;

bool mlOccluded(ivec2 texel, ivec2 size) {
    if (texel.x < 0 || texel.y < 0 || texel.x >= size.x || texel.y >= size.y)
        return false;
    return texelFetch(mlOcclusion, texel, 0).r > 0.5;
}

// 1 when the light at light reaches the fragment, 0 in the shadow (hard shadows). The path is walked from the light
// to the fragment one texel at a time along its longer axis: the run of opaque texels that holds the light is skipped
// (a light inside a wall); then the fragment is lit when the opaque texels met form a single run that ends at the
// fragment, no longer than depth texels along the path (its real length: the same depth straight or in diagonal; the
// face of a wall lit to that depth). A thin wall never lets light through.
float shadow2D(vec2 fragment, vec2 light, float depth) {
    ivec2 size = textureSize(mlOcclusion, 0);
    vec2 delta = fragment - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    vec2 stepDelta = steps > 0 ? delta / float(steps) : vec2(0.0);
    // Texels of the path per step: 1 along an axis, up to the square root of 2 in diagonal
    float stepLength = length(stepDelta);
    bool leftLight = false;
    int wall = 0;
    for (int i = 0; i <= steps; ++i) {
        bool opaque = mlOccluded(ivec2(floor(light + stepDelta * float(i))), size);
        if (!leftLight) {
            leftLight = !opaque;
            continue;
        }
        if (opaque) {
            ++wall;
            if (float(wall) * stepLength > depth)
                return 0.0;
        } else if (wall > 0) {
            // A wall crossed before the fragment
            return 0.0;
        }
    }
    return 1.0;
}
