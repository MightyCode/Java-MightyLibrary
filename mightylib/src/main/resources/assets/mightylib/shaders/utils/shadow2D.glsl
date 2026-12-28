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

// True when the light lights the face beside the clear texel at target, away being the way from the occluder to that
// texel: its path reaches the texel without meeting an opaque one (as mlWalk), from the side the face looks at, or
// goes on into an opaque texel within ML_FACE_STEPS texels (a face in steps, whose sides look at the light). A path
// that leaves the occluder behind (a face turned away, reached around its end) lights nothing.
bool mlLightsFace(vec2 light, vec2 target, vec2 away, ivec2 size) {
    vec2 delta = target - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    if (steps == 0)
        return true;
    int last = dot(delta, away) < 0.0 ? steps : steps + ML_FACE_STEPS;
    vec2 stepDelta = delta / float(steps);
    bool leftLight = false;
    for (int i = 0; i <= last; ++i) {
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
    return last == steps;
}

// The ways a face is searched: along x, along y and in diagonal
const int ML_WAY_COUNT = 8;
const ivec2 ML_WAYS[ML_WAY_COUNT] = ivec2[ML_WAY_COUNT](ivec2(-1, 0), ivec2(0, -1), ivec2(1, 0), ivec2(0, 1),
        ivec2(-1, -1), ivec2(1, -1), ivec2(1, 1), ivec2(-1, 1));

// The faces around an opaque texel: from it to the first clear texel each way (0, 0: none), and the light left at that
// distance (mlFade). A diagonal one is brought back to the nearest clear texel of its row and column: the corner of a
// wall on a floor. Searched before any walk: a walk inside this loop would be run at each of its turns.
void mlFaces(ivec2 texel, float depth, ivec2 size, out ivec2 offsets[ML_WAY_COUNT], out float fades[ML_WAY_COUNT]) {
    for (int way = 0; way < ML_WAY_COUNT; ++way) {
        offsets[way] = ivec2(0);
        fades[way] = 0.0;
    }
    // No face is farther than the size of the image (clear out of it), whatever the depth asked
    int reach = int(min(floor(depth), float(max(size.x, size.y))));
    int missing = ML_WAY_COUNT;
    for (int k = 1; k <= reach && missing > 0; ++k) {
        for (int way = 0; way < ML_WAY_COUNT; ++way) {
            if (offsets[way] == ivec2(0) && !mlOccluded(texel + ML_WAYS[way] * k, size)) {
                offsets[way] = ML_WAYS[way] * k;
                --missing;
            }
        }
    }
    for (int way = 0; way < ML_WAY_COUNT; ++way) {
        ivec2 offset = offsets[way];
        if (offset == ivec2(0))
            continue;
        if (way >= 4) {
            ivec2 back = ML_WAYS[way];
            while (offset.x != 0 && !mlOccluded(texel + offset - ivec2(back.x, 0), size))
                offset.x -= back.x;
            while (offset.y != 0 && !mlOccluded(texel + offset - ivec2(0, back.y), size))
                offset.y -= back.y;
            offsets[way] = offset;
        }
        // Squared: the light is linear, and fades evenly once shown (sRGB) instead of being cut at the end
        float left = clamp(1.0 - (length(vec2(offset)) - 1.0) / depth, 0.0, 1.0);
        fades[way] = left * left;
    }
}

// The face with the most light left, taken out of the list; -1 when none has more than this
int mlNextFace(inout float fades[ML_WAY_COUNT], float than, out float fade) {
    int next = -1;
    fade = than;
    for (int way = 0; way < ML_WAY_COUNT; ++way) {
        if (fades[way] > fade) {
            fade = fades[way];
            next = way;
        }
    }
    if (next >= 0)
        fades[next] = 0.0;
    return next;
}

// What reaches the fragment of the light at light: 1 in the clear, 0 in the shadow (hard shadows), in between in an
// occluder. A fragment in the clear is lit when the path from the light meets no opaque texel (mlWalk). A fragment in
// an opaque texel takes the light of the nearest lit face around it, no farther than depth texels (mlFaces,
// mlLightsFace): full on the first texel under the face, faded to nothing at that depth whatever the angle of the
// light, evenly around a corner and under a turned face. A block or a platform thinner than the depth is still lit at
// its other side, a face turned away gives nothing, the shadow cast on a face darkens what is under it too. The wall
// that holds the light is lit whole. A thin wall never lets light through.
float shadow2D(vec2 fragment, vec2 light, float depth) {
    ivec2 size = textureSize(mlOcclusion, 0);
    ivec2 texel = ivec2(floor(fragment));
    if (!mlOccluded(texel, size))
        return mlWalk(light, fragment, size) == 1 ? 1.0 : 0.0;
    if (mlOccluded(ivec2(floor(light)), size) && mlWalk(light, fragment, size) == 2)
        return 1.0;

    ivec2 offsets[ML_WAY_COUNT];
    float fades[ML_WAY_COUNT];
    mlFaces(texel, depth, size, offsets, fades);
    for (int turn = 0; turn < ML_WAY_COUNT; ++turn) {
        float fade;
        int way = mlNextFace(fades, 0.0, fade);
        if (way < 0)
            return 0.0;
        if (mlLightsFace(light, vec2(texel + offsets[way]) + 0.5, vec2(offsets[way]), size))
            return fade;
    }
    return 0.0;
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

// True when a point of a source lights the target: the fragment itself in the clear (away 0, 0), or the clear texel
// beside a face
bool mlReached(vec2 light, vec2 target, vec2 away, ivec2 size) {
    return away == vec2(0.0) ? mlWalk(light, target, size) == 1 : mlLightsFace(light, target, away, size);
}

// The part of the source, across from one point to another, that lights the target
float mlSeen(vec2 from, vec2 to, vec2 target, vec2 away, ivec2 size) {
    bool reached[ML_SOURCE_POINTS];
    for (int i = 0; i < ML_SOURCE_POINTS; ++i)
        reached[i] = mlReached(mix(from, to, float(i) / float(ML_SOURCE_POINTS - 1)), target, away, size);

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
            if (mlReached(point, target, away, size) == reached[i - 1])
                before = middle;
            else
                after = middle;
        }
        float edge = (before + after) * 0.5;
        lit += reached[i - 1] ? edge : 1.0 - edge;
    }
    return lit / float(ML_SOURCE_POINTS - 1);
}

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
    if (!mlOccluded(texel, size))
        return mlSeen(from, to, fragment, vec2(0.0), size);

    ivec2 offsets[ML_WAY_COUNT];
    float fades[ML_WAY_COUNT];
    mlFaces(texel, depth, size, offsets, fades);
    float most = 0.0;
    for (int turn = 0; turn < ML_WAY_COUNT; ++turn) {
        float fade;
        int way = mlNextFace(fades, most, fade);
        if (way < 0)
            break;
        most = max(most, fade * mlSeen(from, to, vec2(texel + offsets[way]) + 0.5, vec2(offsets[way]), size));
    }
    return most;
}
