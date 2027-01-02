// Shadows of the 2D lighting (Lighting2D, Light2D.setShadows): the occlusion image of the lighting on the sampler
// mlOcclusion (one channel, a red above one half where the light stops, Lighting2D.OCCLUSION_UNIT for the lights of
// the engine), its texture cleared to 0 outside the part drawn. A texel is a pixel of the view. Coordinates in texels
// of that texture (x right, y up from its bottom row, 1 per texel: IOcclusion2D.toOcclusion). Replaceable by a higher
// source (game, mod): keep the names of the two functions, shadow2D and softShadow2D.
// Its levels 1 to ML_SKIP_LEVELS are reduced images, each texel above one half when one of those under it is: a path
// jumps over what is empty.
// A driver copies a function wherever it is called and unrolls a loop whose length it knows: the path is walked from few
// places, by loops whose length it does not know, or the program takes tens of seconds to link the first time.
// Zoomed, a pixel of the camera at zoom 1 is several texels: the faces are read by steps of that many (stride below, at
// least 1), so that they cost the same, and the stairs of a pixel art stay the steps of one face.
uniform sampler2D mlOcclusion;

// The reduced levels read (0: none, the same result texel by texel)
#ifndef ML_SKIP_LEVELS
#define ML_SKIP_LEVELS 4
#endif

bool mlOccluded(ivec2 texel, ivec2 size) {
    if (texel.x < 0 || texel.y < 0 || texel.x >= size.x || texel.y >= size.y)
        return false;
    return texelFetch(mlOcclusion, texel, 0).r > 0.5;
}

// Whether a texel of a reduced level holds an opaque texel of the image
bool mlHeld(ivec2 cell, int level, ivec2 size) {
    if (cell.x < 0 || cell.y < 0 || cell.x >= size.x >> level || cell.y >= size.y >> level)
        return false;
    return texelFetch(mlOcclusion, cell, level).r > 0.5;
}

// The first point of a path on an opaque texel, from the point first on, last + 1 for none: the point i is at
// start + delta * i, less than a texel from the next one along each axis. Where a reduced level holds nothing, the
// points in its cell are skipped, never moved: the result is the one of a path read texel by texel.
int mlFirstOpaque(vec2 start, vec2 delta, int first, int last, ivec2 size) {
    bool alongX = abs(delta.x) >= abs(delta.y);
    float speed = alongX ? delta.x : delta.y;
    float origin = alongX ? start.x : start.y;
    int level = ML_SKIP_LEVELS;
    int i = first;
    while (i <= last) {
        ivec2 texel = ivec2(floor(start + delta * float(i)));
        if (level == 0) {
            if (mlOccluded(texel, size))
                return i;
            ++i;
            level = min(1, ML_SKIP_LEVELS);
            continue;
        }
        // The last point in the cell along the longer axis; a point too near of its border is left to the next one
        ivec2 cell = texel >> level;
        int end = last;
        if (speed != 0.0) {
            int border = ((alongX ? cell.x : cell.y) + (speed > 0.0 ? 1 : 0)) << level;
            end = clamp(int(floor((float(border) - origin) / speed - 0.01)), i, last);
        }
        // No longer along the other axis than the side of a cell: in this one or in the next one
        ivec2 endCell = ivec2(floor(start + delta * float(end))) >> level;
        if (mlHeld(cell, level, size) || (endCell != cell && mlHeld(endCell, level, size))) {
            --level;
            continue;
        }
        i = end + 1;
        level = min(level + 1, ML_SKIP_LEVELS);
    }
    return last + 1;
}

