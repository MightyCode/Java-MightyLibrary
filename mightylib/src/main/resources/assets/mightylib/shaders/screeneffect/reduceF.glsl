out vec4 FragColor;

// The image of a view finer than its virtual pixels (ScreenEffects2D), one pixel per virtual pixel: the exact mean, on
// linear values, of the pixels each holds. Each pixel of the image is read once, by one pixel of the result: what moves
// by less than a virtual pixel neither appears nor fades at once.
uniform sampler2D mlScreen;
// Pixels of the image per virtual pixel, along each side
uniform int mlReduceScale;

void main() {
    ivec2 first = ivec2(gl_FragCoord.xy) * mlReduceScale;
    vec4 sum = vec4(0.0);
    for (int y = 0; y < mlReduceScale; ++y) {
        for (int x = 0; x < mlReduceScale; ++x)
            sum += texelFetch(mlScreen, first + ivec2(x, y), 0);
    }
    FragColor = sum / float(mlReduceScale * mlReduceScale);
}
