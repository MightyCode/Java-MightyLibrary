// The zones of ambient light of a 2D lighting (AmbientLightZone2D, BatchFormats.AMBIENT_LIGHT), drawn into its light
// image before its lights: one quad per zone, its corners in world units, seen by the camera of the lighting
out vec2 zonePlace;
flat out vec2 zoneSize;
flat out vec4 zoneFade;
flat out vec4 zoneColor;

layout(location = 0) in vec2 aPos;
// The corner from the top left one of the zone before its rotation, in world units, then the size of the zone
layout(location = 1) in vec2 aPlace;
layout(location = 2) in vec2 aSize;
// How wide its left, top, right and bottom edges fade, in world units (0: sharp)
layout(location = 3) in vec4 aFade;
// Its linear color, and the curve of its fades: 1 for a zone darker than the ambient light, 0 for a brighter one
layout(location = 4) in vec4 aColor;

uniform mat4 projection;
uniform mat4 view;

void main()
{
    gl_Position = projection * view * vec4(aPos, 0.0, 1.0);
    zonePlace = aPlace;
    zoneSize = aSize;
    zoneFade = aFade;
    zoneColor = aColor;
}