// The part of the way from the light to a target, from 0 to 1, where it enters an opaque texel, every texel crossed
// read, even by a corner (mlFirstOpaque reads one per step); the run of opaque texels that holds the light skipped.
// Above 1 when it meets none, negative when it never leaves that run. Going exactly between two opaque texels that
// touch by a corner is entering them.
// What is crossed depends only on the places of the borders on the way, always worked out alike: a jump over an empty
// cell of a reduced level goes on from the texel a path read texel by texel would be in.
// The path ends in the texel of its target, whatever the rounding of these places (1.0 / x is not exact on every card):
// a target just on a border, as the side of a pixel along a wall, does not enter the texel beyond it.
float mlFirstCrossed(vec2 light, vec2 target, ivec2 size) {
    vec2 delta = target - light;
    ivec2 way = ivec2(delta.x < 0.0 ? -1 : 1, delta.y < 0.0 ? -1 : 1);
    // From a texel to its border ahead: 1 or 0
    ivec2 ahead = (way + 1) / 2;
    vec2 pace = vec2(delta.x == 0.0 ? 1e30 : 1.0 / delta.x, delta.y == 0.0 ? 1e30 : 1.0 / delta.y);
    ivec2 texel = ivec2(floor(light));
    ivec2 goal = ivec2(floor(target));
    bool holding = true;
    int level = 0;
    float at = 0.0;
    while (at < 1.0) {
        bool opaque = mlHeld(texel >> level, level, size);
        if (opaque && !holding) {
            if (level == 0)
                return at;
            --level;
            continue;
        }
        if (holding && !opaque) {
            holding = false;
            level = ML_SKIP_LEVELS;
            continue;
        }
        // Out of the cell by its nearest border ahead
        ivec2 border = ((texel >> level) + ahead) << level;
        ivec2 beyond = border + ahead - 1;
        vec2 leave = (vec2(border) - light) * pace;
        // A border the target is not beyond is never met
        if ((goal.x - beyond.x) * way.x < 0)
            leave.x = 2.0;
        if ((goal.y - beyond.y) * way.y < 0)
            leave.y = 2.0;
        at = min(leave.x, leave.y);
        if (at >= 1.0)
            break;
        if (!holding && leave.x == leave.y) {
            ivec2 inner = border - ahead;
            if (mlOccluded(ivec2(beyond.x, inner.y), size) && mlOccluded(ivec2(inner.x, beyond.y), size))
                return at;
        }
        // The texel there: past the borders met until now, whatever the rounding of the place
        texel = ivec2(floor(light + delta * at));
        texel += way * ivec2(lessThanEqual((vec2(texel + ahead) - light) * pace, vec2(at)));
        texel -= way * ivec2(greaterThan((vec2(texel + 1 - ahead) - light) * pace, vec2(at)));
        if (leave.x <= at)
            texel.x = beyond.x;
        if (leave.y <= at)
            texel.y = beyond.y;
        texel = way * min(way * texel, way * goal);
        level = holding ? 0 : min(level + 1, ML_SKIP_LEVELS);
    }
    return holding ? -1.0 : 2.0;
}

// Whether a clear texel is at the side of an occluder, across a path (side: 1 texel along its shorter axis): next to it,
// or one step of a pixel art away
bool mlBeside(ivec2 texel, ivec2 side, int stride, ivec2 size) {
    return mlOccluded(texel + side, size) || mlOccluded(texel - side, size)
            || (stride > 1 && (mlOccluded(texel + side * stride, size) || mlOccluded(texel - side * stride, size)));
}

// The path from the light to a target, walked one texel at a time along its longer axis, the run of opaque texels that
// holds the light skipped (a light inside a wall): true when it reaches the target in the clear, false when it meets an
// opaque texel after that run, or never leaves it.
// inside: 0 for a target in the clear; for one in an occluder lit whole, the stride: true when the path never leaves
// the first occluder it meets. One along a turned face goes out and in by its steps: a gap whose texels are all at the
// side of an occluder is not one.
// smoothed: every texel crossed is read until the first occluder (mlFirstCrossed), not one per step.
bool mlReaches(vec2 light, vec2 target, int inside, bool smoothed, ivec2 size) {
    vec2 delta = target - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    vec2 stepDelta = steps > 0 ? delta / float(steps) : vec2(0.0);
    int met = 0;
    if (smoothed) {
        float at = mlFirstCrossed(light, target, size);
        if (inside == 0 || at < 0.0 || at > 1.0)
            return at > 1.0;
        met = int(floor(at * float(steps)));
    } else {
        int i = 0;
        while (i <= steps && mlOccluded(ivec2(floor(light + stepDelta * float(i))), size))
            ++i;
        met = mlFirstOpaque(light, stepDelta, i + 1, steps, size);
        if (inside == 0 || met > steps)
            return i <= steps && met > steps;
    }
    ivec2 side = abs(delta.x) >= abs(delta.y) ? ivec2(0, 1) : ivec2(1, 0);
    while (++met < steps) {
        ivec2 texel = ivec2(floor(light + stepDelta * float(met)));
        if (!mlOccluded(texel, size) && !mlBeside(texel, side, inside, size))
            return false;
    }
    return true;
}

// Whether the path from the light to a target never leaves the occluder that holds the light
bool mlSameWall(vec2 light, vec2 target, ivec2 size) {
    vec2 delta = target - light;
    int steps = int(ceil(max(abs(delta.x), abs(delta.y))));
    vec2 stepDelta = steps > 0 ? delta / float(steps) : vec2(0.0);
    int i = 0;
    while (i <= steps && mlOccluded(ivec2(floor(light + stepDelta * float(i))), size))
        ++i;
    return i > steps;
}

// The points of a source tried for a target, then the steps that find where the shadow begins between two of them
const int ML_SOURCE_POINTS = 5;
const int ML_EDGE_STEPS = 3;

