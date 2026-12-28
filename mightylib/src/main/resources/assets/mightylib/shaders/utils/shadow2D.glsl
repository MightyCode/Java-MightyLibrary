// Shadows of the 2D lighting (Lighting2D, Light2D.setShadows): the occlusion image of the lighting on the sampler
// mlOcclusion (one channel, a red above one half where the light stops, Lighting2D.OCCLUSION_UNIT for the lights of
// the engine), its texture cleared to 0 outside the part drawn. A texel is a pixel of the view. Coordinates in texels
// of that texture (x right, y up from its bottom row, 1 per texel: IOcclusion2D.toOcclusion). Replaceable by a higher
// source (game, mod): keep the names of the two functions, shadow2D and softShadow2D.
// Zoomed, a pixel of the camera at zoom 1 is several texels: the faces are read by steps of that many (stride below, at
// least 1), so that they cost the same, and the stairs of a pixel art stay the steps of one face.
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

// The points of a source tried for a target, then the steps that find where the shadow begins between two of them
const int ML_SOURCE_POINTS = 5;
const int ML_EDGE_STEPS = 3;

// The part of a source, across from one point to another (the same for a point), that lights a clear target
float mlSeen(vec2 from, vec2 to, vec2 target, ivec2 size) {
    if (from == to)
        return mlWalk(from, target, size) == 1 ? 1.0 : 0.0;
    bool reached[ML_SOURCE_POINTS];
    for (int i = 0; i < ML_SOURCE_POINTS; ++i)
        reached[i] = mlWalk(mix(from, to, float(i) / float(ML_SOURCE_POINTS - 1)), target, size) == 1;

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
            if ((mlWalk(point, target, size) == 1) == reached[i - 1])
                before = middle;
            else
                after = middle;
        }
        float edge = (before + after) * 0.5;
        lit += reached[i - 1] ? edge : 1.0 - edge;
    }
    return lit / float(ML_SOURCE_POINTS - 1);
}

// How many texels follow each other along a way from this one (itself left out), all opaque or all clear, most of them
// at most: found by steps, then to the texel
int mlRun(ivec2 from, ivec2 way, int most, bool opaque, int stride, ivec2 size) {
    int run = 0;
    while (run < most) {
        int next = min(run + stride, most);
        if (mlOccluded(from + way * next, size) == opaque) {
            run = next;
            continue;
        }
        while (next - run > 1) {
            int middle = (run + next) / 2;
            if (mlOccluded(from + way * middle, size) == opaque)
                run = middle;
            else
                next = middle;
        }
        return run;
    }
    return most;
}

// The columns read to know the slope of a face, and those a face needs: fewer is a step of another face
const int ML_FACE_COLUMNS = 32;
const int ML_FACE_LEAST = 4;

// A face of an occluder at a clear texel beside it, away being the way out of the occluder (along x or y): a turned
// face is a stair of texels, and is taken for the line that goes through its steps, not for each of them (stripes on a
// face the light grazes). Its height is followed column by column (one every stride texels) on both sides, up or down by
// stride texels at most and always the same way (its corner is past the others), and the line fitted, the middle columns
// first.
// normal: out of the occluder; height: of the line over the texel; returns the columns followed.
int mlFace(ivec2 texel, ivec2 away, int stride, ivec2 size, out vec2 normal, out float height) {
    ivec2 along = ivec2(-away.y, away.x);
    // What is known on each side: the last column followed, its height
    ivec2 last = ivec2(0);
    ivec2 heights = ivec2(0);
    bvec2 open = bvec2(true);
    int way = 0;
    int side = 0;
    int count = 1;
    // Sums of the powers of the columns (up to 6) and of their products with the heights (up to 5): the weights,
    // (1 - ((column - middle) / half)^2)^2, are known at the end only
    float powers[7];
    float products[6];
    for (int i = 0; i < 7; ++i)
        powers[i] = i == 0 ? 1.0 : 0.0;
    for (int i = 0; i < 6; ++i)
        products[i] = 0.0;
    // Columns divided by this: sums of floats without loss
    const float UNIT = 1.0 / float(ML_FACE_COLUMNS);
    while (count <= ML_FACE_COLUMNS && (open.x || open.y)) {
        side = open[1 - side] ? 1 - side : side;
        int direction = 1 - 2 * side;
        int column = (last[side] + 1) * direction;
        int level = heights[side];
        ivec2 base = texel + along * column * stride;
        // Where the face is in this column: the first clear texel above it, stride texels away at most
        int rise = 0;
        bool broken = false;
        if (mlOccluded(base + away * level, size)) {
            broken = mlOccluded(base + away * (level + stride), size);
            if (!broken)
                rise = 1 + mlRun(base + away * level, away, stride - 1, true, stride, size);
        } else if (!mlOccluded(base + away * (level - 1), size)) {
            broken = !mlOccluded(base + away * (level - 1 - stride), size);
            if (!broken)
                rise = -1 - mlRun(base + away * (level - 1), -away, stride - 1, false, stride, size);
        }
        if (broken || (rise != 0 && way != 0 && sign(rise) * direction != way)) {
            open[side] = false;
            continue;
        }
        if (rise != 0)
            way = sign(rise) * direction;
        level += rise;
        heights[side] = level;
        ++last[side];
        ++count;
        float power = 1.0;
        for (int i = 0; i < 7; ++i) {
            powers[i] += power;
            if (i < 6)
                products[i] += power * float(level);
            power *= float(column) * UNIT;
        }
    }

    float middle = float(last.x - last.y) * 0.5 * UNIT;
    float width = (float(last.x + last.y) * 0.5 + 1.0) * UNIT;
    // The weight as a polynomial of the column: (1 - (t - m)^2 / h^2)^2
    float inverse = 1.0 / (width * width);
    float a0 = 1.0 - middle * middle * inverse;
    float a1 = 2.0 * middle * inverse;
    float a2 = -inverse;
    float weights[5] = float[5](a0 * a0, 2.0 * a0 * a1, a1 * a1 + 2.0 * a0 * a2, 2.0 * a1 * a2, a2 * a2);
    float w = 0.0;
    float x = 0.0;
    float xx = 0.0;
    float y = 0.0;
    float xy = 0.0;
    for (int i = 0; i < 5; ++i) {
        w += weights[i] * powers[i];
        x += weights[i] * powers[i + 1];
        xx += weights[i] * powers[i + 2];
        y += weights[i] * products[i];
        xy += weights[i] * products[i + 1];
    }
    float spread = w * xx - x * x;
    float slope = count > 2 && spread > 1e-7 ? (w * xy - x * y) / spread : 0.0;
    height = (y - slope * x) / w;
    slope *= UNIT / float(stride);
    float cosine = inversesqrt(1.0 + slope * slope);
    normal = (vec2(away) - vec2(along) * slope) * cosine;
    // Across the face
    height *= cosine;
    return count;
}

