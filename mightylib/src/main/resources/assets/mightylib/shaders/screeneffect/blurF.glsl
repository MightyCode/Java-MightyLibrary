in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// How far a pixel spreads, in virtual pixels (BlurEffect2D.MAX_RADIUS at most), multiplied by the intensity
uniform float mlBlurRadius;

// One direction per pass: along x, then along y. A read per virtual pixel: on a finer image each of its pixels reads
// those at its own place in the virtual pixels around, the same blur moved by the pixels of the image. The weights fall
// to about a seventh at the radius
void main() {
    float radius = mlBlurRadius * mlIntensity;
    vec2 direction = mlPass == 0 ? vec2(mlTexelSize.x, 0.0) : vec2(0.0, mlTexelSize.y);
    float falloff = -2.0 / (radius * radius);

    vec4 sum = screenIn(texCoords);
    float weights = 1.0;
    int last = int(ceil(radius));
    for (int i = 1; i <= last; ++i) {
        float weight = exp(falloff * float(i * i));
        sum += weight * (screenIn(texCoords + float(i) * direction) + screenIn(texCoords - float(i) * direction));
        weights += 2.0 * weight;
    }
    FragColor = screenOut(sum / weights);
}
