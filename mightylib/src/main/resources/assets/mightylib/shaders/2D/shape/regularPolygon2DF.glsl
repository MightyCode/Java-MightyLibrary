// The shape alone (out of the batch): its body is regularPolygonDistance() of utils/shapeKinds2D.glsl
#include "utils/shapeKinds2D.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    FragColor = lit2D(shapeColor(regularPolygonDistance()));
}