// What is left of the light at this distance under a lit face: squared, the light is linear and fades evenly once
// shown (sRGB) instead of being cut at the end
float mlFade(float distance, float depth) {
    float left = clamp(1.0 - (distance - 0.5) / depth, 0.0, 1.0);
    return left * left;
}

// How high over a face the light is for the face to be fully lit (a sine, about 9 degrees): under, it dims to nothing
// when the light is along the face, which turns dark without a jump
const float ML_FULL_SINE = 0.15;

// What a face gives, no more than limit: seen from the light, one step off it (its stairs would hide it from a light
// that grazes it)
float mlFaceLight(vec2 from, vec2 to, vec2 light, ivec2 texel, vec2 normal, float limit, float least, int stride,
        ivec2 size) {
    if (limit <= least)
        return least;
    vec2 target = vec2(texel) + 0.5;
    vec2 off = normal * float(stride);
    if (!mlOccluded(ivec2(floor(target + off)), size))
        target += off;
    vec2 toward = light - target;
    float given = limit * smoothstep(0.0, ML_FULL_SINE, dot(toward, normal) / max(length(toward), 1e-4));
    return given <= least ? least : max(least, given * mlSeen(from, to, target, size));
}

// The light in an opaque texel: the most of what the faces around it give, no farther than depth texels. Along x and
// along y, both ways, the face at the first clear texel; in diagonal, the corner of a wall on a floor, brought back to
// the clear texel nearest to both.
float mlMatter(ivec2 texel, vec2 from, vec2 to, vec2 light, float depth, int stride, ivec2 size) {
    // No face is farther than the size of the image (clear out of it), whatever the depth asked
    int reach = int(min(floor(depth), float(max(size.x, size.y))));
    float most = 0.0;
    float mostOfSteps = 0.0;
    bool faced = false;
    for (int i = 0; i < 8; ++i) {
        ivec2 way = i < 4 ? ivec2(i == 0 ? -1 : i == 2 ? 1 : 0, i == 1 ? -1 : i == 3 ? 1 : 0)
                : ivec2(i == 4 || i == 7 ? -1 : 1, i < 6 ? -1 : 1);
        int k = 1 + mlRun(texel, way, reach, true, stride, size);
        if (k > reach)
            continue;
        ivec2 offset = way * k;
        if (i >= 4) {
            offset.x -= way.x * mlRun(texel + offset, ivec2(-way.x, 0), k, false, stride, size);
            offset.y -= way.y * mlRun(texel + offset, ivec2(0, -way.y), k, false, stride, size);
            // One of the four first ways has it
            if (offset.x == 0 || offset.y == 0)
                continue;
        }
        float far = length(vec2(offset));
        float fade = mlFade(far - 0.5, depth);
        // The most it could give, its distance across the face known once its slope is
        if ((i < 4 ? mlFade(far * 0.7 - 1.5 * float(stride), depth) : fade) <= most)
            continue;
        for (int j = 0; j < (i < 4 ? 1 : 2); ++j) {
            ivec2 away = i < 4 ? way : j == 0 ? ivec2(way.x, 0) : ivec2(0, way.y);
            // No face there looks at the light: a face along this way is turned by 45 degrees at most
            vec2 toward = light - (vec2(texel + offset) + 0.5);
            if (dot(toward, vec2(away)) < -0.75 * length(toward))
                continue;
            vec2 normal;
            float height;
            if (mlFace(texel + offset, away, stride, size, normal, height) < ML_FACE_LEAST) {
                // A step of a turned face, that this face has; kept for an occluder of a few texels
                if (!faced)
                    mostOfSteps = mlFaceLight(from, to, light, texel + offset, vec2(offset) / far, fade, mostOfSteps,
                            stride, size);
                continue;
            }
            faced = true;
            if (i < 4)
                fade = mlFade((float(k) - 0.5) * abs(dot(normal, vec2(away))) + height, depth);
            most = mlFaceLight(from, to, light, texel + offset, normal, fade, most, stride, size);
        }
    }
    return faced ? most : mostOfSteps;
}

