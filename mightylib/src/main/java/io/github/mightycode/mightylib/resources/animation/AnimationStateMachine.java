package io.github.mightycode.mightylib.resources.animation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Chooses the clip an {@link Animator} plays from named states and the transitions between them, conditions written
 * in code: no GL, no entity. Each state plays a clip of the animator (from its start when entered, from its end for a
 * negative speed), with a speed or a duration if given, and hooks run when it is entered or left. At each
 * {@link #update} the transitions from any state ({@link #any}) are tried by priority, then those of the current state
 * in the order they were added: the first whose condition holds changes the state, one change per update at most.
 * {@link #whenFinished()} is the condition of the end of the clip. {@link #force} enters a state at once. No
 * allocation per update. One thread, the one of the animator.
 * <pre>{@code
 * AnimationStateMachine machine = new AnimationStateMachine(animator);
 * machine.state("idle").to("run", () -> moving);
 * machine.state("run").to("idle", () -> !moving);
 * machine.state("attack").playFor(0.4f).to("idle", machine.whenFinished());
 * machine.any("attack", () -> attackPressed, 10);
 * machine.start("idle");
 * }</pre>
 */
public final class AnimationStateMachine {
    private final Animator animator;
    private final Map<String, State> states = new LinkedHashMap<>();
    // From any state, by priority (highest first), then in the order they were added
    private final List<Transition> anyTransitions = new ArrayList<>();
    private final BooleanSupplier finished;

    private State current;
    // A state or a transition was added since the targets were found
    private boolean resolved;

    /** Plays the clips of the states on this animator (their names are names of animations of the animator). */
    public AnimationStateMachine(Animator animator) {
        this.animator = Objects.requireNonNull(animator, "animator");
        this.finished = animator::isCurrentAnimationFinished;
    }

    public Animator animator() {
        return animator;
    }

    /** A state that plays the animation of its own name. */
    public State state(String name) {
        return state(name, name);
    }

    /**
     * A state that plays this animation of the animator; the state of this name if it exists (its clip unchanged).
     */
    public State state(String name, String clip) {
        State state = states.get(name);
        if (state == null) {
            state = new State(Objects.requireNonNull(name, "name"), Objects.requireNonNull(clip, "clip"));
            states.put(name, state);
            resolved = false;
        }

        return state;
    }

    /** The state of this name, null if none. */
    public State getState(String name) {
        return states.get(name);
    }

    /**
     * A transition from any state to this one, tried before the transitions of the current state; the highest
     * priority first, then the order they were added. Never taken while the target is the current state.
     */
    public AnimationStateMachine any(String target, BooleanSupplier condition, int priority) {
        Transition transition = new Transition(Objects.requireNonNull(target, "target"),
                Objects.requireNonNull(condition, "condition"), priority);
        int at = 0;
        while (at < anyTransitions.size() && anyTransitions.get(at).priority >= priority)
            ++at;
        anyTransitions.add(at, transition);
        resolved = false;
        return this;
    }

    /** The condition that holds once the clip of the current state is over (a clip that does not loop). */
    public BooleanSupplier whenFinished() {
        return finished;
    }

    /**
     * Enters this state: its clip from its start.
     * @throws IllegalArgumentException for an unknown state, or a transition to an unknown state
     */
    public void start(String state) {
        resolve();
        enter(require(state));
    }

    /**
     * Tries the transitions (any first, then those of the current state) and takes the first one whose condition
     * holds: the current state is left, the target entered. One change at most. Nothing before {@link #start}.
     * @throws IllegalArgumentException for a transition to an unknown state
     * @return true if the state changed
     */
    public boolean update() {
        if (current == null)
            return false;

        resolve();
        for (int i = 0; i < anyTransitions.size(); ++i) {
            Transition transition = anyTransitions.get(i);
            if (transition.targetState != current && transition.condition.getAsBoolean()) {
                change(transition.targetState);
                return true;
            }
        }
        List<Transition> transitions = current.transitions;
        for (int i = 0; i < transitions.size(); ++i) {
            Transition transition = transitions.get(i);
            if (transition.condition.getAsBoolean()) {
                change(transition.targetState);
                return true;
            }
        }

        return false;
    }

    /**
     * Enters this state now, whatever the transitions: the current one is left (even if it is the same, played again
     * from its start).
     * @throws IllegalArgumentException for an unknown state
     */
    public void force(String state) {
        resolve();
        State target = require(state);
        if (current == null)
            enter(target);
        else
            change(target);
    }

    /** The name of the current state, null before {@link #start}. */
    public String current() {
        return current == null ? null : current.name;
    }

    /** The current state, null before {@link #start}. */
    public State currentState() {
        return current;
    }

    /** The names of the states, in the order they were added (a copy). */
    public List<String> stateNames() {
        return new ArrayList<>(states.keySet());
    }

    private void change(State target) {
        State left = current;
        if (left.onExit != null)
            left.onExit.run();
        enter(target);
    }

    private void enter(State state) {
        current = state;
        if (state.duration > 0) {
            animator.playFor(state.clip, state.duration);
        } else {
            animator.play(state.clip, true);
            Animation animation = animator.getCurrentAnimation();
            if (animation != null)
                animation.setTimeScale(1f);
        }
        Animation animation = animator.getCurrentAnimation();
        // Never the speed another state left on the same clip; backwards from the end of the clip
        if (animation != null) {
            animation.setAnimationSpeed(state.speed);
            if (state.speed < 0)
                animation.startAtEnd();
        }
        if (state.onEnter != null)
            state.onEnter.run();
    }

    private State require(String name) {
        State state = states.get(name);
        if (state == null)
            throw new IllegalArgumentException("No state " + name + " (states: " + states.keySet() + ")");

        return state;
    }

    // The states of the targets, found once after each change of the states or transitions
    private void resolve() {
        if (resolved)
            return;

        for (Transition transition : anyTransitions)
            transition.targetState = require(transition.target);
        for (State state : states.values()) {
            for (Transition transition : state.transitions)
                transition.targetState = require(transition.target);
        }
        resolved = true;
    }

    private static final class Transition {
        private final String target;
        private final BooleanSupplier condition;
        private final int priority;
        private State targetState;

        private Transition(String target, BooleanSupplier condition, int priority) {
            this.target = target;
            this.condition = condition;
            this.priority = priority;
        }
    }

    /** A state of the machine: its clip, how it is played, its hooks and its transitions. Built by the machine. */
    public final class State {
        private final String name;
        private final String clip;
        private final List<Transition> transitions = new ArrayList<>();
        private float speed = 1f;
        private float duration;
        private Runnable onEnter;
        private Runnable onExit;

        private State(String name, String clip) {
            this.name = name;
            this.clip = clip;
        }

        public String name() {
            return name;
        }

        /** The name of the animation of the animator it plays. */
        public String clip() {
            return clip;
        }

        /** A transition to this state when the condition holds, tried after those added before. */
        public State to(String target, BooleanSupplier condition) {
            transitions.add(new Transition(Objects.requireNonNull(target, "target"),
                    Objects.requireNonNull(condition, "condition"), 0));
            resolved = false;
            return this;
        }

        /** A transition to this state once its clip is over ({@link #whenFinished()}). */
        public State toWhenFinished(String target) {
            return to(target, finished);
        }

        /**
         * The speed of its animation when entered (Animation.setAnimationSpeed); 1 by default, set again at each entry
         * whatever another state of the same clip left (the game may change it after the entry, in {@link #onEnter}
         * or at each tick). Negative: backwards from the end of the clip (its last frame entered), to its start.
         * @throws IllegalArgumentException if not a number or infinite
         */
        public State speed(float speed) {
            Animation.CheckSpeed(speed, "The speed of a state");

            this.speed = speed;
            return this;
        }

        /**
         * Its clip lasts this time when entered (Animation.playFor); 0 (default): its own durations.
         * @throws IllegalArgumentException if negative or not a number
         */
        public State playFor(float seconds) {
            if (!(seconds >= 0) || Float.isInfinite(seconds))
                throw new IllegalArgumentException("A state plays for 0 s (its own durations) or more, got " + seconds);

            this.duration = seconds;
            return this;
        }

        /** Run when the state is entered, after its clip started. */
        public State onEnter(Runnable onEnter) {
            this.onEnter = onEnter;
            return this;
        }

        /** Run when the state is left, before the next one is entered. */
        public State onExit(Runnable onExit) {
            this.onExit = onExit;
            return this;
        }

        /** The number of its transitions (any excluded). */
        public int transitionCount() {
            return transitions.size();
        }
    }
}
