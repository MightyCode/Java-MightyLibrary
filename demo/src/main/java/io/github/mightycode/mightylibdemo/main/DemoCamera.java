package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera2DComponent;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The camera controls of the 2D scenes of the demo: Z Q S D (on an AZERTY keyboard) and the arrows move the camera,
 * Shift held doubles the speed, the right button drags the world, the wheel zooms around the mouse. The keys are the
 * move actions of the demo (ActionId.MOVE_*_2D), so a scene that uses them for something else gives them up.
 */
public final class DemoCamera {
    // The scenes that asked for the free camera, with the button that drags their world: what their help says.
    // Weak: a scene left is forgotten. Engines run on several threads (tests).
    private static final Map<Scene, InputAction> FREE = Collections.synchronizedMap(new WeakHashMap<>());

    private DemoCamera() {}

    /** The free camera on the 2D camera of this scene (call it in the launch of the scene), updated with it. */
    public static FreeCamera2DComponent free(Scene scene) {
        return free(scene, ActionId.RIGHT_CLICK);
    }

    /** The same, the world dragged with this mouse button (a scene that uses the right one itself). */
    public static FreeCamera2DComponent free(Scene scene, InputAction drag) {
        FreeCamera2DComponent camera = create(scene.context(), scene.camera2D(), drag);
        scene.addUpdatable(camera);
        FREE.put(scene, drag);
        return camera;
    }

    /** The button that drags the world of this scene, null if the scene did not ask for the free camera. */
    public static InputAction DragOf(Scene scene) {
        return FREE.get(scene);
    }

    /** The free camera on the 2D camera of a view of another window (call it in its launch), updated with it. */
    public static FreeCamera2DComponent free(WindowView view) {
        FreeCamera2DComponent camera = create(view.window(), view.camera2D(), ActionId.RIGHT_CLICK);
        view.addUpdatable(camera);
        return camera;
    }

    // The mouse positions are virtual: the zoom around the mouse divides them by the virtual size
    private static FreeCamera2DComponent create(WindowContext window, Camera2D camera2D, InputAction drag) {
        return new FreeCamera2DComponent(window.getInputManager(), window.getMouseManager(), camera2D,
                window.getWindow().getInfo().getVirtualSizeRef(), ActionId.SHIFT)
                .setMove(ActionId.MOVE_LEFT_2D, ActionId.MOVE_RIGHT_2D, ActionId.MOVE_UP_2D, ActionId.MOVE_DOWN_2D)
                .setDrag(drag);
    }
}
