package io.github.mightycode.mightylib.physics.tweenings;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.tweenings.internal.*;
import io.github.mightycode.mightylib.utils.internal.Durations;
import org.apiguardian.api.API;

import java.util.Random;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A value going from a start to an end over a duration, along a curve (type, behavior) and an option (direct,
 * mirrored, reversed, loop). A subclass for a type of value has the hooks update(seconds) (updateBase, then compute), value,
 * goalValue, initTwoValue and initRangeValue. Open to the projects, its contract may still change (EXPERIMENTAL).
 */
@API(status = EXPERIMENTAL)
public abstract class Tweening<T> {
    /**
     *
     * @param type Type of extrapolation
     * @param behaviour Behavior of curves we want
     * @param t Current Time
     * @param b Beginning value
     * @param c Change in value - range
     * @param d Duration of extrapolation
     * @return the extrapolate value
     */
    public static float Evaluate(ETweeningType type, ETweeningBehaviour behaviour,
                                 float t, float b, float c, float d) {
        return Tweening.Evaluate(type, behaviour, t, b, c, d, null, null);
    }

    /**
     *
     * @param type Type of extrapolation
     * @param behaviour Behavior of curves we want
     * @param t Current Time
     * @param b Beginning value
     * @param c Change in value - range
     * @param d Duration of extrapolation
     * @param additionalValue1 like constant values
     * @param additionalValue2 like constant values
     * @return the extrapolate value
     */
    public static float Evaluate(ETweeningType type, ETweeningBehaviour behaviour,
                                 float t, float b, float c, float d,
                                 Float additionalValue1, Float additionalValue2){
        switch(type){
            case Linear:
                return Linear.Evaluate(behaviour, t, b, c, d);
            case Quadratic:
                return Quadratic.Evaluate(behaviour, t, b, c, d);
            case Cubic:
                return Cubic.Evaluate(behaviour, t, b, c, d);
            case Quartic:
                return Quartic.Evaluate(behaviour, t, b, c, d);
            case Quintic:
                return Quintic.Evaluate(behaviour, t, b, c, d);
            case Sinusoidal:
                return Sinusoidal.Evaluate(behaviour, t, b, c, d);
            case Exponential:
                return Exponential.Evaluate(behaviour, t, b, c, d);
            case Circular:
                return Circular.Evaluate(behaviour, t, b, c, d);
            case Elastic:
                return Elastic.Evaluate(behaviour, t, b, c, d,
                        additionalValue1, additionalValue2);
            case Back:
                return Back.Evaluate(behaviour, t, b, c, d,
                        additionalValue1);
            case Bounce:
                return Bounce.Evaluate(behaviour, t, b, c, d);
            default:
                return 0.f;
        }
    }

    private ETweeningType type;
    private ETweeningBehaviour behaviour;
    private ETweeningOption option;

    // Seconds; the time elapsed is that of the current turn (there, or back)
    private float duration;
    private double elapsed;

    // Initialized, so that the time counts
    private boolean started;

    // The current turn reached its end, and no other one follows it for a direct option
    private boolean turnOver;

    private float overshoot;

    private boolean reversed = false;
    private boolean mirrored = false;

    private Float additionalValue1;
    private Float additionalValue2;

    private float timeValueForFrame;
    private boolean inverseThisFrame;

    // The tweening goes back this frame (mirrored option)
    protected final boolean isInverseThisFrame() {
        return inverseThisFrame;
    }

    public Tweening(){
        type = ETweeningType.Linear;
        behaviour = ETweeningBehaviour.In;
        option = ETweeningOption.Direct;

        additionalValue1 = null;
        additionalValue2 = null;
    }


    // Advances the time by these seconds; a subclass calls it at the start of update(seconds), then reads value() (or
    // isInverseThisFrame())
    protected final void updateBase(float seconds){
        overshoot = 0;

        if (finished()) {
            overshoot = seconds;
        } else if (started) {
            elapsed += seconds;
            // A loop goes on by what is really passed: ended early, its next turn would begin before 0
            if (isEndless() ? elapsed >= duration : Durations.IsOver(duration - elapsed))
                endTurn();
        }

        timeValueForFrame = (float) elapsed;

        if (this.reversed){
            timeValueForFrame = duration - timeValueForFrame;
        }

        inverseThisFrame = this.mirrored;
    }

