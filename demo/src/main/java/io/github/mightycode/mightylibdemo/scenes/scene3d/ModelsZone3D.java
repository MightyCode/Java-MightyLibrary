package io.github.mightycode.mightylibdemo.scenes.scene3d;

import io.github.mightycode.mightylib.graphics.lighting.MultiLightingManager;
import io.github.mightycode.mightylib.graphics.lighting.lights.DirectionalLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.LightDecrease;
import io.github.mightycode.mightylib.graphics.lighting.lights.PointLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.SpotLight;
import io.github.mightycode.mightylib.graphics.lighting.materials.BasicPhongMaterial;
import io.github.mightycode.mightylib.graphics.renderer._3D.ModelRenderer;
import io.github.mightycode.mightylib.graphics.renderer._3D.shape.CubeRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.models.Model;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Two models: stall.obj, its texture given by the scene (the file has no material), and the backpack of the
 * demonstration package loaded by Assimp with its material, lit by three colored point lights and a spotlight that
 * follows the camera. Without the package, a label on the screen says how to get it.
 */
public final class ModelsZone3D {
    // Model of the demonstration package (not in the repository), behind the stall
    private static final String BACKPACK_MODEL = "backpack";

    private final Camera3D camera;
    private final Resources resources;

    private ModelRenderer stall;
    private ModelRenderer backpack;
    private MultiLightingManager backpackLights;
    private CubeRenderer[] backpackLightCubes;
    private Text missingBackpackLabel;

    public ModelsZone3D(Camera3D camera, Resources resources) {
        this.camera = camera;
        this.resources = resources;
    }

    public void launch() {
        // stall.obj has no material: its texture is given here
        stall = new ModelRenderer("texture3D", "stall");
        stall.setTextureUniforms("ourTexture", null);
        stall.setDiffuseOverride("stall");
        stall.setPosition(new Vector3f(0.0f, 4.0f, 5.0f));
        stall.setScale(new Vector3f(0.75f, 0.75f, 0.75f));

        createBackpack();
    }

    // Model loaded by Assimp with its material, lit by three colored point lights and a spotlight following the camera
    private void createBackpack() {
        Model data = resources.getResource(Model.class, BACKPACK_MODEL);
        if (data == null || !data.isLoaded()) {
            String message = "Model '" + BACKPACK_MODEL + "' missing: run python tools/demo_assets.py";
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Scene3D : " + message);

            missingBackpackLabel = new Text();
            missingBackpackLabel.setFontSize(20).setText(message);
            missingBackpackLabel.setColor(ColorList.Red());
            missingBackpackLabel.setPosition(new Vector2f(5, 120));
            return;
        }

        Vector3f center = new Vector3f(0f, 4f, 13f);

        backpack = new ModelRenderer(BACKPACK_MODEL);
        backpack.setPosition(center);
        backpack.addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef());

        LightDecrease lightDecrease = new LightDecrease(1.0f, 0.09f, 0.032f);

        backpackLights = new MultiLightingManager("dirLight", "pointLights", "spotLight");
        backpackLights.setDirectionalLight(new DirectionalLight(new BasicPhongMaterial(
                new Vector3f(0.05f), new Vector3f(0.3f), new Vector3f(0.3f)))
                .setDirection(new Vector3f(-0.2f, -1.0f, -0.3f)));

        backpackLights.setSpotLight(new SpotLight(new BasicPhongMaterial(
                new Vector3f(0f), new Vector3f(0.6f), new Vector3f(0.8f)), lightDecrease)
                .setPosition(camera.getCamPosRef()).setDirection(camera.getLookAtVector())
                .enable());

        Vector3f[] offsets = {
                new Vector3f(3f, 1f, -2f),
                new Vector3f(-3f, 1f, -2f),
                new Vector3f(0f, 3f, 3f)
        };
        Vector3f[] colors = {
                new Vector3f(1f, 0.3f, 0.3f),
                new Vector3f(0.3f, 1f, 0.3f),
                new Vector3f(0.3f, 0.3f, 1f)
        };

        backpackLightCubes = new CubeRenderer[offsets.length];
        for (int i = 0; i < offsets.length; ++i) {
            Vector3f position = new Vector3f(center).add(offsets[i]);

            backpackLights.addPointLight(new PointLight(new BasicPhongMaterial(
                    new Vector3f(colors[i]).mul(0.05f), colors[i], colors[i]), lightDecrease)
                    .setPosition(position));

            backpackLightCubes[i] = new CubeRenderer("colorShape3D");
            backpackLightCubes[i].setPosition(position);
            backpackLightCubes[i].setScale(new Vector3f(0.2f));
            backpackLightCubes[i].setColorMode(new Color4f(colors[i], 1));
            backpackLightCubes[i].setNormal();
        }

        backpackLights.addRenderer(backpack);
    }

    // After the camera moved: the spotlight follows it
    public void update() {
        if (backpack == null)
            return;

        backpack.updateShaderValue("viewPos", camera.getCamPosRef());
        backpackLights.getSpotLight().setPosition(camera.getCamPosRef()).setDirection(camera.getLookAtVector());
        backpackLights.update();
    }

    public void display() {
        stall.display();

        if (backpack != null) {
            backpack.display();
            for (CubeRenderer cube : backpackLightCubes)
                cube.display();
        }
    }

    // On the screen, after the world: the label of the missing package
    public void displayLabel() {
        if (missingBackpackLabel != null)
            missingBackpackLabel.display();
    }

    public void unload() {
        if (stall != null)
            stall.unload();

        if (backpack != null) {
            backpack.unload();
            for (CubeRenderer cube : backpackLightCubes)
                cube.unload();
        }

        if (missingBackpackLabel != null)
            missingBackpackLabel.unload();
    }
}
