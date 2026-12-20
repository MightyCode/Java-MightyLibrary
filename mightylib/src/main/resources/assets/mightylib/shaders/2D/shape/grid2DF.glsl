// The grid alone (out of the batch): its body is gridColor() of utils/shapeKinds2D.glsl
#include "utils/shapeKinds2D.glsl"
#include "utils/light2D.glsl"

void main() {
    FragColor = lit2D(gridColor(shapeFragmentPixel(), shapeFillColor()));
}