// The texel one step behind this one in the occluder, itself when it is not on its border
ivec2 mlInward(ivec2 texel, int stride, ivec2 size) {
    ivec2 clear = ivec2(0);
    for (int y = -1; y <= 1; ++y) {
        for (int x = -1; x <= 1; ++x) {
            if (!mlOccluded(texel + ivec2(x, y) * stride, size))
                clear += ivec2(x, y);
        }
    }
    ivec2 behind = texel - sign(clear) * stride;
    return mlOccluded(behind, size) ? behind : texel;
}

// What reaches the fragment of the source, across from one point to another, its center at light
float mlShadow(vec2 fragment, vec2 from, vec2 to, vec2 light, vec4 shadow, ivec2 size) {
    ivec2 texel = ivec2(floor(fragment));
    if (!mlOccluded(texel, size))
        return mlSeen(from, to, fragment, size);
    float depth = shadow.z;
    if (depth < 1.0)
        return 0.0;
    int stride = max(int(floor(abs(shadow.w) + 0.5)), 1);
    float lit = mlMatter(texel, from, to, light, depth, stride, size);
    if (lit > 0.0)
        return lit;
    // A texel alone at a corner, hidden by its neighbors: as the one behind it
    ivec2 behind = mlInward(texel, stride, size);
    return behind == texel ? 0.0 : mlMatter(behind, from, to, light, depth, stride, size);
}

// What reaches the fragment of a light: 1 in the clear, 0 in the shadow (hard shadows), in between in an occluder.
// shadow: the attribute aShadow as Lighting2D.shadowOf gives it, the center of the light, its depth in occluders and
// the texels in a pixel of the camera at zoom 1 (0: no shadow, 1 everywhere). A fragment in the clear is lit when the
// path from the light meets no opaque texel (mlWalk). A fragment in an opaque texel takes the light of the lit faces
// around it, no farther than the depth (mlMatter): full under the face, faded to nothing at that depth, measured
// across the face whatever its angle, evenly around a corner. A block or a platform thinner than the depth is still lit
// at its other side, a face turned away gives nothing, one the light grazes gives less, the shadow cast on a face
// darkens what is under it too. The wall that holds the light is lit whole. A thin wall never lets light through.
float shadow2D(vec2 fragment, vec4 shadow) {
    if (shadow.w == 0.0)
        return 1.0;
    vec2 light = shadow.xy;
    ivec2 size = textureSize(mlOcclusion, 0);
    if (mlOccluded(ivec2(floor(light)), size) && mlOccluded(ivec2(floor(fragment)), size)
            && mlWalk(light, fragment, size) == 2)
        return 1.0;
    return mlShadow(fragment, light, light, light, shadow, size);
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

// The part of a source with a size that reaches the fragment, from 0 (in the shadow) to 1: a soft edge between the
// two, as wide as the source seen from the occluder. shadow: as for shadow2D, the center of the source. The source: the
// segment from its center to one of its ends and its radius (0, 0 and 0: a point, shadow2D), in texels. Points are
// taken across the source as the fragment sees it, those behind an occluder left out: a source that touches a wall
// never lights the other side. They are all alike for most fragments; in the soft edge only, the place where the
// shadow begins is searched between two points that differ (halved at each step), so that the edge is smooth for a few
// paths more. The occluder that holds the center is lit as by a point.
float softShadow2D(vec2 fragment, vec4 shadow, vec2 segment, float radius) {
    if (shadow.w == 0.0)
        return 1.0;
    vec2 light = shadow.xy;
    vec2 toward = fragment - light;
    float far = length(toward);
    ivec2 size = textureSize(mlOcclusion, 0);
    if (length(segment) + radius < 0.5 || far < 1e-3 || mlOccluded(ivec2(floor(light)), size))
        return shadow2D(fragment, shadow);

    vec2 across = vec2(-toward.y, toward.x) / far;
    vec2 reach = across * radius + (dot(segment, across) < 0.0 ? -segment : segment);
    vec2 from = light - reach * mlClearPart(light, -reach, size);
    vec2 to = light + reach * mlClearPart(light, reach, size);

    return mlShadow(fragment, from, to, light, shadow, size);
}
