// A cone of light of the demo (ConeLight, zone custom of Lighting2D), added into the light image as the lights of the
// engine: the attributes of BatchFormats.LIGHT given by the vertex shader of the engine (2D/light/light2DV.glsl), its
// place in the space of the cone (x along its direction, 1 at its radius), its half angle a uniform of its material.
// Faded to its radius, soft on its sides, stopped by the occlusion image like the lights of the engine.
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
    // Soft over the last sixth of the half angle; a full disc (PI) has no side
    float falloff = coneHalfAngle >= 3.14159 ? 1.0 : 1.0 - smoothstep(coneHalfAngle * 0.83, coneHalfAngle, angle);
    float along = clamp(1.0 - distance, 0.0, 1.0);
    if (lightValue.w > 0.0)
        falloff *= pow(along, lightValue.w);
    else
        falloff *= step(0.0, 1.0 - distance);
    if (shadowValue.w > 0.5 && falloff > 0.0)
        falloff *= shadow2D(occlusionCoords, shadowValue.xy, shadowValue.z);

    FragColor = vec4(lightValue.rgb * falloff, 1.0);
}
