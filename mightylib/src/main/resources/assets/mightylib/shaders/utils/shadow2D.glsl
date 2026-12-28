// Shadows of the 2D lighting (Lighting2D, Light2D.setShadows): the occlusion image of the lighting on the sampler
// mlOcclusion (one channel, a red above one half where the light stops, Lighting2D.OCCLUSION_UNIT for the lights of
// the engine), its texture cleared to 0 outside the part drawn. Coordinates in texels of that texture (x right, y up
// from its bottom row, 1 per texel: IOcclusion2D.toOcclusion). Replaceable by a higher source (game, mod): keep the
// names of the two functions, shadow2D and softShadow2D.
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

// How far past a clear texel the path of the light is followed to know that it goes on into an occluder
const int ML_FACE_STEPS = 16;

// True when the light lights the face beside the clear texel at target: its path reaches that texel without meeting
// an opaque one (as mlWalk), then goes on into an opaque texel within ML_FACE_STEPS texels. A path that leaves the
// occluder behind (a face turned away, reached around its end) lights nothing.
bool mlLightsFace(vec2 light, vec2 target, ivec2 size) {
    vec2 delta = target - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    if (steps == 0)
        return true;
    vec2 stepDelta = delta / float(steps);
    bool leftLight = false;
    for (int i = 0; i <= steps + ML_FACE_STEPS; ++i) {
        bool opaque = mlOccluded(ivec2(floor(light + stepDelta * float(i))), size);
        if (i > steps) {
            if (opaque)
                return true;
        } else if (!leftLight) {
            leftLight = !opaque;
        } else if (opaque) {
            return false;
        }
    }
    return false;
}

// The four ways along x and along y
const ivec2 ML_WAYS[4] = ivec2[4](ivec2(-1, 0), ivec2(0, -1), ivec2(1, 0), ivec2(0, 1));

// The faces above an opaque texel: how far the first clear texel is along each way, no farther than depth texels
// (0: none). Searched before any walk: a walk inside this loop would be run at each of its turns.
ivec4 mlFaces(ivec2 texel, float depth, ivec2 size) {
    ivec4 found = ivec4(0);
    // No face is farther than the size of the image (clear out of it), whatever the depth asked
    int reach = int(min(floor(depth), float(max(size.x, size.y))));
    for (int k = 1; k <= reach && any(equal(found, ivec4(0))); ++k) {
        for (int way = 0; way < 4; ++way) {
            if (found[way] == 0 && !mlOccluded(texel + ML_WAYS[way] * k, size))
                found[way] = k;
        }
    }
    return found;
}

// True when a point that gives light reaches the fragment: in the clear (opaque false) by a path that meets no opaque
// texel, in an occluder by lighting one of the faces above it
bool mlReached(vec2 fragment, vec2 light, bool opaque, ivec4 faces, ivec2 size) {
    if (!opaque)
        return mlWalk(light, fragment, size) == 1;
    ivec2 texel = ivec2(floor(fragment));
    for (int way = 0; way < 4; ++way) {
        if (faces[way] > 0 && mlLightsFace(light, vec2(texel + ML_WAYS[way] * faces[way]) + 0.5, size))
            return true;
    }
    return false;
}

// 1 when the light at light reaches the fragment, 0 in the shadow (hard shadows). A fragment in the clear is lit when
// the path from the light meets no opaque texel (mlWalk). A fragment in an opaque texel is lit as the face above it:
// along x and along y, both ways, the first clear texel no farther than depth texels is the one before a face, and
// the fragment is lit when the light lights one of these faces (mlLightsFace). The face of a wall is lit on a band of
// that depth whatever the angle of the light and of the face (a turned occluder has an even band), a block or a
// platform thinner than it is lit whole, a face turned away stays dark, the shadow cast on a face darkens its band
// too. The wall that holds the light is lit whole. A thin wall never lets light through.
float shadow2D(vec2 fragment, vec2 light, float depth) {
    ivec2 size = textureSize(mlOcclusion, 0);
    ivec2 texel = ivec2(floor(fragment));
    bool opaque = mlOccluded(texel, size);
    if (opaque && mlOccluded(ivec2(floor(light)), size) && mlWalk(light, fragment, size) == 2)
        return 1.0;
    ivec4 faces = opaque ? mlFaces(texel, depth, size) : ivec4(0);
    return mlReached(fragment, light, opaque, faces, size) ? 1.0 : 0.0;
}

// The part of the way from the center of a source to one of its points that is clear of occluders, from 0 to 1
float mlClearPart(vec2 light, vec2 reach, ivec2 size) {
    int steps = int(ceil(max(abs(reach.x), abs(reach.y))));
    for (int i = 1; i <= steps; ++i) {
        if (mlOccluded(ivec2(floor(light + reach * (float(i) / float(steps)))), size))
            return float(i - 1) / float(steps);
    }
    return 1.0;
}

// The points of a source tried for a fragment, then the steps that find where the shadow begins between two of them
const int ML_SOURCE_POINTS = 5;
const int ML_EDGE_STEPS = 3;

// The part of a source with a size that reaches the fragment, from 0 (in the shadow) to 1: a soft edge between the
// two, as wide as the source seen from the occluder. The source: its center, the segment from it to one of its ends
// and its radius (0, 0 and 0: a point, shadow2D), in texels. Points are taken across the source as the fragment sees
// it, those behind an occluder left out: a source that touches a wall never lights the other side. They are all alike
// for most fragments; in the soft edge only, the place where the shadow begins is searched between two points that
// differ (halved at each step), so that the edge is smooth for a few paths more. The occluder that holds the center is
// lit as by a point.
float softShadow2D(vec2 fragment, vec2 light, float depth, vec2 segment, float radius) {
    vec2 toward = fragment - light;
    float far = length(toward);
    ivec2 size = textureSize(mlOcclusion, 0);
    if (length(segment) + radius < 0.5 || far < 1e-3 || mlOccluded(ivec2(floor(light)), size))
        return shadow2D(fragment, light, depth);

    vec2 across = vec2(-toward.y, toward.x) / far;
    vec2 reach = across * radius + (dot(segment, across) < 0.0 ? -segment : segment);
    vec2 from = light - reach * mlClearPart(light, -reach, size);
    vec2 to = light + reach * mlClearPart(light, reach, size);

    ivec2 texel = ivec2(floor(fragment));
    bool opaque = mlOccluded(texel, size);
    ivec4 faces = opaque ? mlFaces(texel, depth, size) : ivec4(0);
    bool reached[ML_SOURCE_POINTS];
    for (int i = 0; i < ML_SOURCE_POINTS; ++i)
        reached[i] = mlReached(fragment, mix(from, to, float(i) / float(ML_SOURCE_POINTS - 1)), opaque, faces, size);

    float lit = 0.0;
    for (int i = 1; i < ML_SOURCE_POINTS; ++i) {
        if (reached[i] == reached[i - 1]) {
            lit += reached[i] ? 1.0 : 0.0;
            continue;
        }
        float before = 0.0;
        float after = 1.0;
        for (int j = 0; j < ML_EDGE_STEPS; ++j) {
            float middle = (before + after) * 0.5;
            vec2 point = mix(from, to, (float(i - 1) + middle) / float(ML_SOURCE_POINTS - 1));
            if (mlReached(fragment, point, opaque, faces, size) == reached[i - 1])
                before = middle;
            else
                after = middle;
        }
        float edge = (before + after) * 0.5;
        lit += reached[i - 1] ? edge : 1.0 - edge;
    }
    return lit / float(ML_SOURCE_POINTS - 1);
}
