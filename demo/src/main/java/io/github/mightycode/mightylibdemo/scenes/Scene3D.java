package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera3DCreationInfo;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.DebugInfoCamera3D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera3DComponent;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.AxisId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.scene3d.CubesZone3D;
import io.github.mightycode.mightylibdemo.scenes.scene3d.LightsZone3D;
import io.github.mightycode.mightylibdemo.scenes.scene3d.ModelsZone3D;
import io.github.mightycode.mightylibdemo.scenes.scene3d.TerrainZone3D;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F7;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_V;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * The 3D scene of the demo, zones of one world (DemoZones.of3D: going to a zone puts the camera at its point of view),
 * a class each in scenes/scene3d: cubes lit by one light, crates lit by directional, point and several lights,
 * models, a heightmap. V splits the view to compare the lighting in linear and in gamma.
 * Check: python tools/scenario.py "scene Scene3D" wait-loaded "zone" "zone models" "?camera" "input key V" "?colorspace"
 */
public class Scene3D extends Scene {
    private static final Camera3DCreationInfo SCENE_CCI = new Camera3DCreationInfo(35.5f, new Vector3f(0, 4, 0));

    private CubesZone3D cubes;
    private LightsZone3D lights;
    private ModelsZone3D models;
    private TerrainZone3D terrain;

    private Text originLabel;

    private FreeCamera3DComponent cameraComponent;
    private DemoHelp demoHelp;
    private DemoZones zones;
    // V: the world drawn twice, linear on the left half of the view, gamma on the right one
    private boolean split;

    public Scene3D() {
        super(SCENE_CCI);
    }

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{
                "crates3d", "litcrates3d", "stall3d", "backpack3d"
        };
    }

    @Override
    public void launch(String[] args) {
        // Lit scene: lighting and blending in linear (F7 switches it)
        setColorSpace(ERenderColorSpace.LINEAR);

        context().getMouseManager().setCursor(false);
        Color4f clearColor = ColorList.DarkGrey();
        setClearColor(clearColor.getR(), clearColor.getG(), clearColor.getB(), clearColor.getA());

        camera3D().setSpeed(new Vector3f(10));
        // Initial view: toward the lit cubes (z < 0); the stall (z > 0) is large and hides the backpack from here
        camera3D().lookAt(new Vector3f(1, 3, -8));
        cameraComponent = new FreeCamera3DComponent(context().getInputManager(), camera3D(),
                AxisId.freeCamera3DInputs());
        addUpdatable(cameraComponent);

        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(GLFW_KEY_W) + " " + demoHelp.key(GLFW_KEY_A) + " "
                                + demoHelp.key(GLFW_KEY_S) + " " + demoHelp.key(GLFW_KEY_D)
                                + " and the mouse move the camera, " + demoHelp.key(GLFW_KEY_SPACE) + " and "
                                + demoHelp.key(GLFW_KEY_LEFT_CONTROL) + " up and down, "
                                + demoHelp.key(GLFW_KEY_LEFT_SHIFT) + " faster",
                        demoHelp.key(GLFW_KEY_TAB) + " locks the view and shows the cursor",
                        demoHelp.key(GLFW_KEY_F7) + " switches the lighting between linear and gamma",
                        demoHelp.key(GLFW_KEY_V) + " splits the view: linear on the left, gamma on the right")
                .commands("zone", "zone models", "colorspace");

        addUpdatableAndDisplayable(
                new DebugInfoCamera3D().init(camera3D(), new Vector2f(5, 5))
                        .addInfo(DebugInfoCamera3D.POSITION)
                        .addInfo(DebugInfoCamera3D.LOOK)
                        .addInfo(DebugInfoCamera3D.SPEED)
        );

        cubes = new CubesZone3D(camera3D());
        lights = new LightsZone3D(camera3D());
        models = new ModelsZone3D(camera3D(), resources());
        terrain = new TerrainZone3D(camera3D());
        cubes.launch();
        lights.launch();
        models.launch();
        terrain.launch(cubes.lightPosition());

        zones = DemoZones.of3D(this, cameraComponent);
        // Seen from z < 0: the stall (z > 0) stays behind the cubes; the models from x < 0, out of the sphere
        zones.place("cubes", new Vector3f(-12, 14, -22), new Vector3f(10, 4, -2))
                .place("lights", new Vector3f(9, 16, 18).add(LightsZone3D.ORIGIN),
                        new Vector3f(9, 0, -14).add(LightsZone3D.ORIGIN))
                .place("models", new Vector3f(-14, 7, 9), new Vector3f(0, 4, 9))
                .place("terrain", new Vector3f(0, 650, 3000), new Vector3f(0, -350, 0));

        originLabel = new Text();
        originLabel.setText("(0, 0, 0)")
                .setFontSize(60);
        originLabel.setColor(ColorList.Red());
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());

        // The camera has been moved by its component (super.update)
        if (context().getInputManager().inputPressed(ActionId.TAB)) {
            cameraComponent.toggleLookLocked();
            context().getMouseManager().invertCursorState();
        }

        if (context().getInputManager().inputPressed(ActionId.SPLIT_VIEW))
            split = !split;

        originLabel.setPosition(camera3D().worldPositionToScreen(new Vector3f(0), camera2D()));

        cubes.update();
        lights.update();
        models.update();

        camera3D().updateView();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        if (split) {
            Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
            int half = size.x / 2;

            // Each half forces its mode, the mode of the view comes back after (commands colorspace, F7)
            ERenderColorSpace viewMode = colorSpace();
            setScissor(0, 0, half, size.y);
            setColorSpace(ERenderColorSpace.LINEAR);
            displayWorld();
            setScissor(half, 0, size.x - half, size.y);
            setColorSpace(ERenderColorSpace.GAMMA);
            displayWorld();
            clearScissor();
            setColorSpace(viewMode);
        } else {
            displayWorld();
        }

        // On the whole view
        super.display();

        originLabel.display();
        models.displayLabel();
        zones.display();
        demoHelp.display();

        setAndDisplayRealScene();
    }

    // The 3D world, in the mode of the view
    private void displayWorld() {
        cubes.display();
        lights.display();
        terrain.display();
        models.display();
    }

    @Override
    public void unload() {
        super.unload();

        if (cubes != null) {
            cubes.unload();
            lights.unload();
            models.unload();
            terrain.unload();
            originLabel.unload();
        }
    }
}
