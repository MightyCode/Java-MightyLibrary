in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// The glow of the bright colors (BloomEffect2D), on linear values: the image cut to what glows and halved, halved
// again from level to level, then each level spread and added to the one above, and the first one added to the image.
// For N levels: pass 0 writes the level 1, passes 1 to N - 1 the levels 2 to N, passes N to 2N - 2 add the levels N
// to 2 to the one above, the last pass writes the image.
// On an image finer than its virtual pixels, one more pass comes first (the number of passes is then odd): each pixel
// cut to what glows, then the mean of those of each virtual pixel. The level 1 reads that, already cut.
// The image given to the effect, read by the last pass
uniform sampler2D mlBloomInput;
// What the draws gave as glowing (Material.setGlow), read by the first pass
uniform sampler2D mlBloomGlow;
// The largest component of a color, sRGB encoded, from which it glows
uniform float mlBloomThreshold;
// Part of the way from the threshold to white over which the glow rises to its full
uniform float mlBloomKnee;
uniform float mlBloomStrength;
// Levels asked, the last one in part
uniform float mlBloomSpread;
uniform vec4 mlBloomTint;

// Half a step of an 8 bits component
const float HALF_STEP = 0.5 / 255.0;

// What glows of a color: nothing at the threshold or below, all of it past the knee
vec3 glowing(vec3 color) {
    float brightness = toSRGB(vec3(max(color.r, max(color.g, color.b)))).r;
    float width = mlBloomKnee * (1.0 - mlBloomThreshold);
    float part = width < HALF_STEP ? step(mlBloomThreshold + HALF_STEP, brightness)
            : smoothstep(mlBloomThreshold, mlBloomThreshold + width, brightness);
    return color * part;
}

// What glows at these coordinates: what its draw gave, or its bright color when that is more
vec3 glowAt(vec2 coords) {
    vec3 bright = glowing(screenIn(coords).rgb);
    return mlHasGlow ? max(bright, screenAt(mlBloomGlow, coords).rgb) : bright;
}

// The pixels of the image in this virtual pixel, cut one by one before their mean: as much light whatever its place
// between the virtual pixels
vec3 virtualPixel() {
    vec2 pixel = screenPixel();
    ivec2 count = ivec2(round(mlTexelSize / pixel));
    vec2 first = floor(texCoords / mlTexelSize) * vec2(count) + 0.5;
    vec3 sum = vec3(0.0);
    for (int y = 0; y < count.y; ++y) {
        for (int x = 0; x < count.x; ++x)
            sum += glowAt((first + vec2(x, y)) * pixel);
    }
    return sum / float(count.x * count.y);
}

// The 16 virtual pixels around the corner nearest to these coordinates, cut (but when a pass did it) one by one before
// their mean: a lone bright pixel glows whatever is around it, and a filter never mixes a color before its cut
vec3 firstLevel(bool isCut) {
    const float WEIGHTS[4] = float[](0.125, 0.375, 0.375, 0.125);
    vec2 corner = floor(texCoords / mlTexelSize + 0.5);
    vec3 sum = vec3(0.0);
    for (int y = 0; y < 4; ++y) {
        for (int x = 0; x < 4; ++x) {
            vec2 pixel = corner + vec2(x, y) - 1.5;
            vec2 coords = pixel * mlTexelSize;
            sum += WEIGHTS[x] * WEIGHTS[y] * (isCut ? screenIn(coords).rgb : glowAt(coords));
        }
    }
    return sum;
}

vec3 at(float x, float y) {
    return screenIn(texCoords + vec2(x, y) * mlTexelSize).rgb;
}

// Half the size: five overlapping boxes of bilinear reads, the center one counted for half (no pulse when a small
// light moves)
vec3 halved() {
    vec3 middle = at(-1.0, -1.0) + at(1.0, -1.0) + at(-1.0, 1.0) + at(1.0, 1.0);
    vec3 corners = at(-2.0, -2.0) + at(2.0, -2.0) + at(-2.0, 2.0) + at(2.0, 2.0);
    vec3 edges = at(0.0, -2.0) + at(-2.0, 0.0) + at(2.0, 0.0) + at(0.0, 2.0);
    return 0.125 * middle + 0.125 * at(0.0, 0.0) + 0.0625 * edges + 0.03125 * corners;
}

// Twice the size: a tent of 3 by 3 reads
vec3 spread() {
    vec3 corners = at(-1.0, -1.0) + at(1.0, -1.0) + at(-1.0, 1.0) + at(1.0, 1.0);
    vec3 edges = at(0.0, -1.0) + at(-1.0, 0.0) + at(1.0, 0.0) + at(0.0, 1.0);
    return (4.0 * at(0.0, 0.0) + 2.0 * edges + corners) / 16.0;
}

void main() {
    int levels = mlPassCount / 2;
    // The passes before the level 1: the cut of a fine image, or none
    int cut = mlPassCount - 2 * levels;
    int pass = mlPass - cut;
    // The levels a small view has room for
    float reached = min(mlBloomSpread, float(levels));
    if (mlPass == mlPassCount - 1) {
        vec4 color = screenAt(mlBloomInput, texCoords);
        vec3 glow = spread() * toLinear(mlBloomTint.rgb) * mlBloomTint.a * mlBloomStrength * mlIntensity;
        FragColor = screenOut(vec4(color.rgb + glow, color.a));
    } else if (pass < 0) {
        FragColor = vec4(virtualPixel(), 1.0);
    } else if (pass == 0) {
        // Its share of the sum of the levels: a wider halo is not a brighter one
        FragColor = vec4(firstLevel(cut == 1) / reached, 1.0);
    } else if (pass < levels) {
        FragColor = vec4(halved(), 1.0);
    } else {
        // The last level comes in little by little
        float part = pass == levels ? reached - float(levels - 1) : 1.0;
        FragColor = vec4(spread() * part, 1.0);
    }
}
