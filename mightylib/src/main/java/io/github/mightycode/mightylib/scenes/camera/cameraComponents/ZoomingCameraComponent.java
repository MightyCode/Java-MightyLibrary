package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector2i;

/**
 * Zooms a 2D camera with the mouse wheel, around the mouse; while an action is held, the wheel zooms the horizontal
 * axis only.
 */
public final class ZoomingCameraComponent implements IUpdatable {

    private IInputManager inputManager;
    private MouseManager mouseManager;

    private Camera2D controlledCamera;

    private Vector2i windowSize;

    private InputAction quickZoomActionId;

    public ZoomingCameraComponent(){
        // No quick zoom action until initActionId is called
        quickZoomActionId = null;
    }

    public void init(IInputManager inputManager, MouseManager mouseManager, Camera2D controlledCamera,
                     Vector2i windowSize){
        this.inputManager = inputManager;
        this.mouseManager = mouseManager;
        this.controlledCamera = controlledCamera;
        this.windowSize = windowSize;
    }

    public void initActionId(InputAction quickZoomActionId){
        this.quickZoomActionId = quickZoomActionId;
    }

    public void zoom(Vector2f factor){
        controlledCamera.setZoomLevel(new Vector2f(controlledCamera.getZoomLevel()).mul(factor));
    }

    @Override
    public void update(){
        if (mouseManager.getMouseScroll().y != 0) {
            controlledCamera.setZoomReference(
                    new Vector2f(
                            mouseManager.posX() / windowSize.x,
                            mouseManager.posY() / windowSize.y
                    ));

            if (inputManager.getState(quickZoomActionId))
                zoom(new Vector2f(1 + mouseManager.getMouseScroll().y * 0.1f, 1));
            else
                zoom(new Vector2f(1 + mouseManager.getMouseScroll().y * 0.1f));
        }
    }

    @Override
    public void postUpdate() {}

    @Override
    public void unload() {}
}
