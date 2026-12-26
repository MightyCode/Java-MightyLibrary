in vec2 texCoords;

out vec4 FragColor;

uniform sampler2D ourTexture;

// A final pass that can't be taken for the one of the engine: the inverse of the image
void main() {
    FragColor = vec4(1.0 - texture(ourTexture, texCoords).rgb, 1.0);
}
