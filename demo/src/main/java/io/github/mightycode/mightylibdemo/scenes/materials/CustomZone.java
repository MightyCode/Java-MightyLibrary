package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.utils.EDrawMode;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * Custom geometry with a custom shader (customStar2D): a star built by a MeshRenderer subclass that fills its own
 * mesh (triangle fan, a color per vertex, a uniform time), and a second one drawing a Mesh made by the zone. They lie
 * at different depths: with the depth test and the depth write the far one is hidden where they overlap.
 */
public final class CustomZone {
    /** The key of the zone (GLFW_KEY_..., a position), for the help of the scene. */
    public static final int DEPTH = GLFW_KEY_P;

    private static final String SHADER = "customStar2D";
    // The location of the color in the shader
    private static final int COLOR_CHANNEL = 3;

    // A renderer which fills its own mesh with a star
    private static final class StarRenderer extends MeshRenderer {
        private float time;

        StarRenderer(float innerRatio) {
            super(SHADER, false);

            Mesh star = getMesh();
            star.setDrawMode(EDrawMode.TriangleFan);
            fillStar(star, innerRatio);

            addShaderValue("time", Float.class, 0f);
        }

        void advance(float delta) {
            time += delta;
            updateShaderValue("time", time);
        }
    }

    private final DemoZoneArea area;

    private StarRenderer first;
    private MeshRenderer second;
    private float secondTime;
    private boolean depthTest;
    private Text state;

    // rect = {left, top, width, height} in units of the world
    public CustomZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Custom renderers and shader");

        float centerX = area.centerX() + 20;
        float centerY = area.y() + 70 + 150;

        first = new StarRenderer(0.45f);
        first.setPosition(new Vector3f(centerX - 80, centerY, 1f));
        first.setScale(new Vector3f(95f, 95f, 1f));

        // Retained by the renderer it is given to: unloaded when its last renderer is (Mesh.retain to keep it longer)
        Mesh secondMesh = new Mesh(false);
        secondMesh.setDrawMode(EDrawMode.TriangleFan);
        fillStar(secondMesh, 0.6f);
        second = new MeshRenderer(secondMesh, SHADER);
        second.addShaderValue("time", Float.class, 0f);
        second.setPosition(new Vector3f(centerX, centerY, -1f));
        second.setScale(new Vector3f(145f, 145f, 1f));

        state = area.text(DemoZoneArea.MARGIN, 380, 20);
        applyDepth();
    }

    // A star: the center, then outer and inner points alternately, back to the first one
    private static void fillStar(Mesh mesh, float innerRatio) {
        int points = 5;
        int vertexCount = points * 2 + 2;
        float[] positions = new float[vertexCount * 2];
        float[] colors = new float[vertexCount * 4];

        // The center
        colors[0] = colors[1] = colors[2] = colors[3] = 1f;

        for (int i = 0; i <= points * 2; ++i) {
            float radius = i % 2 == 0 ? 1f : innerRatio;
            double angle = Math.PI / 2 + i * Math.PI / points;
            int vertex = i + 1;

            positions[vertex * 2] = (float) (Math.cos(angle) * radius);
            positions[vertex * 2 + 1] = (float) (Math.sin(angle) * radius);

            colors[vertex * 4] = 0.5f + 0.5f * (float) Math.cos(i * 0.9);
            colors[vertex * 4 + 1] = 0.5f + 0.5f * (float) Math.sin(i * 0.9);
            colors[vertex * 4 + 2] = i % 2 == 0 ? 1f : 0.4f;
            colors[vertex * 4 + 3] = 1f;
        }

        mesh.addVboFloat(Mesh.COMMON_VERTEX_POSITION_CHANNEL, positions, 2, Mesh.STATIC_STORE);
        mesh.addVboFloat(COLOR_CHANNEL, colors, 4, Mesh.STATIC_STORE);
    }

    // A 2D shader gives neither depth test nor depth write by default: both are needed to hide the far star
    private void applyDepth() {
        first.setDepthTest(depthTest).setDepthWrite(depthTest);
        second.setDepthTest(depthTest).setDepthWrite(depthTest);
        state.setText("Depth test and write: " + (depthTest ? "on, the far star is hidden"
                : "off, the last drawn star is in front"));
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(DEPTH)) {
            depthTest = !depthTest;
            applyDepth();
        }

        float delta = GameTime.DeltaTime();
        first.advance(delta);
        first.setRotationZ(first.getRotationAngle() + delta * 0.5f);

        secondTime += delta;
        second.updateShaderValue("time", secondTime);
        second.setRotationZ(-secondTime * 0.3f);
    }

    public void display() {
        area.display();
        // The second one is drawn last: it hides the first one only when the depth test is off
        first.display();
        second.display();
    }

    public void unload() {
        area.unload();
        if (first != null)
            first.unload();
        if (second != null)
            second.unload();
    }
}
