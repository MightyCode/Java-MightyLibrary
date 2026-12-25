in vec2 texCoords;

out vec4 FragColor;

// The image, written as read: the result of a single pass brought back into the surface of the view
uniform sampler2D mlScreen;

void main() {
    FragColor = texture(mlScreen, texCoords);
}
