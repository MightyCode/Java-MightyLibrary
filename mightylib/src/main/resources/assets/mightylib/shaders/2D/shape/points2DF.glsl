// PointsRenderer: shapeData0.y = 0 for round points, 1 for square ones
#include "utils/shape2D.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    float d = shapeData0.y > 0.5 ? sdRoundedBox(shapeLocal, shapeHalfSize, vec4(0.0))
            : sdCircle(shapeLocal, shapeHalfSize.x);
    FragColor = lit2D(shapeColor(d));
}
