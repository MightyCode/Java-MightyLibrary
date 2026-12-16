package io.github.mightycode.mightylibdemo.scenes.scene3d;

import io.github.mightycode.mightylib.graphics.renderer._3D.heightMap.HeightMapColorFunctions;
import io.github.mightycode.mightylib.graphics.renderer._3D.heightMap.HeightMapRenderer;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import org.joml.Vector3f;

/**
 * A heightmap made from a texture, 10000 units wide under the rest of the world (a vertex every 20 units, heights
 * from -470 to 130): flat land at 0.7 of its height, mountains raised steeply above 0.9, colored by height, lit by
 * the light of the cubes.
 */
public final class TerrainZone3D {
    private final Camera3D camera;

    private HeightMapRenderer heightMap;

    public TerrainZone3D(Camera3D camera) {
        this.camera = camera;
    }

    /** @param lightPosition the position of the light of the cubes (CubesZone3D.lightPosition) */
    public void launch(Vector3f lightPosition) {
        heightMap = new HeightMapRenderer("dispMap1", true);
        // Its peaks around the origin reach 105 - 250: under the other zones (their lowest point at y = -3)
        heightMap.setPosition(new Vector3f(-4140, -1170, -4640));
        heightMap.setScale(new Vector3f(10000, 1000, 10000));

        heightMap.addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef())
                .addShaderValue("worldColor", Vector3f.class, new Vector3f(1f, 1f, 1f))
                .addShaderValue("lightPos", Vector3f.class, lightPosition)
                .addShaderValue("lightColor", Vector3f.class, CubesZone3D.LightMaterial().Diffuse);

        heightMap.setHeightMapper((height, min, max) -> {
            if (height < 0.7f) {
                return 0.7f; // Water / flat land
            } else if (height < 0.9f) {
                return height;
            } else {
                // Steep transition for mountains
                float t = (height - 0.9f) / 0.1f;
                return 0.7f + (float) Math.pow(t, 0.5) * 0.6f; // sharper raise, nonlinear
            }
        }).setColorMapper(HeightMapColorFunctions.HeightToColorMountain(0.7f, 0.75f, 0.9f));
        heightMap.load();
    }

    public void display() {
        heightMap.display();
    }

    public void unload() {
        if (heightMap != null)
            heightMap.unload();
    }
}
