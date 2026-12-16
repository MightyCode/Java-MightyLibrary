package io.github.mightycode.mightylibdemo.scenes.scene3d;

import io.github.mightycode.mightylib.graphics.lighting.materials.BasicPhongMaterial;
import io.github.mightycode.mightylib.graphics.lighting.materials.PhongMaterial;
import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.RendererUtils;
import io.github.mightycode.mightylib.graphics.renderer._3D.shape.CubeRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * One light that moves to and fro above three cubes: a color with the light of the shader, a material (emerald) and a
 * texture with its specular map; a platform of crates whose displacement map moves, and a lit sphere.
 */
public final class CubesZone3D {
    // The vertices of the crates of the platform: a position and texture coordinates per vertex, six per face
    private static final int LINE_SIZE = 5;
    private static final int FACE_SIZE = LINE_SIZE * 6;
    private static final int BOX_SIZE = FACE_SIZE * 6;

    private final Camera3D camera;

    private CubeRenderer light;
    private CubeRenderer cubeColorLighting;
    private CubeRenderer cubeColorMaterial;
    private CubeRenderer cubeTexturedMaterial;
    private MeshRenderer platform;
    private MeshRenderer sphere;

    private FloatTweening displacementTweening;
    private FloatTweening lightTweening;
    private ShaderValue time;

    public CubesZone3D(Camera3D camera) {
        this.camera = camera;
    }

    public void launch() {
        time = new ShaderValue("time", Float.class, 0f);

        cubeColorLighting = new CubeRenderer("colorLighting3D");
        cubeColorLighting.setPosition(new Vector3f(-1f, 3.0f, -4f));
        cubeColorLighting.setColorMode(ColorList.Red());
        cubeColorLighting.setNormal();

        light = new CubeRenderer("colorShape3D");
        light.setPosition(new Vector3f(-1f, 10.0f, -4f));
        light.setScale(new Vector3f(0.3f));
        light.setColorMode(ColorList.White());
        light.setNormal();

        BasicPhongMaterial lightMaterial = LightMaterial();

        cubeColorLighting.addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef())
                .addShaderValue("worldColor", Vector3f.class, new Vector3f(0.2f, 0.5f, 0.2f))
                .addShaderValue("lightPos", Vector3f.class, light.position())
                .addShaderValue("lightColor", Vector3f.class, lightMaterial.Diffuse);

        // Platform of crates
        platform = new MeshRenderer("textureDisplacement3D", false);
        float[] cratesInfo = createCrates(10);
        platform.getMesh().addAllVbo(cratesInfo, new int[]{3, 2}, Mesh.STATIC_STORE, Mesh.STATIC_STORE);
        platform.setMainTextureChannel("container");
        // Displacement texture of the crates
        platform.addTextureChannel("dispMap1", "displacementMap", 1);
        platform.addShaderValue("time", Float.class, time.getObjectTyped(Float.class));

        sphere = new MeshRenderer("colorLighting3D", true);
        computeSphere(sphere);
        sphere.setScale(new Vector3f(10, 10, 10));
        sphere.setPosition(new Vector3f(20, 10, 10));

        cubeColorLighting.copyShaderValuesTo(sphere, false);

        cubeColorMaterial = new CubeRenderer("colorMaterial3D");
        cubeColorMaterial.setPosition(new Vector3f(-1f, 3.0f, -8f));
        cubeColorMaterial.setNoColorNoTextureMode();
        cubeColorMaterial.setNormal();

