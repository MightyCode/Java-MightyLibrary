package io.github.mightycode.mightylib.physics.tweenings;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.utils.Timer;
import io.github.mightycode.mightylib.physics.tweenings.internal.*;
import org.apiguardian.api.API;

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

    private final Timer timer;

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

        timer = new Timer();

        additionalValue1 = null;
        additionalValue2 = null;
    }


    // Advances the time by these seconds; a subclass calls it at the start of update(seconds), then reads value() (or
    // isInverseThisFrame())
    protected final void updateBase(float seconds){
        this.timer.update(seconds);

        if (this.timer.isFinished()){
            if (this.option == ETweeningOption.DirectMirrored) {
                if (!this.mirrored){
                    this.mirrored = true;
                    this.timer.resetStart();
                }
            } else if (this.option == ETweeningOption.DirectReversed) {
                if (!this.reversed){
                    this.reversed = true;
                    this.timer.resetStart();
                }
            } else if (this.option == ETweeningOption.Loop){
                float plus = this.timer.getElapsedTime() - this.timer.getAimedTime();
                this.timer.resetStart();
                this.timer.forceTime(plus);
            } else if (this.option == ETweeningOption.LoopReversed){
                float plus = this.timer.getElapsedTime() - this.timer.getAimedTime();
                this.reversed = !this.reversed;
                this.timer.resetStart();
                this.timer.forceTime(plus);
            } else if(this.option == ETweeningOption.LoopMirrored) {
                float plus = this.timer.getElapsedTime() - this.timer.getAimedTime();
                this.mirrored = !this.mirrored;
                this.timer.resetStart();
                this.timer.forceTime(plus);
            }
        }

        timeValueForFrame = this.timer.getElapsedTime();

        if (this.reversed){
            timeValueForFrame = this.timer.getAimedTime() - timeValueForFrame;
        }

        inverseThisFrame = this.mirrored;
    }

    protected final float aimedTime(){
        return timer.getAimedTime();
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
        this.timer.start(time);
    }

    protected final float evaluate(float beginningValue, float valuesRange){
        return Tweening.Evaluate(this.type, this.behaviour, timeValueForFrame, beginningValue, valuesRange, this.timer.getAimedTime(),
                additionalValue1, additionalValue2);
    }


    public final Tweening<T> setTweeningOption(ETweeningOption tweeningOption){
        this.option = tweeningOption;

        // The time never goes past the duration, so the last frame stays on the end value
        this.timer.setElapsedTimeCapped(true);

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


    public final Tweening<T> initRandomTweening(){
        this.timer.forceRandomTime();

        if (this.option == ETweeningOption.DirectMirrored
                || this.option == ETweeningOption.LoopMirrored){
            if (Math.random() >= 0.5){
                this.mirrored = true;
            }
        } else if (this.option == ETweeningOption.DirectReversed
                || this.option == ETweeningOption.LoopReversed){
            if (Math.random() >= 0.5){
                this.reversed = true;
            }
        }

        return this;
    }

    // Always false if infinite loop
    public final boolean finished(){
        if (this.option == ETweeningOption.Direct){
            return this.timer.isFinished();
        } else if (this.option == ETweeningOption.DirectReversed){
            return this.timer.isFinished() && this.reversed;
        }  else if (this.option == ETweeningOption.DirectMirrored){
            return this.timer.isFinished() && this.mirrored;
        }

        return false;
    }

    public final float addArg1(){
        return this.additionalValue1;
    }

    public final float addArg2(){
        return this.additionalValue2;
    }
}
