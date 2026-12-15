package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer.MeshRenderer;
import io.github.mightycode.mightylib.graphics.renderer.utils.EDrawMode;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2i;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * Shows how to draw custom geometry with a custom shader: a star (triangle fan with a color per vertex)
 * built by a MeshRenderer subclass, and a second one drawing a Mesh created by the scene.
 * Key P: toggles the depth test (the stars are at different depths and overlap).
 */
public class CustomRenderer2D extends Scene {
    private static final String SHADER = "customStar2D";
    private static final int COLOR_CHANNEL = 3;

    // A renderer which fills its own mesh with a star
    private static class StarRenderer extends MeshRenderer {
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

    private StarRenderer first;
    private MeshRenderer second;
    private float secondTime;
    private boolean depthTest;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("P toggles the depth test");

        DemoCamera.free(this);
        setClearColor(20, 20, 40, 1f);

        Vector2i size = context().getWindow().getInfo().getSizeRef();
        float centerX = size.x / 2f;
        float centerY = size.y / 2f;

        first = new StarRenderer(0.45f);
        first.setPosition(new Vector3f(centerX - 150, centerY, 1f));
        first.setScale(new Vector3f(180f, 180f, 1f));

        // Retained by the renderer it is given to: unloaded when its last renderer is (Mesh.retain to keep it longer)
        Mesh secondMesh = new Mesh(false);
        secondMesh.setDrawMode(EDrawMode.TriangleFan);
        fillStar(secondMesh, 0.6f);
        second = new MeshRenderer(secondMesh, SHADER);
        second.addShaderValue("time", Float.class, 0f);
        second.setPosition(new Vector3f(centerX, centerY, -1f));
        second.setScale(new Vector3f(280f, 280f, 1f));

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
        // The location of the color in the shader
        mesh.addVboFloat(COLOR_CHANNEL, colors, 4, Mesh.STATIC_STORE);
    }

    // A 2D shader gives neither depth test nor depth write by default: both are needed to hide the far star
    private void applyDepth() {
        first.setDepthTest(depthTest).setDepthWrite(depthTest);
        second.setDepthTest(depthTest).setDepthWrite(depthTest);
    }

    @Override
    public void update() {
        super.update();

        IInputManager inputManager = context().getInputManager();
        KeyboardManager keyboardManager = context().getKeyboardManager();

        if (inputManager.inputPressed(ActionId.ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[]{});

        if (keyboardManager.keyPressed(GLFW_KEY_P)) {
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

    @Override
    public void display() {
        clear();

        // The second one is drawn last: it hides the first one only when the depth test is off
        first.display();
        second.display();

        demoHelp.display();
        super.display();
    }

    @Override
    public void unload() {
        super.unload();

        first.unload();
        second.unload();
    }
}