        cubeColorMaterial.addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef())
                .addShaderValue("light.vector", Vector4f.class, RendererUtils.ToLightPosition(light.position()));
        lightMaterial.addTo(cubeColorMaterial, "light");
        PhongMaterial.Emerald().addTo(cubeColorMaterial, "material");

        cubeTexturedMaterial = new CubeRenderer("textureMaterial3D");
        cubeTexturedMaterial.setPosition(new Vector3f(3f, 3.0f, -8f));
        cubeTexturedMaterial.setTexturePosition();
        cubeTexturedMaterial.setNormal();
        cubeTexturedMaterial.setMainTextureChannel("container2", "material.diffuse");
        cubeTexturedMaterial.addTextureChannel("container2_specular", "material.specular", 1);

        cubeTexturedMaterial
                .addShaderValue("viewPos", Vector3f.class, camera.getCamPosRef())
                .addShaderValue("light.vector", Vector4f.class, RendererUtils.ToLightPosition(light.position()))
                .addShaderValue("material.shininess", Float.class, 64f);

        lightMaterial.addTo(cubeTexturedMaterial, "light");

        displacementTweening = new FloatTweening();
        displacementTweening.setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.InOut)
                .setTweeningOption(ETweeningOption.LoopMirrored)
                .initTwoValue(5f, 0f, 1f);

        lightTweening = new FloatTweening();
        lightTweening.setTweeningValues(ETweeningType.Quadratic, ETweeningBehaviour.InOut)
                .setTweeningOption(ETweeningOption.LoopMirrored)
                .initTwoValue(5f, 0f, (float) Math.PI * 2);
    }

    /** The light of the zone, also the one of the terrain: ambient, diffuse, specular. */
    public static BasicPhongMaterial LightMaterial() {
        return new BasicPhongMaterial(new Vector3f(0.2f), new Vector3f(0.5f), new Vector3f(1));
    }

    /** The position of the light, moved by update (the same vector all along the zone). */
    public Vector3f lightPosition() {
        return light.position();
    }

    // After the camera moved
    public void update() {
        displacementTweening.update();

        time.setObject(displacementTweening.value());
        platform.updateShaderValue("time", time.getObjectTyped(Float.class));

        lightTweening.update();

        light.setX(lightTweening.value() * 2);

        cubeColorLighting.updateShaderValue("viewPos", camera.getCamPosRef());
        cubeColorLighting.updateShaderValue("lightPos", light.position());

        cubeColorMaterial.updateShaderValue("viewPos", camera.getCamPosRef());
        cubeColorMaterial.updateShaderValue("light.vector", RendererUtils.ToLightPosition(light.position()));

        cubeTexturedMaterial.updateShaderValue("viewPos", camera.getCamPosRef());
        cubeTexturedMaterial.updateShaderValue("light.vector", RendererUtils.ToLightPosition(light.position()));
    }

    public void display() {
        light.display();
        cubeColorLighting.display();
        cubeColorMaterial.display();
        cubeTexturedMaterial.display();
        platform.display();
        sphere.display();
    }

    public void unload() {
        if (light == null)
            return;

        platform.unload();
        cubeColorLighting.unload();
        cubeColorMaterial.unload();
        cubeTexturedMaterial.unload();
        light.unload();
        sphere.unload();
    }

    // A platform of size x size crates, one unit each, its top at y = 2
    private static float[] createCrates(int size) {
        float[] array = new float[size * size * BOX_SIZE];

        for (int i = 0; i < size; ++i) {
            for (int a = 0; a < size; ++a)
                placeCrate(array, a, 1, -i, a, i, size);
        }

        return array;
    }

    private static void placeCrate(float[] array, float realPosX, float realPosZ, float realPosY, int posX, int posY,
                                   int maxSizeY) {
        int index = BOX_SIZE * (posY * maxSizeY + posX);
        placeCoords(array, realPosX, realPosZ, realPosY, index);
        placeTextureCoords(array, index);
    }

    private static void placeCoords(float[] array, float realPosX, float realPosZ, float realPosY, int index) {
        // Right
        place(array, new float[]{realPosX, realPosZ, realPosY}, index);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY}, index + LINE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY}, index + 2 * LINE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY}, index + 3 * LINE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY}, index + 4 * LINE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY}, index + 5 * LINE_SIZE);

        // Down
        place(array, new float[]{realPosX, realPosZ, realPosY + 1}, index + FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY + 1}, index + LINE_SIZE + FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 2 * LINE_SIZE + FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 3 * LINE_SIZE + FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY + 1}, index + 4 * LINE_SIZE + FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY + 1}, index + 5 * LINE_SIZE + FACE_SIZE);

        // Left
        place(array, new float[]{realPosX, realPosZ, realPosY}, index + 2 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY + 1}, index + LINE_SIZE + 2 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY + 1}, index + 2 * LINE_SIZE + 2 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY + 1}, index + 3 * LINE_SIZE + 2 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY}, index + 4 * LINE_SIZE + 2 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY}, index + 5 * LINE_SIZE + 2 * FACE_SIZE);

        // Up
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 3 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY}, index + LINE_SIZE + 3 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY}, index + 2 * LINE_SIZE + 3 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY}, index + 3 * LINE_SIZE + 3 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY + 1}, index + 4 * LINE_SIZE + 3 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 5 * LINE_SIZE + 3 * FACE_SIZE);

        // Bottom
        place(array, new float[]{realPosX, realPosZ, realPosY}, index + 4 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY}, index + LINE_SIZE + 4 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY + 1}, index + 2 * LINE_SIZE + 4 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ, realPosY + 1}, index + 3 * LINE_SIZE + 4 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY + 1}, index + 4 * LINE_SIZE + 4 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ, realPosY}, index + 5 * LINE_SIZE + 4 * FACE_SIZE);

        // Top
        place(array, new float[]{realPosX, realPosZ + 1, realPosY}, index + 5 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY}, index + LINE_SIZE + 5 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 2 * LINE_SIZE + 5 * FACE_SIZE);
        place(array, new float[]{realPosX + 1, realPosZ + 1, realPosY + 1}, index + 3 * LINE_SIZE + 5 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY + 1}, index + 4 * LINE_SIZE + 5 * FACE_SIZE);
        place(array, new float[]{realPosX, realPosZ + 1, realPosY}, index + 5 * LINE_SIZE + 5 * FACE_SIZE);
    }

    private static void placeTextureCoords(float[] array, int index) {
        for (int i = 0; i < 6; ++i) {
            place(array, new float[]{0.0f, 1.0f}, index + i * FACE_SIZE + 3);
            place(array, new float[]{1.0f, 1.0f}, index + i * FACE_SIZE + 3 + LINE_SIZE);
            place(array, new float[]{1.0f, 0.0f}, index + i * FACE_SIZE + 3 + 2 * LINE_SIZE);
            place(array, new float[]{1.0f, 0.0f}, index + i * FACE_SIZE + 3 + 3 * LINE_SIZE);
            place(array, new float[]{0.0f, 0.0f}, index + i * FACE_SIZE + 3 + 4 * LINE_SIZE);
            place(array, new float[]{0.0f, 1.0f}, index + i * FACE_SIZE + 3 + 5 * LINE_SIZE);
        }
    }

    private static void place(float[] array, float[] value, int coordStart) {
        System.arraycopy(value, 0, array, coordStart, value.length);
    }

    // A sphere of radius 1: 70 sectors, 70 stacks, its positions and normals
    private static void computeSphere(MeshRenderer renderer) {
        float radius = 1;
        int sector = 70;
        int stack = 70;

        List<Integer> indices = new ArrayList<>();
        List<Float> positions = new ArrayList<>();
        List<Float> normals = new ArrayList<>();

        float lengthInv = 3.0f * radius;
        float sectorStep = 2f * (float) Math.PI / sector;
        float stackStep = (float) Math.PI / stack;

        for (int i = 0; i <= stack; ++i) {
            float stackAngle = (float) Math.PI * 0.5f - i * stackStep;
            float xy = radius * (float) Math.cos(stackAngle);
            float z = radius * (float) Math.sin(stackAngle);

            for (int j = 0; j <= sector; ++j) {
                float sectorAngle = j * sectorStep;
                float x = xy * (float) Math.cos(sectorAngle);
                float y = xy * (float) Math.sin(sectorAngle);

                positions.add(x);
                positions.add(y);
                positions.add(z);

                normals.add(x * lengthInv);
                normals.add(y * lengthInv);
                normals.add(z * lengthInv);
            }
        }

        for (int i = 0; i < stack; ++i) {
            int k1 = i * (sector + 1);
            int k2 = k1 + sector + 1;

            for (int j = 0; j < sector; ++j, ++k1, ++k2) {
                if (i != 0) {
                    indices.add(k1);
                    indices.add(k2);
                    indices.add(k1 + 1);
                }

                if (i != (stack - 1)) {
                    indices.add(k1 + 1);
                    indices.add(k2);
                    indices.add(k2 + 1);
                }
            }
        }

        renderer.getMesh().setEbo(indices.stream().mapToInt(index -> index).toArray());
        renderer.getMesh().addVboFloat(ToArray(positions), 3, Mesh.STATIC_STORE);
        renderer.getMesh().addVboFloat(ToArray(normals), 3, Mesh.STATIC_STORE);
    }

    private static float[] ToArray(List<Float> values) {
        float[] array = new float[values.size()];
        for (int i = 0; i < array.length; ++i)
            array[i] = values.get(i);
        return array;
    }
}
