// A reduced level of the occlusion image of the 2D lighting (OcclusionImage): each texel holds the most of the four
// under it in the level before, the only one its texture gives while this one is drawn. Above one half where at least
// one texel of the image is opaque: the paths of utils/shadow2D.glsl jump over the others.
out vec4 FragColor;

uniform sampler2D ourTexture;

void main()
{
    ivec2 texel = ivec2(gl_FragCoord.xy) * 2;
    float most = max(max(texelFetch(ourTexture, texel, 0).r, texelFetch(ourTexture, texel + ivec2(1, 0), 0).r),
            max(texelFetch(ourTexture, texel + ivec2(0, 1), 0).r, texelFetch(ourTexture, texel + ivec2(1, 1), 0).r));
    FragColor = vec4(most, 0.0, 0.0, 1.0);
}
