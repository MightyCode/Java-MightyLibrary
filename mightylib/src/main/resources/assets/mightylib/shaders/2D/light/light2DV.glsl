// The lights of a 2D lighting (Lighting2D, BatchFormats.LIGHT), drawn added into its light image: one quad per light,
// its corners in world units, seen by the camera of the lighting
out vec2 lightLocal;
out vec2 texCoords;
out vec2 occlusionCoords;
flat out vec4 texRegion;
flat out vec4 lightValue;
flat out vec4 shadowValue;
flat out vec4 lightSizes;
flat out vec3 lightSource;

layout(location = 0) in vec2 aPos;
// The corner in the space of the light: -1 to 1 on each axis (the radial falloff)
layout(location = 1) in vec2 aLocal;
layout(location = 2) in vec2 inTexCoords;
// Region of the texture read (utils/textureRegion.glsl)
layout(location = 3) in vec4 inTexRegion;
// Linear color multiplied by the intensity, and the exponent of the falloff (0: none)
layout(location = 4) in vec4 aLight;
// The corner in texels of the occlusion image (utils/shadow2D.glsl)
layout(location = 5) in vec2 aOcclusion;
// The center of the light in texels of the occlusion image, its depth in occluders in texels (-(depth + 1): the edge
// of its shadows smooth), the texels in a pixel at zoom 1 (0: a light without shadows; negative: the first occluder met
// lit whole)
layout(location = 6) in vec4 aShadow;
// Half the size of the light, then half the size of its source, in the same unit (0, 0: a point)
layout(location = 7) in vec4 aSizes;
// The source in texels of the occlusion image: from its center to an end of its segment, then its radius
layout(location = 8) in vec3 aSource;

uniform mat4 projection;
uniform mat4 view;

void main()
{
    gl_Position = projection * view * vec4(aPos, 0.0, 1.0);
    lightLocal = aLocal;
    texCoords = inTexCoords;
    texRegion = inTexRegion;
    lightValue = aLight;
    occlusionCoords = aOcclusion;
    shadowValue = aShadow;
    lightSizes = aSizes;
    lightSource = aSource;
}
