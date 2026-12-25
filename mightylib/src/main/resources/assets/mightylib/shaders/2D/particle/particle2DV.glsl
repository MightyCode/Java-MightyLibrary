// Batch of 2D particles by instances: the vertices are the corners of a quad centered on (0, 0), each instance gives
// its center, its size, its turn, the region of the texture it shows and its color. The fragment shader is the one
// of the sprites: texture x color, then the light.
out vec2 texCoords;
flat out vec4 texRegion;
out vec4 vertexColor;
flat out vec4 flash;

// Corner of the quad, (-0.5, -0.5) to (0.5, 0.5)
layout(location = 0) in vec2 aCorner;
// World units
layout(location = 1) in vec2 aCenter;
layout(location = 2) in vec2 aSize;
// Radians, a quarter turn brings the right downwards (y goes down)
layout(location = 3) in float aRotation;
// Region of the texture shown: left, right, top, bottom (utils/textureRegion.glsl)
layout(location = 4) in vec4 aRegion;
// RGBA8 normalized, an sRGB color
layout(location = 5) in vec4 aColor;

uniform mat4 projection;
uniform mat4 view;

void main()
{
    vec2 local = aCorner * aSize;
    float c = cos(aRotation), s = sin(aRotation);
    vec2 place = aCenter + vec2(local.x * c - local.y * s, local.x * s + local.y * c);
    gl_Position = projection * view * vec4(place, 0.0f, 1.0f);
    texCoords = vec2(mix(aRegion.x, aRegion.y, aCorner.x + 0.5f), mix(aRegion.z, aRegion.w, aCorner.y + 0.5f));
    texRegion = aRegion;
    vertexColor = aColor;
    flash = vec4(0.0f);
}
