// SVG files (svg2DV.glsl): the coverage of each kind of triangle (utils/strokeCoverage.glsl, as the geometric shapes),
// in the color of the part, or in its gradient times that color (white with the opacities in its alpha).
// A gradient is a row of the gradient table of the engine (SVGGradientTable): its parameters (3 texels: the matrix
// from the space of the shape to the space of the gradient, its type and spread, then for a radial one the center of
// the end circle from the focal center, the focal radius and r - fr) and its ramp (256 sRGB texels, filtered linearly).
// The same computations as SVGGradientMath on the CPU.
// Replaceable by a higher source (game, mod): keep the names of the ins and of the samplers.
#include "utils/strokeCoverage.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

// The row of the gradient + 1, 0 for a plain color
flat in int svgGradient;

// Units set by the "samplers" of the entry in shaders.json
uniform sampler2D svgGradientRamps;
uniform sampler2D svgGradientParams;

const float SVG_RAMP_TEXELS = 256.0;

// The largest t whose circle (center t * end, radius fr + t * dr) goes through p with a radius of 0 or more; -1e30
// when none
float svgRadialT(vec2 p, vec2 end, float fr, float dr) {
    float a = dot(end, end) - dr * dr;
    float b = dot(p, end) + fr * dr;
    float c = dot(p, p) - fr * fr;
    if (abs(a) <= 1e-6 * (dot(end, end) + dr * dr)) {
        if (b == 0.0)
            return -1e30;
        float t = c / (2.0 * b);
        return fr + t * dr >= 0.0 ? t : -1e30;
    }
    float discriminant = b * b - a * c;
    if (discriminant < 0.0)
        return -1e30;
    float root = sqrt(discriminant);
    float t1 = (b + root) / a;
    float t2 = (b - root) / a;
    float larger = max(t1, t2);
    float smaller = min(t1, t2);
    if (fr + larger * dr >= 0.0)
        return larger;
    if (fr + smaller * dr >= 0.0)
        return smaller;
    return -1e30;
}

// The position in the ramp (0 to 1) of the point of the space of the shape; negative where nothing is painted
float svgRampPosition(vec2 p, int row) {
    vec4 p0 = texelFetch(svgGradientParams, ivec2(0, row), 0);
    vec4 p1 = texelFetch(svgGradientParams, ivec2(1, row), 0);
    // Type 2: the last stop everywhere
    if (p1.z > 1.5)
        return 1.0;
    vec2 u = vec2(p0.x * p.x + p0.z * p.y + p1.x, p0.y * p.x + p0.w * p.y + p1.y);
    float t = u.x;
    if (p1.z > 0.5) {
        vec4 p2 = texelFetch(svgGradientParams, ivec2(2, row), 0);
        t = svgRadialT(u, p2.xy, p2.z, p2.w);
        if (t <= -1e29)
            return -1.0;
    }
    // Spread: pad, reflect, repeat
    if (p1.w < 0.5)
        return clamp(t, 0.0, 1.0);
    if (p1.w < 1.5) {
        float m = t - 2.0 * floor(t * 0.5);
        return m > 1.0 ? 2.0 - m : m;
    }
    return fract(t);
}

void main() {
    cutout2D();
    vec4 color = shapeFill;
    if (svgGradient > 0) {
        int row = svgGradient - 1;
        float position = svgRampPosition(shapeLocal, row);
        if (position < 0.0)
            discard;
        // The center of the texels of the ramp, the center of its row
        vec2 at = vec2((position * (SVG_RAMP_TEXELS - 1.0) + 0.5) / SVG_RAMP_TEXELS,
                       (float(row) + 0.5) / float(textureSize(svgGradientRamps, 0).y));
        vec4 ramp = textureLod(svgGradientRamps, at, 0.0);
        color *= vec4(colorIn(ramp.rgb), ramp.a);
    }

    float alpha = color.a * strokeCoverage();
    if (alpha <= 1.0 / 1024.0)
        discard;

    FragColor = lit2D(vec4(color.rgb, alpha));
}
