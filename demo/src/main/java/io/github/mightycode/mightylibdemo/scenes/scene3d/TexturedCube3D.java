package io.github.mightycode.mightylibdemo.scenes.scene3d;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import org.joml.Vector3f;

// The textured cube of the 3D scene: the container textures and their samplers, the position of the camera (read at
// each draw), the shininess. Its lights are given by the zone, on the material or on each cube.
final class TexturedCube3D {
    private TexturedCube3D() {}

    // A new material of this lit shader (textureMaterial3D, textureMultipleLights3D), to share between cubes alike
    static Material Material(String shader, Camera3D camera) {
        return new Material(shader)
                .setMainTexture("container2")
                .setTextureChannel("container2_specular", 1)
                .addShaderValue("material.diffuse", Integer.class, 0)
                .addShaderValue("material.specular", Integer.class, 1)
                .addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef())
                .addShaderValue("material.shininess", Float.class, 64f);
    }
}
