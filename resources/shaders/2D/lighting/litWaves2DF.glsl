// A draw of the demo with its own shader that the 2D lighting lights and the cutout image cuts as the shaders of the
// engine (zone custom of Lighting2D): its own color (waves of two tints), then cutout2D and lit2D of the engine.
out vec4 FragColor;

uniform int color;

#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    vec4 base = decodeColor(color);
    // Waves in pixels of the screen: they slide over the draw when the camera moves (a place of the world would ask
    // for a vertex shader of its own)
    float wave = 0.5 + 0.5 * sin((gl_FragCoord.x + 8.0 * sin(gl_FragCoord.y / 14.0)) / 9.0);
    vec3 rgb = mix(base.rgb, base.rgb * vec3(0.55, 0.75, 1.0), wave);
    FragColor = lit2D(vec4(rgb, base.a));
}