    // The time of the current turn reached the duration: what goes past it moves the next turn, or is the overshoot
    private void endTurn() {
        double length = Math.max(duration, 0);
        // Over before, it moves again when its option was changed meanwhile
        turnOver = false;

        if (isEndless()) {
            // The turns passed at once: only their parity counts. Without duration, one turn per update
            double rest = length > 0 ? elapsed % length : 0;
            long turns = length > 0 ? Math.round((elapsed - rest) / length) : 1;
            elapsed = rest;
            if (turns % 2 != 0)
                turnAround();
            return;
        }

        double past = Math.max(0, elapsed - length);
        if (hasWayBackLeft()) {
            turnAround();
            elapsed = past;
            if (past < length)
                return;
            past -= length;
        }

        turnOver = true;
        elapsed = duration;
        overshoot = (float) past;
    }

    private boolean hasWayBackLeft() {
        return (option == ETweeningOption.DirectMirrored && !mirrored)
                || (option == ETweeningOption.DirectReversed && !reversed);
    }

    private void turnAround() {
        if (option == ETweeningOption.DirectMirrored || option == ETweeningOption.LoopMirrored)
            mirrored = !mirrored;
        else if (option == ETweeningOption.DirectReversed || option == ETweeningOption.LoopReversed)
            reversed = !reversed;
    }

    protected final float aimedTime(){
        return duration;
    }

    /** Moves by the duration of the last tick of the engine of the current thread ({@link GameTime#DeltaTime()}). */
    public final void update() {
        update(GameTime.DeltaTime());
    }

    /**
     * Hook: moves by this time, in seconds, and computes the value. Called by update(); an implementation calls
     * updateBase(seconds) first.
     */
    public abstract void update(float seconds);
    public abstract Tweening<T> initTwoValue(float time, T beginningValue, T endValue);

    public abstract Tweening<T> initRangeValue(float time, T beginningValue, T range);

    public abstract T value();
    public abstract T goalValue();

    protected final void startTimerAfterInit(float time){
        duration = time;
        elapsed = 0;
        started = true;
        turnOver = false;
        overshoot = 0;
        // Played before, it may have stopped on its way back
        mirrored = false;
        reversed = false;
    }

    protected final float evaluate(float beginningValue, float valuesRange){
        return Tweening.Evaluate(this.type, this.behaviour, timeValueForFrame, beginningValue, valuesRange, duration,
                additionalValue1, additionalValue2);
    }


    public final Tweening<T> setTweeningOption(ETweeningOption tweeningOption){
        this.option = tweeningOption;

        return this;
    }


    public final Tweening<T> setTweeningValues(ETweeningType type, ETweeningBehaviour behaviour){
        this.type = type;
        this.behaviour = behaviour;

        return this;
    }

    public final Tweening<T> setAdditionalArguments(Float arg1, Float arg2){
        this.additionalValue1 = arg1;
        this.additionalValue2 = arg2;

        return this;
    }


    /**
     * Starts at a time drawn at random, and in a direction drawn at random when the option has two. The generator is
     * {@code Engine.random().game()} when the value counts for the game, {@code effects()} when it is only seen.
     */
    public final Tweening<T> initRandomTweening(Random random){
        elapsed = random.nextDouble() * duration;

        if (this.option == ETweeningOption.DirectMirrored
                || this.option == ETweeningOption.LoopMirrored){
            if (random.nextBoolean()){
                this.mirrored = true;
            }
        } else if (this.option == ETweeningOption.DirectReversed
                || this.option == ETweeningOption.LoopReversed){
            if (random.nextBoolean()){
                this.reversed = true;
            }
        }

        return this;
    }

    /** Whether it reached its end, the way back included; always false for a loop ({@link #isEndless()}). */
    public final boolean finished(){
        return turnOver && !isEndless() && !hasWayBackLeft();
    }

    /** Whether its option is a loop: it never finishes. */
    public final boolean isEndless() {
        return option == ETweeningOption.Loop || option == ETweeningOption.LoopMirrored
                || option == ETweeningOption.LoopReversed;
    }

    /**
     * Seconds of the last update that passed after the end, 0 while it is not finished: the time to give to what
     * follows it.
     */
    public final float overshoot() {
        return overshoot;
    }

    public final float addArg1(){
        return this.additionalValue1;
    }

    public final float addArg2(){
        return this.additionalValue2;
    }
}
