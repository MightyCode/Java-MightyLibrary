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

// The path from the light to a target, walked one texel at a time along its longer axis, the run of opaque texels that
// holds the light skipped (a light inside a wall): 0 when it meets an opaque texel after that run, 1 when it reaches
// the target in the clear, 2 when it never leaves that run.
int mlWalk(vec2 light, vec2 target, ivec2 size) {
    vec2 delta = target - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    vec2 stepDelta = steps > 0 ? delta / float(steps) : vec2(0.0);
    bool leftLight = false;
    for (int i = 0; i <= steps; ++i) {
        bool opaque = mlOccluded(ivec2(floor(light + stepDelta * float(i))), size);
        if (!leftLight)
            leftLight = !opaque;
        else if (opaque)
            return 0;
    }
    return leftLight ? 1 : 2;
}

// 1 when the light at light reaches the fragment, 0 in the shadow (hard shadows). A fragment in the clear is lit when
// the path from the light meets no opaque texel (mlWalk). A fragment in an opaque texel is lit as the surface above
// it: the first clear texel back from it toward the light, along x or along y, no farther than depth texels, the light
// not being behind that texel, and that texel reached by the light. The face of a wall is lit on a band of that depth
// whatever the angle of the light and of the face (a turned occluder has an even band), a block or a platform thinner
// than it is lit whole, the shadow cast on a face darkens its band too. The wall that holds the light is lit whole. A
// thin wall never lets light through.
float shadow2D(vec2 fragment, vec2 light, float depth) {
    ivec2 size = textureSize(mlOcclusion, 0);
    ivec2 texel = ivec2(floor(fragment));
    if (!mlOccluded(texel, size))
        return mlWalk(light, fragment, size) == 1 ? 1.0 : 0.0;
    ivec2 origin = ivec2(floor(light));
    if (mlOccluded(origin, size) && mlWalk(light, fragment, size) == 2)
        return 1.0;
    ivec2 back = -ivec2(sign(vec2(texel - origin)));
    // No farther back than the light
    ivec2 reach = min(ivec2(int(floor(depth))), abs(texel - origin));
    // The fragment is the k-th texel under a face when the k-th texel back from it is the first clear one. The faces
    // are searched before any walk: a walk inside this loop would be run at each of its turns
    ivec2 found = ivec2(0);
    int last = max(reach.x, reach.y);
    for (int k = 1; k <= last; ++k) {
        if (found.x == 0 && k <= reach.x && !mlOccluded(texel + ivec2(back.x * k, 0), size))
            found.x = k;
        if (found.y == 0 && k <= reach.y && !mlOccluded(texel + ivec2(0, back.y * k), size))
            found.y = k;
    }
    if (found.x == 0 && found.y == 0)
        return 0.0;
    // The nearer face first
    ivec2 byX = texel + ivec2(back.x * found.x, 0);
    ivec2 byY = texel + ivec2(0, back.y * found.y);
    bool xFirst = found.x != 0 && (found.y == 0 || found.x <= found.y);
    if (mlWalk(light, vec2(xFirst ? byX : byY) + 0.5, size) == 1)
        return 1.0;
    if (found.x == 0 || found.y == 0)
        return 0.0;
    return mlWalk(light, vec2(xFirst ? byY : byX) + 0.5, size) == 1 ? 1.0 : 0.0;
}
