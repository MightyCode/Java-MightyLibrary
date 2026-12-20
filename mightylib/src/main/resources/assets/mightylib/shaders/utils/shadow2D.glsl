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
// fragment, no deeper than depth texels from the face the light entered it by (measured across that face, whatever the
// angle of the light: the face of a wall is lit on a band of that depth, a block or a platform thinner than it is lit
// whole). A thin wall never lets light through.
float shadow2D(vec2 fragment, vec2 light, float depth) {
    ivec2 size = textureSize(mlOcclusion, 0);
    vec2 delta = fragment - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    vec2 stepDelta = steps > 0 ? delta / float(steps) : vec2(0.0);
    bool leftLight = false;
    bool inWall = false;
    ivec2 previous = ivec2(floor(light));
    ivec2 entry = ivec2(0);
    // The axes the depth is measured on: x for a wall entered by a vertical face, y by a horizontal one, the
    // smaller of both at a corner
    bvec2 axes = bvec2(false);
    for (int i = 0; i <= steps; ++i) {
        ivec2 texel = ivec2(floor(light + stepDelta * float(i)));
        bool opaque = mlOccluded(texel, size);
        if (!leftLight) {
            leftLight = !opaque;
            previous = texel;
            continue;
        }
        if (!opaque) {
            // A wall crossed before the fragment
            if (inWall)
                return 0.0;
            previous = texel;
            continue;
        }
        if (!inWall) {
            inWall = true;
            entry = texel;
            bool movedX = texel.x != previous.x;
            bool movedY = texel.y != previous.y;
            if (movedX && movedY) {
                // A step in diagonal: the face is the one of the clear texel the path came by
                bool byColumn = !mlOccluded(ivec2(previous.x, texel.y), size);
                bool byRow = !mlOccluded(ivec2(texel.x, previous.y), size);
                axes = byColumn == byRow ? bvec2(true) : bvec2(byColumn, byRow);
            } else {
                axes = bvec2(movedX, movedY);
            }
        }
        // Texels from the face entered, the first one inside being 1: it only grows along the path
        ivec2 inside = abs(texel - entry) + 1;
        int deep = axes.x && axes.y ? min(inside.x, inside.y) : (axes.x ? inside.x : inside.y);
        if (float(deep) > depth)
            return 0.0;
    }
    return 1.0;
}
