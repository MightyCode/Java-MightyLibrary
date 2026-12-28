package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.Animation;
import io.github.mightycode.mightylib.resources.animation.AnimationStateMachine;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.animation.IAnimationListener;
import io.github.mightycode.mightylib.resources.animation.internal.FramePlacement;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.joml.Vector4i;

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
 * world, unless told otherwise. Without renderer ({@link #AnimationComponent(Animator)}: an engine without window, a
 * server), everything but the drawing works the same: frames, events, ends, points, boxes and mirror. Main thread.
 */
public final class AnimationComponent extends EntityComponent {
    // Null without drawing
    private final Animation2DRenderer renderer;
    // The animator played without renderer (null with one: the renderer's)
    private final Animator ownAnimator;
    // Without renderer: the frames mirrored left to right (with one: its horizontal flip)
    private boolean flipX;
    // The same top to bottom
    private boolean flipY;
    // Without renderer: drawn or not (with one: its visibility)
    private boolean visible = true;
    private final Vector4i frameBox = new Vector4i();
    private final Vector2f place = new Vector2f();
    private final Vector2f drawn = new Vector2f();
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
        ownAnimator = null;
    }

    /**
     * Plays the animator without drawing it (no GL needed: an engine without window); the points and boxes are read at
     * the pixels per unit of the texture of the set, else of the project (EngineConfig.setPixelsPerUnit), scale 1.
     */
    public AnimationComponent(Animator animator) {
        renderer = null;
        ownAnimator = Objects.requireNonNull(animator, "animator");
    }

    /**
     * Plays this animator, drawn when the engine has windows (a renderer of the textures made for it, owned by the
     * component) and without drawing in an engine without window: the same code of a game runs in both.
     *
     * @throws IllegalStateException without a current engine, or in an engine with windows out of a view that has a 2D
     *                               camera (the code of a launched scene has one)
     */
    public static AnimationComponent of(Animator animator) {
        Objects.requireNonNull(animator, "animator");
        // Without engine the choice can't be made: a mistake of the caller, not a component silently without drawing
        if (Engine.current().isHeadless())
            return new AnimationComponent(animator);

        IView view = Views.current();
        try {
            view.camera2D();
        } catch (IllegalStateException e) {
            throw new IllegalStateException("animation: an animated entity needs the 2D camera of a view: make it in "
                    + "the code of a launched scene, not out of it (" + e.getMessage() + ")", e);
        }
        Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
        renderer.init(animator);
        return new AnimationComponent(renderer);
    }

    /** The renderer drawn; null for a component without drawing ({@link #AnimationComponent(Animator)}). */
    public Animation2DRenderer renderer() {
        return renderer;
    }

    /** The animator played (the renderer's when there is one; null until the game inits it): the clip, its speed. */
    public Animator animator() {
        return renderer != null ? renderer.getAnimator() : ownAnimator;
    }

    /** Mirrors the frames left to right, or back: the drawing (the renderer's horizontal flip), the points and boxes. */
    public AnimationComponent setFlipX(boolean flipX) {
        this.flipX = flipX;
        if (renderer != null)
            renderer.setHorizontalFlip(flipX);
        return this;
    }

    /** The frames are mirrored left to right (with a renderer: its horizontal flip). */
    public boolean isFlipX() {
        return renderer != null ? renderer.isHorizontalFlip() : flipX;
    }

    /** Mirrors the frames top to bottom, or back, as {@link #setFlipX} does left to right. */
    public AnimationComponent setFlipY(boolean flipY) {
        this.flipY = flipY;
        if (renderer != null)
            renderer.setVerticalFlip(flipY);
        return this;
    }

    /** The frames are mirrored top to bottom (with a renderer: its vertical flip). */
    public boolean isFlipY() {
        return renderer != null ? renderer.isVerticalFlip() : flipY;
    }

    /**
     * Draws the animation or not (the renderer's visibility); the clip keeps playing, its points and boxes stay readable.
     * Without renderer, only remembered ({@link #isVisible}).
     */
    public AnimationComponent setVisible(boolean visible) {
        this.visible = visible;
        if (renderer != null)
            renderer.setVisible(visible);
        return this;
    }

    /** Drawn or not (with a renderer: its visibility); true by default. */
    public boolean isVisible() {
        return renderer != null ? renderer.isVisible() : visible;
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
        animator().show(clip, frame);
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
        return point(animator().getCurrentAnimation().clipPlayed().pointIndex(name), out);
    }

    /** {@link #point(String, Vector2f)} by the index of the point in the clip played. */
    public boolean point(int index, Vector2f out) {
        if (renderer != null) {
            placeOnce();
            if (!renderer.point(index, out))
                return false;
            out.add(tickGapX(), tickGapY());
            return true;
        }
        Entity entity = entity();
        Animation animation = animator().getCurrentAnimation();
        return FramePlacement.PointOf(animation.currentFrameData(), index, entity.x() + offsetX, entity.y() + offsetY,
                1f, 1f, unit(animation), flipX, flipY, out);
    }

    /**
     * The box of this name of the current frame in units of the world (x, y of its top left corner, width, height), at
     * the place of the entity now ({@link Animation2DRenderer#box(String, Vector4f)}).
     * @return false (out unchanged) when the frame has not that box
     */
    public boolean box(String name, Vector4f out) {
        return box(animator().getCurrentAnimation().clipPlayed().boxIndex(name), out);
    }

    /** {@link #box(String, Vector4f)} by the index of the box in the clip played. */
    public boolean box(int index, Vector4f out) {
        if (renderer != null) {
            placeOnce();
            if (!renderer.box(index, out))
                return false;
            out.x += tickGapX();
            out.y += tickGapY();
            return true;
        }
        Entity entity = entity();
        Animation animation = animator().getCurrentAnimation();
        return FramePlacement.BoxOf(animation.currentFrameData(), index, entity.x() + offsetX, entity.y() + offsetY,
                1f, 1f, unit(animation), flipX, flipY, frameBox, out);
    }

    // Units of the world per pixel of the frames without renderer: by the pixels per unit of the texture of the set,
    // else of the project (the renderer reads its camera, which the engine gives those of the project)
    private static float unit(Animation animation) {
        float pixelsPerUnit = animation.texturePixelsPerUnit();
        if (pixelsPerUnit > 0f)
            return 1f / pixelsPerUnit;
        Engine engine = Engine.currentOrNull();
        return engine != null ? 1f / engine.config().getPixelsPerUnit() : 1f;
    }

    @Override
    protected void update(float seconds) {
        Animator animator = animator();
        if (animator != null && animator.getListener() != relay) {
            // The animator was given (or its listener set) by the game since: the relay goes first
            gameListener = animator.getListener();
            animator.setListener(relay);
        }
        if (stateMachine != null)
            stateMachine.update();
        if (renderer != null) {
            renderer.update(seconds);
        } else {
            ownAnimator.update(seconds);
            ownAnimator.lateUpdate();
        }
    }

    // The points and boxes of the current frame, at the place of the entity (EntityWorld.debugDraw); nothing without
    // renderer
    void debugDraw(DebugDraw2D draw) {
        if (renderer == null)
            return;
        placeDrawnRenderer();
        renderer.debugDraw(draw);
    }

    // Nothing without renderer
    @Override
    protected void draw() {
        if (renderer == null)
            return;
        placeDrawnRenderer();
        SpriteComponent.OrderRenderer(renderer, entity());
        renderer.display();
    }

    // The renderer stays where it is drawn for the points and boxes: placed there first when it never was
    private void placeOnce() {
        if (Float.isNaN(placedX))
            placeDrawnRenderer();
    }

    // The place of the tick (the rules: points and boxes) minus the place of the renderer
    private float tickGapX() {
        return entity().x() + offsetX - placedX;
    }

    private float tickGapY() {
        return entity().y() + offsetY - placedY;
    }

    // At the drawn corner of the entity plus the offset, rounded to the pixel of its camera (SpriteComponent)
    private void placeDrawnRenderer() {
        SpriteComponent.DrawnPlace(renderer, entity(), offsetX, offsetY, drawn);
        placeRenderer(drawn.x, drawn.y);
    }

    // Moved only when it changed
    private void placeRenderer(float x, float y) {
        if (x != placedX || y != placedY) {
            placedX = x;
            placedY = y;
            renderer.setPosition(place.set(x, y));
        }
    }

    @Override
    protected void onRemoved() {
        Animator animator = animator();
        if (animator != null && animator.getListener() == relay)
            animator.setListener(gameListener);
        if (ownsRenderer && renderer != null)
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