// The part of a source, across from one point to another (the same for a point), that lights a target (inside: as for
// mlReaches). One path at a time: each point of the source, then, when its answer is not the one of the point before,
// the steps between them.
// smoothed: the target is as wide as its texel, across the path. A path goes from one side of the source to the same
// side of the target, so that the two widths add up; for a point, the part of the texel out of the shadow.
float mlSeen(vec2 from, vec2 to, vec2 target, int inside, bool smoothed, ivec2 size) {
    vec2 first = target;
    vec2 last = target;
    if (smoothed) {
        vec2 toward = target - (from + to) * 0.5;
        vec2 across = vec2(-toward.y, toward.x) * (0.5 / max(length(toward), 1e-3));
        // A side in a texel of the other kind stays at the target: no dark line along a wall
        if (mlOccluded(ivec2(floor(target - across)), size) == (inside != 0))
            first = target - across;
        if (mlOccluded(ivec2(floor(target + across)), size) == (inside != 0))
            last = target + across;
    }
    int points = from != to ? ML_SOURCE_POINTS : smoothed ? 2 : 1;
    float gaps = float(max(points - 1, 1));
    float lit = 0.0;
    // The answers of the point before and of this one, and the steps left between them
    bool previous = false;
    bool current = false;
    int left = 0;
    float before = 0.0;
    float after = 1.0;
    int i = 0;
    while (i < points) {
        float middle = (before + after) * 0.5;
        float place = left > 0 ? float(i - 1) + middle : float(i);
        bool reached = mlReaches(mix(from, to, place / gaps), smoothed ? mix(first, last, place / gaps) : target,
                inside, smoothed, size);
        if (left > 0) {
            if (reached == previous)
                before = middle;
            else
                after = middle;
            if (--left > 0)
                continue;
            float edge = (before + after) * 0.5;
            lit += previous ? edge : 1.0 - edge;
            previous = current;
        } else if (i > 0 && reached != previous) {
            current = reached;
            left = ML_EDGE_STEPS;
            before = 0.0;
            after = 1.0;
            continue;
        } else {
            lit += reached && (i > 0 || points == 1) ? 1.0 : 0.0;
            previous = reached;
        }
        ++i;
    }
    return lit / gaps;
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
// first. A step counts once the next column goes on: the last one before the end of the face is its corner cut.
// normal: out of the occluder; height: of the line over the texel; returns the columns followed.
int mlFace(ivec2 texel, ivec2 away, int stride, ivec2 size, out vec2 normal, out float height) {
    ivec2 along = ivec2(-away.y, away.x);
    // What is known on each side: the last column followed, its height, and the step of the column read after it, that
    // waits for the next one
    ivec2 last = ivec2(0);
    ivec2 heights = ivec2(0);
    ivec2 waiting = ivec2(0);
    bvec2 read = bvec2(false);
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
        int column = (last[side] + (read[side] ? 2 : 1)) * direction;
        int level = heights[side] + waiting[side];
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
        int step = waiting[side];
        int turn = sign(rise) * direction;
        int stepTurn = sign(step) * direction;
        broken = broken || turn * way < 0 || turn * stepTurn < 0;
        open[side] = !broken;
        bool counted = read[side] && stepTurn * way >= 0 && (!broken || step == 0);
        if (read[side] && !counted)
            open[side] = false;
        read[side] = true;
        waiting[side] = rise;
        if (!counted)
            continue;
        if (step != 0)
            way = stepTurn;
        heights[side] += step;
        ++last[side];
        ++count;
        column = last[side] * direction;
        level = heights[side];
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
        bool smoothed, ivec2 size) {
    if (limit <= least)
        return least;
    vec2 target = vec2(texel) + 0.5;
    vec2 off = normal * float(stride);
    if (!mlOccluded(ivec2(floor(target + off)), size))
        target += off;
    vec2 toward = light - target;
    float given = limit * smoothstep(0.0, ML_FULL_SINE, dot(toward, normal) / max(length(toward), 1e-4));
    return given <= least ? least : max(least, given * mlSeen(from, to, target, 0, smoothed, size));
}

// The light in an opaque texel: the most of what the faces around it give, no farther than depth texels. Along x and
// along y, both ways, the face at the first clear texel; in diagonal, the corner of a wall on a floor, brought back to
// the clear texel nearest to both.
float mlMatter(ivec2 texel, vec2 from, vec2 to, vec2 light, float depth, int stride, bool smoothed,
        ivec2 size) {
    // No face is farther than the size of the image (clear out of it), whatever the depth asked
    int reach = int(min(floor(depth), float(max(size.x, size.y))));
    float most = 0.0;
    float mostOfSteps = 0.0;
    bool faced = false;
    int ways = reach > 0 ? 8 : 0;
    for (int i = 0; i < ways; ++i) {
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
            // Fewer: a step of a turned face, that this face has; kept for an occluder of a few texels
            bool face = mlFace(texel + offset, away, stride, size, normal, height) >= ML_FACE_LEAST;
            if (!face && faced)
                continue;
            if (!face)
                normal = vec2(offset) / far;
            else if (i < 4)
                fade = mlFade((float(k) - 0.5) * abs(dot(normal, vec2(away))) + height, depth);
            faced = faced || face;
            float given = mlFaceLight(from, to, light, texel + offset, normal, fade, face ? most : mostOfSteps, stride,
                    smoothed, size);
            if (face)
                most = given;
            else
                mostOfSteps = given;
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

// The part of the way from the center of a source to one of its points that is clear of occluders, from 0 to 1
float mlClearPart(vec2 light, vec2 reach, ivec2 size) {
    int steps = int(ceil(max(abs(reach.x), abs(reach.y))));
    int i = 1;
    while (i <= steps && !mlOccluded(ivec2(floor(light + reach * (float(i) / float(steps)))), size))
        ++i;
    return steps > 0 ? float(i - 1) / float(steps) : 1.0;
}

// As shadow2D, for a source with a size: the part of it that reaches the fragment, from 0 (in the shadow) to 1, a soft
// edge between the two, as wide as the source seen from the occluder. shadow: as for shadow2D, the center of the source.
// The source: the segment from its center to one of its ends and its radius (0, 0 and 0: a point, shadow2D), in texels.
// Points are taken across the source as the fragment sees it, those behind an occluder left out: a source that touches a
// wall never lights the other side. They are all alike for most fragments; in the soft edge only, the place where the
// shadow begins is searched between two points that differ (halved at each step), so that the edge is smooth for a few
// paths more. The occluder that holds the center is lit as by a point.
float softShadow2D(vec2 fragment, vec4 shadow, vec2 segment, float radius) {
    if (shadow.w == 0.0)
        return 1.0;
    ivec2 size = textureSize(mlOcclusion, 0);
    vec2 light = shadow.xy;
    // Lighting2D.shadowOf: -(depth + 1) for a smooth edge
    bool smoothed = shadow.z < 0.0;
    float depth = smoothed ? -shadow.z - 1.0 : shadow.z;
    ivec2 texel = ivec2(floor(fragment));
    bool matter = mlOccluded(texel, size);
    bool held = mlOccluded(ivec2(floor(light)), size);
    if (held && matter && mlSameWall(light, fragment, size))
        return 1.0;
    bool whole = shadow.w < 0.0;
    if (matter && !whole && depth < 1.0)
        return 0.0;

    // The two ends of the source, as the fragment sees it
    vec2 from = light;
    vec2 to = light;
    vec2 toward = fragment - light;
    float far = length(toward);
    if (!held && length(segment) + radius >= 0.5 && far >= 1e-3) {
        vec2 across = vec2(-toward.y, toward.x) / far;
        vec2 reach = across * radius + (dot(segment, across) < 0.0 ? -segment : segment);
        from = light - reach * mlClearPart(light, -reach, size);
        to = light + reach * mlClearPart(light, reach, size);
    }
    int stride = max(int(floor(abs(shadow.w) + 0.5)), 1);
    if (!matter || whole)
        return mlSeen(from, to, fragment, matter ? stride : 0, smoothed, size);

    float lit = 0.0;
    // A texel alone at a corner, hidden by its neighbors: as the one behind it
    int tries = 2;
    while (tries > 0) {
        lit = mlMatter(texel, from, to, light, depth, stride, smoothed, size);
        ivec2 behind = mlInward(texel, stride, size);
        tries = lit > 0.0 || behind == texel ? 0 : tries - 1;
        texel = behind;
    }
    return lit;
}

// What reaches the fragment of a light: 1 in the clear, 0 in the shadow, in between in an occluder and, for a smooth
// edge (EShadowEdge2D.SMOOTH), in the texels the edge of the shadow goes through.
// shadow: the attribute aShadow as Lighting2D.shadowOf gives it, the center of the light, its depth in occluders
// (-(depth + 1) for a smooth edge) and the texels in a pixel of the camera at zoom 1 (0: no shadow, 1 everywhere;
// negative: the first occluder met is lit whole, EOccluderLight2D.LIT, whatever the depth). A fragment in the clear is
// lit when the path from the light meets no opaque texel (mlReaches). A fragment in an opaque texel takes the light of
// the lit faces around it, no farther than the depth (mlMatter): full under the face, faded to nothing at that depth,
// measured across the face whatever its angle, evenly around a corner. A block or a platform thinner than the depth is
// still lit at its other side, a face turned away gives nothing, one the light grazes gives less, the shadow cast on a
// face darkens what is under it too. The wall that holds the light is lit whole. A thin wall never lets light through.
float shadow2D(vec2 fragment, vec4 shadow) {
    return softShadow2D(fragment, shadow, vec2(0.0), 0.0);
}
