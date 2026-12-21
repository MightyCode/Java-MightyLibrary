// A cone of light (ConeLightRoom of the manual), added into the light image as the lights of the engine: the
// attributes of BatchFormats.LIGHT given by the vertex shader of the engine, its place in the space of the cone (x
// along its direction, 1 at its radius), its half angle a uniform of its material, its shadows by shadow2D.
in vec2 lightLocal;
in vec2 occlusionCoords;
flat in vec4 lightValue;
flat in vec4 shadowValue;

out vec4 FragColor;

#include "utils/shadow2D.glsl"

uniform float coneHalfAngle;

void main()
{
    float distance = length(lightLocal);
    float angle = distance > 1e-4 ? abs(atan(lightLocal.y, lightLocal.x)) : 0.0;
    float light = (1.0 - smoothstep(coneHalfAngle * 0.85, coneHalfAngle, angle))
            * pow(clamp(1.0 - distance, 0.0, 1.0), 1.5);
    if (shadowValue.w > 0.5 && light > 0.0)
        light *= shadow2D(occlusionCoords, shadowValue.xy, shadowValue.z);

    FragColor = vec4(lightValue.rgb * light, 1.0);
}
