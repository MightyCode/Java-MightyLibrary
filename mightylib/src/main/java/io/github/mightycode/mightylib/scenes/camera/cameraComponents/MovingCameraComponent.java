package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import org.joml.Vector2f;

/**
 * Moves a 2D camera with four actions (left, right, up, down), faster while the quick action is held. Its speeds are
 * tweakable values of a group {@code camera} ({@code camera.move_speed}, {@code camera.quick_speed}, command
 * {@code tweak}), whose defaults are the speeds given by the game; {@link #unload()} closes the group.
 */
public final class MovingCameraComponent implements IUpdatable {
    /**
     * The actions of a MovingCameraComponent: the four directions and the quick speed.
     */
    public static final class Inputs {
        public InputAction MoveLeft, MoveRight, MoveUp, MoveDown, QuickSpeed;

        public Inputs setMoveLeft(InputAction moveLeft) {
            MoveLeft = moveLeft;
            return this;
        }

        public Inputs setMoveRight(InputAction moveRight) {
            MoveRight = moveRight;
            return this;
        }

        public Inputs setMoveUp(InputAction moveUp) {
            MoveUp = moveUp;
            return this;
        }

        public Inputs setMoveDown(InputAction moveDown) {
            MoveDown = moveDown;
            return this;
        }

        public Inputs setQuickSpeed(InputAction quickSpeed) {
            QuickSpeed = quickSpeed;
            return this;
        }
    }

    public static final float MOVE_SPEED = 600;
    public static final float QUICK_SPEED = MOVE_SPEED * 2f;

    private final TweakGroup tweaks;
    private final FloatTweak moveSpeed;
    private final FloatTweak quickSpeed;

    private IInputManager inputManager;
    private Camera2D controlledCamera;

    private Inputs inputs;

    private final Vector2f direction = new Vector2f();

    /** Speeds in pixels of the screen per second, at the normal pace and while the quick action is held. */
    public MovingCameraComponent(float moveSpeed, float quickSpeed){
        tweaks = Tweaks.group("camera");
        this.moveSpeed = tweaks.floatValue("move_speed", moveSpeed)
                .describe("Speed of the camera, pixels of the screen per second");
        this.quickSpeed = tweaks.floatValue("quick_speed", quickSpeed)
                .describe("Speed of the camera while the quick action is held, pixels of the screen per second");
    }

    public MovingCameraComponent(){
        this(MOVE_SPEED, QUICK_SPEED);
    }

    public void init(IInputManager inputManager, Camera2D controlledCamera){
        this.inputManager = inputManager;
        this.controlledCamera = controlledCamera;
    }

    public void initActionIds(Inputs inputs){
        this.inputs = inputs;
    }

    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    @Override
    public void update(){
        update(GameTime.DeltaTime());
    }

    /** Moves the camera from the actions over this time, in seconds. */
    public void update(float seconds){
        float speed = inputManager.getState(inputs.QuickSpeed) ? quickSpeed.get() : moveSpeed.get();

        // Progressive with a stick, 1 with a key
        direction.set(
                inputManager.getValue(inputs.MoveRight) - inputManager.getValue(inputs.MoveLeft),
                inputManager.getValue(inputs.MoveDown) - inputManager.getValue(inputs.MoveUp));
        ClampLength(direction);
        direction.mul(speed * seconds);

        if (direction.x != 0)
            controlledCamera.moveXinZoom(direction.x);

        if (direction.y != 0)
            controlledCamera.moveYinZoom(direction.y);
    }

    // A diagonal is not faster than a straight move : length limited to 1
    static Vector2f ClampLength(Vector2f direction) {
        float length = direction.length();
        if (length > 1)
            direction.div(length);

        return direction;
    }

    public float getMoveSpeed() {
        return moveSpeed.get();
    }

    /** The default of the tweakable value {@code camera.move_speed}: a value tweaked by the command wins until reset. */
    public void setMoveSpeed(float moveSpeed) {
        this.moveSpeed.setDefault(moveSpeed);
    }

    public float getQuickSpeed() {
        return quickSpeed.get();
    }

    /** The default of the tweakable value {@code camera.quick_speed}: a value tweaked by the command wins until reset. */
    public void setQuickSpeed(float quickSpeed) {
        this.quickSpeed.setDefault(quickSpeed);
    }

    /** The tweakable speeds of the component. */
    public TweakGroup tweaks() {
        return tweaks;
    }

    @Override
    public void postUpdate() {}

    /** Closes the group of its tweakable values (listed by the command {@code tweak} until then). */
    @Override
    public void unload() {
        tweaks.close();
    }
}
