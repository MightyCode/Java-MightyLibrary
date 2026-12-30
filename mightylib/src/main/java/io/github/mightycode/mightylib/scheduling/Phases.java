package io.github.mightycode.mightylib.scheduling;

import io.github.mightycode.mightylib.scheduling.internal.SchedulingAccess;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The phases of a game or of a thing in it (countdown, fight, result), one at a time, named by the values of an enum.
 * Each one has its own scheduler ({@link #scheduler()}), emptied when the phase is left: an action asked by a phase
 * never runs in another one.
 *
 * <pre>{@code
 * Phases<EDuel> phases = new Phases<>(EDuel.class);
 * phases.phase(EDuel.COUNTDOWN).onEnter(() -> phases.scheduler().after(3, () -> phases.go(EDuel.FIGHT)));
 * phases.phase(EDuel.FIGHT).onUpdate(this::fight);
 * phases.go(EDuel.COUNTDOWN);
 * }</pre>
 *
 * <p>Moved by {@link #update(float)}; those of a scene ({@code Scene.phases}) are moved by the engine, in the time of
 * the game: nothing of them is called in a pause, so that the key which ends the pause is read in
 * {@code Scene.update()}.
 *
 * <p>An exception of a callback goes up to the caller of {@link #update} or {@link #go}, and the change asked meanwhile
 * is forgotten.
 *
 * @param <E> the enum that names the phases
 */
public final class Phases<E extends Enum<E>> {
    static {
        SchedulingAccess.setPhases(new SchedulingAccess.IPhasesOfScene() {
            @Override
            public void tickStarted(Phases<?> phases) {
                phases.changesBeforeTick = phases.changes;
            }

            @Override
            public void move(Phases<?> phases, float seconds) {
                if (phases.changes == phases.changesBeforeTick)
                    phases.update(seconds);
            }

            @Override
            public void close(Phases<?> phases) {
                phases.cancel();
                phases.closed = true;
            }

            @Override
            public void open(Phases<?> phases) {
                phases.closed = false;
            }

            @Override
            public boolean go(Phases<?> phases, String name) {
                return phases.goTo(name);
            }

            @Override
            public List<String> names(Phases<?> phases) {
                List<String> names = new ArrayList<>();
                for (Enum<?> phase : phases.type.getEnumConstants())
                    names.add(phase.name());
                return names;
            }
        });
    }

    // Changes that follow one another without any update in between: beyond, two phases send each other back
    private static final int MAX_CHANGES = 100;

    private final Class<E> type;

    // By ordinal, made when they are first named
    private final Phase[] phases;

    private E current;
    private Phase currentPhase;
    private double elapsed;

    // The phase to go to once the callback going on returns
    private E asked;

    // A callback of the phases is going on
    private boolean busy;

    // Counts the entries and the cancellations: whether the phase changed, itself again included
    private long changes;

    // Those of a scene: the changes when its tick began, a phase entered since then moves at the next one
    private long changesBeforeTick;

    // Those of a scene that is left: no phase is entered any more
    private boolean closed;

    /** Phases named by the values of this enum, none of them current before the first {@link #go}. */
    public Phases(Class<E> type) {
        this.type = Objects.requireNonNull(type, "type");
        phases = new Phase[type.getEnumConstants().length];
    }

    Class<E> type() {
        return type;
    }

    private boolean goTo(String name) {
        for (E phase : type.getEnumConstants()) {
            if (phase.name().equalsIgnoreCase(name)) {
                go(phase);
                return true;
            }
        }
        return false;
    }

    /** This phase, to say what it does. */
    public Phase phase(E phase) {
        int index = phase.ordinal();
        if (phases[index] == null)
            phases[index] = new Phase(new Scheduler(this::applyAsked));
        return phases[index];
    }

    /**
     * Leaves the current phase and enters this one: the exit of the first, its actions cancelled, then the entry of the
     * second. Asked by a callback or an action of the phases, it is done as soon as that callback returns, in the same
     * update, and the last one asked wins; done at once otherwise. The current phase itself is left and entered again.
     * Does nothing for the phases of a scene that is left.
     *
     * @throws IllegalStateException when more than 100 changes follow one another without any update in between
     */
    public void go(E phase) {
        Objects.requireNonNull(phase, "phase");
        if (closed)
            return;
        asked = phase;
        if (busy)
            return;
        busy = true;
        try {
            applyAsked();
        } finally {
            busy = false;
            asked = null;
        }
    }

    // Also called by the schedulers of the phases after each of their callbacks
    private void applyAsked() {
        int inARow = 0;
        while (asked != null) {
            if (++inARow > MAX_CHANGES)
                throw new IllegalStateException("The phases never settle: more than " + MAX_CHANGES
                        + " changes in a row, the last ones " + current + " and " + asked);
            leaveCurrent();
            // Unless the exit cancelled the phases
            if (asked != null)
                enter(asked);
        }
    }

    private void leaveCurrent() {
        if (currentPhase == null)
            return;
        Phase left = currentPhase;
        left.exit();
        left.scheduler().cancelAll();
    }

    private void enter(E phase) {
        asked = null;
        current = phase;
        currentPhase = phase(phase);
        elapsed = 0;
        ++changes;
        // What was asked to its scheduler while it was not the current one
        currentPhase.scheduler().cancelAll();
        currentPhase.enter();
    }

    /** The current phase, {@code null} before the first {@link #go} and once cancelled. */
    public E current() {
        return current;
    }

    /** Whether this phase is the current one. */
    public boolean is(E phase) {
        return current == phase;
    }

    /** Seconds since the current phase was entered, 0 without phase. */
    public double elapsed() {
        return elapsed;
    }

    /**
     * The scheduler of the current phase: what is asked to it is cancelled when the phase is left. Once the scene of
     * these phases is left, what is asked is never called.
     *
     * @throws IllegalStateException without current phase
     */
    public Scheduler scheduler() {
        // Never moved: the code that enters a phase then asks an action does not fail while its scene is unloaded
        if (closed)
            return new Scheduler();
        if (currentPhase == null)
            throw new IllegalStateException("No current phase of " + type.getSimpleName() + ": go first");
        return currentPhase.scheduler();
    }

    /**
     * Moves the current phase by this time: its actions, then its update. When an action changes the phase, the update
     * of the new one waits for the next call. Nothing without phase. Those of a scene are moved by the engine.
     *
     * @param seconds 0 or more
     * @throws IllegalArgumentException for seconds that are negative or not finite
     * @throws IllegalStateException when called by a callback of these phases
     */
    public void update(float seconds) {
        if (busy)
            throw new IllegalStateException("The phases cannot be updated by one of their callbacks");
        if (!(seconds >= 0) || Float.isInfinite(seconds))
            throw new IllegalArgumentException("The phases move by 0 seconds or more, got " + seconds);
        if (currentPhase == null)
            return;
        busy = true;
        try {
            Phase updated = currentPhase;
            long before = changes;
            elapsed += seconds;
            updated.scheduler().update(seconds);
            if (changes == before) {
                updated.update(seconds);
                applyAsked();
            }
        } finally {
            busy = false;
            asked = null;
        }
    }

    /**
     * Drops the current phase and its actions without calling its exit: no phase is current any more, until the next
     * {@link #go}. What the engine does when a scene is left.
     */
    public void cancel() {
        asked = null;
        if (currentPhase == null)
            return;
        currentPhase.scheduler().cancelAll();
        current = null;
        currentPhase = null;
        elapsed = 0;
        ++changes;
    }
}
