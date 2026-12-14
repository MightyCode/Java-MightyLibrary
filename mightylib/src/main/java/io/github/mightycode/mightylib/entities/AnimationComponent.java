package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.IAnimationListener;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.Objects;

/**
 * Plays and draws an animation at its entity: its {@link Animator} advances by the time of each update of the entity
 * (before the hooks of the entity), and before each draw the renderer is placed at the top left corner of the entity
 * plus an offset (units; the origin of each frame is placed there, see {@link Animation2DRenderer}), its layer and sort
 * depth those of the entity. The events and ends of its animations go to the components of the entity then to the
 * entity ({@link EntityComponent#onAnimationEvent}, {@link Entity#onAnimationEvent}, an exception removes the entity),
 * then to the listener the game set on the animator, if any; as signals to the entity too with
 * {@link #setSignalEvents}. The end of a clip can remove the entity ({@link #setRemoveEntityWhenFinished}). A state
 * machine chooses its clip if given ({@link #setStateMachine}). The points and boxes of the frames are read in units of
 * the world ({@link #point}, {@link #box}). The component owns the renderer: it unloads it when the entity leaves its
 * world, unless told otherwise. Main thread.
 */
public final class AnimationComponent extends EntityComponent {
    private final Animation2DRenderer renderer;
    private final Vector2f place = new Vector2f();
    private float placedX = Float.NaN;
    private float placedY = Float.NaN;
    private float offsetX;
    private float offsetY;
    private boolean ownsRenderer = true;
    private boolean signalEvents;
    private boolean removeEntityWhenFinished;
    private AnimationStateMachine stateMachine;

    // Installed on the animator of the renderer; what the game had set there is told after the entity
    private final Relay relay = new Relay();
    private IAnimationListener gameListener;

    /** @param renderer the renderer of the animation, {@code init(animator)} called by the game */
    public AnimationComponent(Animation2DRenderer renderer) {
        this.renderer = Objects.requireNonNull(renderer, "renderer");
    }

    /** The renderer drawn. */
    public Animation2DRenderer renderer() {
        return renderer;
    }

    /** The animator of the renderer: the animation played, its speed. */
    public Animator animator() {
        return renderer.getAnimator();
    }

    /** Draws the animation at the top left corner of the entity plus this offset, units (0, 0 by default). */
    public AnimationComponent setOffset(float offsetX, float offsetY) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        return this;
    }

    /** False: the renderer is kept when the entity leaves its world (the game unloads it). True by default. */
    public AnimationComponent setOwnsRenderer(boolean ownsRenderer) {
        this.ownsRenderer = ownsRenderer;
        return this;
    }

    /**
     * True: each event is also sent as a signal to the entity itself (the name of the event, the index of the frame
     * as value, the entity as sender), delivered after the update of the world ({@link Entity#onSignal}). False by
     * default.
     */
    public AnimationComponent setSignalEvents(boolean signalEvents) {
        this.signalEvents = signalEvents;
        return this;
    }

    public boolean isSignalEvents() {
        return signalEvents;
    }

    /**
     * True: the end of a clip removes the entity from its world (deferred during a pass), after the hooks: a one-shot
     * effect. False by default.
     */
    public AnimationComponent setRemoveEntityWhenFinished(boolean removeEntityWhenFinished) {
        this.removeEntityWhenFinished = removeEntityWhenFinished;
        return this;
    }

    public boolean isRemoveEntityWhenFinished() {
        return removeEntityWhenFinished;
    }

    /**
     * Shows the clip of this name posed at a frame, without its events nor its end: a state restored without its
     * animation ({@link Animator#show}).
     * @param frame the index of the frame in the clip, -1 for its last one
     */
    public void show(String clip, int frame) {
        renderer.getAnimator().show(clip, frame);
    }

    /**
     * A machine that chooses the clip of the animator, updated at each update of the component before the animator
     * advances (started by the game); null (default): none.
     */
    public AnimationComponent setStateMachine(AnimationStateMachine stateMachine) {
        this.stateMachine = stateMachine;
        return this;
    }

    /** The machine of the clips, null if none. */
    public AnimationStateMachine stateMachine() {
        return stateMachine;
    }

    /**
     * The point of this name of the current frame in units of the world, at the place of the entity now
     * ({@link Animation2DRenderer#point(String, Vector2f)}).
     * @return false (out unchanged) when the frame has not that point
     */
    public boolean point(String name, Vector2f out) {
        placeRenderer();
        return renderer.point(name, out);
    }

    /** {@link #point(String, Vector2f)} by the index of the point in the clip played. */
    public boolean point(int index, Vector2f out) {
        placeRenderer();
        return renderer.point(index, out);
    }

    /**
     * The box of this name of the current frame in units of the world (x, y of its top left corner, width, height), at
     * the place of the entity now ({@link Animation2DRenderer#box(String, Vector4f)}).
     * @return false (out unchanged) when the frame has not that box
     */
    public boolean box(String name, Vector4f out) {
        placeRenderer();
        return renderer.box(name, out);
    }

    /** {@link #box(String, Vector4f)} by the index of the box in the clip played. */
    public boolean box(int index, Vector4f out) {
        placeRenderer();
        return renderer.box(index, out);
    }

    @Override
    protected void update(float seconds) {
        Animator animator = renderer.getAnimator();
        if (animator != null && animator.getListener() != relay) {
            // The animator was given (or its listener set) by the game since: the relay goes first
            gameListener = animator.getListener();
            animator.setListener(relay);
        }
        if (stateMachine != null)
            stateMachine.update();
        renderer.update(seconds);
    }

    // The points and boxes of the current frame, at the place of the entity (EntityWorld.debugDraw)
    void debugDraw(DebugDraw2D draw) {
        placeRenderer();
        renderer.debugDraw(draw);
    }

    @Override
    protected void draw() {
        placeRenderer();
        SpriteComponent.OrderRenderer(renderer, entity());
        renderer.display();
    }

    // At the top left corner of the entity plus the offset, moved only when it changed
    private void placeRenderer() {
        Entity entity = entity();
        float x = entity.x() + offsetX;
        float y = entity.y() + offsetY;
        if (x != placedX || y != placedY) {
            placedX = x;
            placedY = y;
            renderer.setPosition(place.set(x, y));
        }
    }

    @Override
    protected void onRemoved() {
        Animator animator = renderer.getAnimator();
        if (animator != null && animator.getListener() == relay)
            animator.setListener(gameListener);
        if (ownsRenderer)
            renderer.unload();
    }

    private final class Relay implements IAnimationListener {
        @Override
        public void onAnimationEvent(Animation animation, String event, int frame) {
            Entity entity = entity();
            EntityWorld world = entity.world();
            if (world != null)
                world.deliverAnimation(entity, AnimationComponent.this, event, frame);
            if (signalEvents && world != null)
                world.signals().send(entity, event, frame, entity);
            if (gameListener != null)
                gameListener.onAnimationEvent(animation, event, frame);
        }

        @Override
        public void onAnimationEnd(Animation animation) {
            Entity entity = entity();
            EntityWorld world = entity.world();
            if (world != null)
                world.deliverAnimation(entity, AnimationComponent.this, null, -1);
            if (gameListener != null)
                gameListener.onAnimationEnd(animation);
            if (removeEntityWhenFinished)
                entity.removeFromWorld();
        }
    }
}
