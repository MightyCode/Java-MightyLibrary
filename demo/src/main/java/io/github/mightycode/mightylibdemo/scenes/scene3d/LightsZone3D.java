package io.github.mightycode.mightylibdemo.scenes.scene3d;

import io.github.mightycode.mightylib.graphics.lighting.MultiLightingManager;
import io.github.mightycode.mightylib.graphics.lighting.lights.DirectionalLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.LightDecrease;
import io.github.mightycode.mightylib.graphics.lighting.lights.PointLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.SpotLight;
import io.github.mightycode.mightylib.graphics.lighting.materials.BasicPhongMaterial;
import io.github.mightycode.mightylib.graphics.lighting.materials.PhongMaterial;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.RendererUtils;
import io.github.mightycode.mightylib.graphics.renderer._3D.shape.CubeRenderer;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.math.MightyMath;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

/**
 * Three clusters of the same ten textured crates: lit by a directional light (one material shared by the crates), by
 * a point light (one material too, the light fading with the distance), and by several lights at once (a directional
 * light, four point lights and a spotlight that follows the camera, MultiLightingManager).
 */
public final class LightsZone3D {
    /** Where the clusters are in the world: the first one around it, the second at +20 in x, the third at -30 in z. */
    public static final Vector3fc ORIGIN = new Vector3f(-60, 4, 0);

    // The places of the crates of a cluster, around its origin; each one turned 20 degrees more than the previous one
    private static final Vector3f[] POSITIONS = {
            new Vector3f(0.0f, 0.0f, 0.0f),
            new Vector3f(2.0f, 5.0f, -15.0f),
            new Vector3f(-1.5f, -2.2f, -2.5f),
            new Vector3f(-3.8f, -2.0f, -12.3f),
            new Vector3f(2.4f, -0.4f, -3.5f),
            new Vector3f(-1.7f, 3.0f, -7.5f),
            new Vector3f(1.3f, -2.0f, -2.5f),
            new Vector3f(1.5f, 2.0f, -2.5f),
            new Vector3f(1.5f, 0.2f, -1.5f),
            new Vector3f(-1.3f, 1.0f, -1.5f)
    };
    private static final Vector3fc POINT_CLUSTER = new Vector3f(20, 0, 0);
    private static final Vector3fc MULTIPLE_CLUSTER = new Vector3f(0, 0, -30);

    private final Camera3D camera;

    private CubeRenderer[] directionalCrates;
    private CubeRenderer[] pointCrates;
    private CubeRenderer[] multipleCrates;
    private CubeRenderer pointLightCube;
    private CubeRenderer[] multipleLightCubes;
    private MultiLightingManager lightManager;

    public LightsZone3D(Camera3D camera) {
        this.camera = camera;
    }

    public void launch() {
        LightDecrease lightDecrease = new LightDecrease(1.0f, 0.09f, 0.032f);
        BasicPhongMaterial pointLightReference = new BasicPhongMaterial(
                new Vector3f(0.05f), new Vector3f(0.8f), new Vector3f(1.0f)
        );

        DirectionalLight directionalLight = new DirectionalLight(PhongMaterial.Ruby())
                .setDirection(new Vector3f(-0.2f, -1.0f, -0.3f));

        // Every crate lit by the directional light draws alike: one material, shared (retained by each crate)
        Material directionalMaterial = TexturedCube3D.Material("textureMaterial3D", camera)
                .addShaderValue("light.vector", Vector4f.class,
                        RendererUtils.ToLightDirection(directionalLight.getDirection()));
        directionalLight.copyBasicPhongMaterial().addTo(directionalMaterial, "light");
        directionalCrates = cluster(directionalMaterial, new Vector3f());

        pointLightCube = lightCube(new Vector3f(20, 2, 0).add(ORIGIN), pointLightReference);

        // The same for the crates lit by the point light
        Material pointMaterial = TexturedCube3D.Material("textureMaterial3D", camera)
                .addShaderValue("light.vector", Vector4f.class,
                        RendererUtils.ToLightPosition(pointLightCube.position()))
                .addShaderValue("light.useDistance", Integer.class, 1);
        lightDecrease.addTo(pointMaterial, "light");
        pointLightReference.addTo(pointMaterial, "light");
        pointCrates = cluster(pointMaterial, POINT_CLUSTER);

        lightManager = new MultiLightingManager("dirLight", "pointLights", "spotLight");
        lightManager.setDirectionalLight(directionalLight.copy());
        lightManager.setSpotLight(
                new SpotLight(PhongMaterial.YellowPlastic(), lightDecrease)
                        .setPosition(camera.getCamPosRef()).setDirection(camera.getLookAtVector())
                        .enable()
        );

        Vector3f[] lightPositions = {
                new Vector3f(0.7f, 0.2f, 2.0f),
                new Vector3f(2.3f, -3.3f, -4.0f),
                new Vector3f(-4.0f, 2.0f, -12.0f),
                new Vector3f(0.0f, 0.0f, -3.0f)
        };
        multipleLightCubes = new CubeRenderer[lightPositions.length];
        for (int i = 0; i < lightPositions.length; ++i) {
            Vector3f position = new Vector3f(lightPositions[i]).add(MULTIPLE_CLUSTER).add(ORIGIN);
            multipleLightCubes[i] = lightCube(position, pointLightReference);
            lightManager.addPointLight(new PointLight(pointLightReference, lightDecrease).setPosition(position));
        }

        // The lights are values of each crate, the rest is shared
        multipleCrates = cluster(TexturedCube3D.Material("textureMultipleLights3D", camera), MULTIPLE_CLUSTER);
        for (CubeRenderer crate : multipleCrates)
            lightManager.addRenderer(crate);
    }

    // The ten crates of a cluster at this place from the origin of the zone, all of this material
    private static CubeRenderer[] cluster(Material material, Vector3fc offset) {
        CubeRenderer[] crates = new CubeRenderer[POSITIONS.length];
        for (int i = 0; i < crates.length; ++i) {
            CubeRenderer crate = new CubeRenderer(material);
            crate.setTexturePosition();
            crate.setNormal();
            crate.setPosition(new Vector3f(POSITIONS[i]).add(offset).add(ORIGIN));
            crate.setRotation(MightyMath.toRads(20.0f * i), new Vector3f(1.0f, 0.3f, 0.5f).normalize());
            crates[i] = crate;
        }
        return crates;
    }

    // A small cube of the color of a light, where it is
    private static CubeRenderer lightCube(Vector3f position, BasicPhongMaterial light) {
        CubeRenderer cube = new CubeRenderer("colorShape3D");
        cube.setPosition(position);
        cube.setScale(new Vector3f(0.3f));
        cube.setColorMode(new Color4f(light.Diffuse, 1));
        cube.setNormal();
        return cube;
    }

    // After the camera moved: the spotlight follows it
    public void update() {
        lightManager.getSpotLight().setPosition(camera.getCamPosRef()).setDirection(camera.getLookAtVector());
        lightManager.update();
    }

    public void display() {
        for (int i = 0; i < POSITIONS.length; ++i) {
            directionalCrates[i].display();
            pointCrates[i].display();
            multipleCrates[i].display();
        }

        pointLightCube.display();
        for (CubeRenderer cube : multipleLightCubes)
            cube.display();
    }

    public void unload() {
        if (directionalCrates == null)
            return;

        for (int i = 0; i < POSITIONS.length; ++i) {
            directionalCrates[i].unload();
            pointCrates[i].unload();
            multipleCrates[i].unload();
        }

        pointLightCube.unload();
        for (CubeRenderer cube : multipleLightCubes)
            cube.unload();
    }
}
