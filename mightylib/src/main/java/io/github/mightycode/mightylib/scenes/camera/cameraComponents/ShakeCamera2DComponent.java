package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.Random;

/**
 * Shakes a 2D camera: an offset of its view drawn at random at each tick, between minus and plus an amplitude that
 * goes down to 0 ({@link #shake(float, float, float)}), or as a {@link Shaking2D} gives it.
 * <p>
 * Alone, added to a scene ({@code Scene.addUpdatable}): in its postUpdate, it takes the offset of the last tick out of
 * the view and adds the new one, by the fixed duration of a tick at the pace of its clock ({@link #setClock}: the
 * game clock of its engine by default; paused or frozen, the shake holds). A {@link FollowCamera2DComponent} has its
 * own ({@link FollowCamera2DComponent#shake()}), which it adds to the view it sets: that one never moves the camera
 * itself. Allocates nothing per tick (a shake started makes its tweening).
 */
public final class ShakeCamera2DComponent implements IUpdatable {
    private final Camera2D camera;
    private final Random random;
    // Driven by a follow, which adds the offset to the view it sets
    private final boolean driven;
    private Shaking2D shaking;
    private final Vector2f offset = new Vector2f();
    // The offset in the view now (alone)
    private final Vector2f applied = new Vector2f();
    private final Vector2f center = new Vector2f();
    // Alone: the clock its postUpdate advances at the pace of, and the time that weighs its ticks
    // (GameTime.ticksMoved); null without engine (the fixed duration of a tick)
    private IClock clock;
    private GameTime clockTime;

    /** Shakes this camera, drawn from the stream {@code effects()} of the current engine ({@code Engine.random()}). */
    public ShakeCamera2DComponent(Camera2D camera) {
        this(camera, EngineRandom.Effects(), false);
    }

    /** Shakes this camera, drawn from this random (a seeded one replays the same offsets). */
    public ShakeCamera2DComponent(Camera2D camera, Random random) {
        this(camera, random, false);
    }

    ShakeCamera2DComponent(Camera2D camera, Random random, boolean driven) {
        this.camera = Objects.requireNonNull(camera, "camera");
        this.random = Objects.requireNonNull(random, "random");
        this.driven = driven;
        Engine engine = Engine.currentOrNull();
        clockTime = engine != null ? engine.time() : null;
        clock = clockTime != null ? clockTime.game() : null;
    }

    /**
     * Alone, the clock whose time its postUpdate advances the shake by: that of the world shaken (a child clock that
     * pauses with it), the real clock for a shake that goes on in a pause. The game clock of the engine of its
     * creation by default (given again to come back to it); never null. Main thread of the engine.
     */
    public ShakeCamera2DComponent setClock(IClock clock) {
        return setClock(clock, Engine.current().time());
    }

    // Package-private for the tests: the time whose ticks weigh those of the clock
    ShakeCamera2DComponent setClock(IClock clock, GameTime time) {
        this.clock = Objects.requireNonNull(clock, "clock");
        clockTime = Objects.requireNonNull(time, "time");
        return this;
    }

    /**
     * Shakes for this time, from these amplitudes (units of the world, each axis) down to 0, linearly; replaces the
     * shake running.
     */
    public ShakeCamera2DComponent shake(float seconds, float amplitudeX, float amplitudeY) {
        if (!(seconds > 0f))
            throw new IllegalArgumentException("A shake lasts more than 0 seconds, not " + seconds);
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(seconds, new Vector2f(Math.abs(amplitudeX), Math.abs(amplitudeY)), new Vector2f());
        return shake(new Shaking2D(decay, random));
    }

    /** Shakes as this shaking gives it (its own random kept); replaces the shake running; null stops it. */
    public ShakeCamera2DComponent shake(Shaking2D shaking) {
        this.shaking = shaking;
        if (shaking == null)
            offset.zero();
        return this;
    }

    /** True while a shake runs. */
    public boolean isShaking() {
        return shaking != null;
    }

    /** The offset of the view drawn by the last tick, units; zero without shake. Written into out and returned. */
    public Vector2f offset(Vector2f out) {
        return out.set(offset);
    }

    /**
     * Draws the offset of a tick of this duration, in seconds; forgets the shake once finished. 0 or less (a pause):
     * the offset stays, nothing is drawn.
     */
    public void advance(float seconds) {
        if (shaking == null || !(seconds > 0f))
            return;
        shaking.update(seconds);
        shaking.value(offset);
        if (shaking.isFinished()) {
            shaking = null;
            offset.zero();
        }
    }

    /** Does nothing: the view moves in {@link #postUpdate()}, after the update of the scene. */
    @Override
    public void update() {}

    /**
     * Alone: the offset of the last tick out of the view, the new one in, by the fixed duration of a tick times the
     * ticks of the game its clock moved ({@link GameTime#ticksMoved}: 0 in a pause or a freeze). Driven by a follow:
     * nothing.
     */
    @Override
    public void postUpdate() {
        if (!driven)
            shakeView(clockTime != null ? (float) (clockTime.fixedDeltaTime() * clockTime.ticksMoved(clock))
                                        : GameTime.FixedDeltaTime());
    }

    /**
     * Advances the shake by this time, in seconds, then takes the offset of the last tick out of the view and adds
     * the new one: a camera that something else moves meanwhile keeps that move.
     *
     * @throws IllegalStateException for the shake of a follow, which sets the view itself
     */
    public void shakeView(float seconds) {
        if (driven)
            throw new IllegalStateException("The shake of a follow is added to the view by the follow");
        advance(seconds);
        if (applied.x == offset.x && applied.y == offset.y)
            return;
        camera.getViewCenter(center);
        camera.setViewCenter(center.x - applied.x + offset.x, center.y - applied.y + offset.y);
        applied.set(offset);
    }

    @Override
    public void unload() {}
}
