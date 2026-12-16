package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.renderer._3D.shape.CubeRenderer;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3DCreationInfo;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.DebugInfoCamera3D;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FreeCamera3DComponent;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.AxisId;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_F7;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_TAB;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

public class Game3D2D extends Scene {
    private FreeCamera3DComponent cameraComponent;
    private DemoHelp demoHelp;

    private final static Camera3DCreationInfo SCENE_CCI = new Camera3DCreationInfo(35.5f, new Vector3f(0, 4, 0));

    //// 2D World ////
    private RectangleRenderer background;
    private Animation2DRenderer slimeRenderer;
    private FrameBuffer game2DRender;

    // 3D World ////

    private RectangleRenderer debugView;
    private CubeRenderer gameRenderer;

    public Game3D2D(){
        super(SCENE_CCI);
    }

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{
                "anim"
        };
    }

    @Override
    public void launch(String[] args){
        /// SCENE INFORMATION ///

        // The view is linear, the 2D game drawn in its framebuffer stays in gamma (level of the renderer)
        setColorSpace(ERenderColorSpace.LINEAR);

        context().getMouseManager().setCursor(false);
        cameraComponent = new FreeCamera3DComponent(context().getInputManager(), camera3D(), AxisId.freeCamera3DInputs());
        addUpdatable(cameraComponent);

        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                demoHelp.camera3DKeys(),
                "The arrows (or " + demoHelp.key(GLFW_KEY_W) + " " + demoHelp.key(GLFW_KEY_A) + " "
                        + demoHelp.key(GLFW_KEY_S) + " " + demoHelp.key(GLFW_KEY_D)
                        + ") move the slime of the 2D game drawn on the cube",
                demoHelp.key(GLFW_KEY_TAB) + " locks the view and shows the cursor",
                demoHelp.key(GLFW_KEY_F7) + " switches the lighting between linear and gamma");
        setClearColor(52, 189, 235, 1f);

        camera3D().setSpeed(new Vector3f(10));
        // Initial view: toward the cube that shows the 2D game
        camera3D().lookAt(new Vector3f(-40, 0, 0));

        Camera2D insideCamera = new Camera2D(context().getWindow().getInfo(), new Vector2f(0, 0), true);

        /// RENDERERS ///
        game2DRender = new FrameBuffer(
                new BasicBindableObject().setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS),
                context().getWindow().getInfo().getVirtualSizeRef().x,
                context().getWindow().getInfo().getVirtualSizeRef().y);

        background = new RectangleRenderer("texture2D");
        background.setReferenceCamera(insideCamera);
        background.setMainTextureChannel("error");
        background.setSizePix(context().getWindow().getInfo().getVirtualSizeRef().x,
                context().getWindow().getInfo().getVirtualSizeRef().y);
        background.setPosition(new Vector2f(0, 0));
        background.setColorSpace(ERenderColorSpace.GAMMA);

        slimeRenderer = new Animation2DRenderer("texture2D");
        slimeRenderer.setReferenceCamera(insideCamera);
        slimeRenderer.setMainTextureChannel("slime");
        Animator animator = new Animator(resources().getResource(AnimationSetData.class, "slime"));
        slimeRenderer.init(animator);
        slimeRenderer.setShiftRotation(EDirection.None);

        float scale = 720.f / 30.f / 2;
        slimeRenderer.setScale(new Vector2f(scale));
        slimeRenderer.setPosition(new Vector2f(400, context().getWindow().getInfo().getSizeCopy().y));
        slimeRenderer.setVerticalFlip(false);
        slimeRenderer.setColorSpace(ERenderColorSpace.GAMMA);
        slimeRenderer.update();

        debugView = new RectangleRenderer("texture2D");
        debugView.setMainTextureChannel(game2DRender);

        Vector2i windowSize = context().getWindow().getInfo().getVirtualSizeRef();

        debugView.setSizePix(context().getWindow().getInfo().getVirtualSizeRef().x * 0.2f,
                context().getWindow().getInfo().getVirtualSizeRef().y * 0.2f);

        debugView.setPosition(new Vector2f(0, windowSize.y - debugView.scale().y));

        gameRenderer = new CubeRenderer("texture3D");
        gameRenderer.setMainTextureChannel(
                game2DRender
                );

        gameRenderer.setPosition(new Vector3f(-40f, 0.0f, 0f));
        gameRenderer.setScale(new Vector3f(10));

        gameRenderer.setTexturePosition();

        addUpdatableAndDisplayable(
                new DebugInfoCamera3D().init(camera3D(), new Vector2f(5, 5))
                        .addInfo(DebugInfoCamera3D.POSITION)
                        .addInfo(DebugInfoCamera3D.LOOK)
                        .addInfo(DebugInfoCamera3D.SPEED)
        );
    }


    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());

        IInputManager inputManager = context().getInputManager();

        float speed2D = 200;

        if (inputManager.getState(ActionId.MOVE_UP_2D)) {
            float before = slimeRenderer.position().y;
            slimeRenderer.setPosition(new Vector2f(
                    slimeRenderer.position().x,
                    slimeRenderer.position().y - speed2D * GameTime.DeltaTime()));
            if (Logger.isEnabled(ELogLevel.DEBUG, DemoPlugin.CATEGORY))
                Logger.Debug(DemoPlugin.CATEGORY, "Game3D2D: slime y " + before + " -> " + slimeRenderer.position().y);
        }

        if (inputManager.getState(ActionId.MOVE_DOWN_2D))
            slimeRenderer.setPosition(new Vector2f(
                    slimeRenderer.position().x,
                    slimeRenderer.position().y + speed2D * GameTime.DeltaTime()));

        if (inputManager.getState(ActionId.MOVE_LEFT_2D))
            slimeRenderer.setPosition(new Vector2f(
                    slimeRenderer.position().x - speed2D * GameTime.DeltaTime(),
                    slimeRenderer.position().y));

        if (inputManager.getState(ActionId.MOVE_RIGHT_2D))
            slimeRenderer.setPosition(new Vector2f(
                    slimeRenderer.position().x + speed2D * GameTime.DeltaTime(),
                    slimeRenderer.position().y));


        if(inputManager.inputPressed(ActionId.TAB)) {
            cameraComponent.toggleLookLocked();
            context().getMouseManager().invertCursorState();
        }

        slimeRenderer.update();

        camera3D().updateView();
    }


    @Override
    public void display() {
        game2DRender.bindFrameBuffer();
        clear();
        context().getWindow().setVirtualViewport();

        background.display();
        slimeRenderer.display();

        game2DRender.unbindFrameBuffer();
        super.setVirtualScene();
        clear();

        // Better to draw the world here
        gameRenderer.display();

        // Better to draw the hud here and be not affected by the postProcessing shader

        debugView.display();

        super.display();
        demoHelp.display();

        super.setAndDisplayRealScene();
    }

    @Override
    public void unload(){
        super.unload();
        gameRenderer.unload();
        game2DRender.unload();
        background.unload();
        slimeRenderer.unload();
        debugView.unload();
    }
}