// A light added into the light image (blend ADDITIVE): its linear color x its intensity x its texture (the white one
// for a light without texture), faded from its source (its center, or the edge of a disc or of an oval) to its edge
// when it has a falloff exponent, stopped by the occlusion image for a light with shadows (softly for a source that
// has a size). The image is linear and in floats: the result is neither encoded nor
// clamped (several lights add up above 1).
in vec2 lightLocal;
in vec2 texCoords;
in vec2 occlusionCoords;
flat in vec4 texRegion;
flat in vec4 lightValue;
flat in vec4 shadowValue;
flat in vec4 lightSizes;
flat in vec3 lightSource;

out vec4 FragColor;

#include "utils/textureRegion.glsl"
#include "utils/shadow2D.glsl"

uniform sampler2D ourTexture;

// From 0 in the source to 1 at the edge of the light. The source is a segment with a radius (a disc, an oval with
// round ends): the distance is measured from the nearest point of the segment, so that the light goes on evenly
// around an oval, its ends as its sides. Without a source: the distance to the center.
float lightDistance() {
    vec2 source = lightSizes.zw;
    if (source.x <= 0.0 && source.y <= 0.0)
        return length(lightLocal);
    float radius = min(source.x, source.y);
    vec2 segment = source - radius;
    vec2 away = max(abs(lightLocal) * lightSizes.xy - segment, 0.0);
    float distance = length(away);
    if (distance <= radius)
        return 0.0;
    // How far the edge of the light is in that direction
    float edge = distance / length(away / max(lightSizes.xy - segment, 1e-6));
    return (distance - radius) / max(edge - radius, 1e-6);
}

void main()
{
    // Decoded to linear by the card when the texture is sRGB
    vec4 texel = texture(ourTexture, regionTexCoords(ourTexture, texCoords, texRegion));
    float falloff = 1.0;
    if (lightValue.w > 0.0)
        falloff = pow(clamp(1.0 - lightDistance(), 0.0, 1.0), lightValue.w);
    if (shadowValue.w > 0.5 && falloff > 0.0)
        falloff *= softShadow2D(occlusionCoords, shadowValue.xy, shadowValue.z, lightSource.xy, lightSource.z);

    FragColor = vec4(lightValue.rgb * texel.rgb * falloff, texel.a);
}
