package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAnimationRegistry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimelineState;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The play of the animations written in the SVG file of one renderer (SMIL), given by
 * {@link SVGRenderer#animation()}: the same object at each call, empty (nothing to play) when the file has none.
 * Main thread.
 * <p>
 * The time of the play advances with a clock (the game clock of the engine by default: it stops in pause), times its
 * speed, from the first draw of the renderer (autoplay); it is read when the renderer is drawn, between two ticks
 * included ({@link IClock#sinceAdvance()}), and the animations are evaluated then, only when the time changed. Their
 * values are a pose of the file: the handles of the renderer ({@link SVGRenderer#element(String)}) stay relative to
 * it. The events go to the listener at that time too: a renderer that is not drawn does not advance them.
 */
public final class SVGAnimationPlayer {
    private final SVGAnimationRegistry registry;
    private final Supplier<IClock> defaultClock;
    private final Registered registered = new Registered();
    private boolean inRegistry;
    private IClock clock;

    private SVGTimeline timeline = SVGTimeline.of(null);
    private SVGTimelineState state;
    private float[] lastPose = new float[0];
    private boolean lastActive;

    private boolean autoplay = true;
    private boolean started;
    private boolean paused;
    private float speed = 1f;
    // The time of the play at the anchor, and the reading of the clock then
    private double baseTime;
    private double anchor;
    private boolean dirty = true;
    private float lastEvaluated = Float.NaN;

    private ISVGAnimationListener listener;
    private final Events events = new Events();
    private final Set<String> warnedIds = new HashSet<>();
    private boolean warnedStall;
    private boolean warnedCycles;

    // registry: of the engine, null in the tests; defaultClock: the game clock of the engine, read at the first use
    SVGAnimationPlayer(SVGAnimationRegistry registry, Supplier<IClock> defaultClock) {
        this.registry = registry;
        this.defaultClock = defaultClock;
    }

    // ---- Control ----

    /** Plays from where the time is (from 0 when it never played); the default once the renderer is drawn. */
    public void play() {
        if (started && !paused)
            return;
        anchor = reading();
        started = true;
        paused = false;
    }

    /** Stops the time where it is: the pose stays, no event. */
    public void pause() {
        if (paused)
            return;
        baseTime = time();
        anchor = reading();
        started = true;
        paused = true;
    }

    public boolean isPaused() {
        return paused;
    }

    /**
     * Places the time of the play at this many seconds (0 = its start), playing or paused as it was: the intervals
     * are resolved again from the start, without telling the events that it passes.
     */
    public void seek(float seconds) {
        if (!Float.isFinite(seconds)) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG animation: the time of a seek must be finite, not " + seconds);
            return;
        }
        baseTime = seconds;
        anchor = reading();
        started = true;
        if (state != null)
            state.seek(seconds);
        dirty = true;
    }

    /** Back to the start (time 0) and playing; the begins given by {@link #begin(String)} forgotten. */
    public void restart() {
        baseTime = 0;
        anchor = reading();
        started = true;
        paused = false;
        if (state != null)
            state.reset();
        dirty = true;
    }

    /** The time of the play in seconds: 0 until it starts, then its clock times its speed since. */
    public float time() {
        if (!started)
            return (float) baseTime;
        if (paused)
            return (float) baseTime;
        return (float) (baseTime + (reading() - anchor) * speed);
    }

    /**
     * Speed of the time (1 by default, 0 stops it without pausing); a negative or not finite one is refused with a
     * WARNING (SMIL defines no play backwards) and the speed kept.
     */
    public void setSpeed(float speed) {
        if (!(speed >= 0) || Float.isInfinite(speed)) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG animation: the speed must be 0 or more, not " + speed
                    + "; kept at " + this.speed);
            return;
        }
        rebase();
        this.speed = speed;
    }

    public float getSpeed() {
        return speed;
    }

    /** The clock the time follows (seconds), the game clock of the engine when null (the default). */
    public void setClock(IClock clock) {
        rebase();
        this.clock = clock;
        anchor = reading();
    }

    /**
     * True (the default) for a play that starts at the first draw of the renderer; false: it waits for
     * {@link #play()} (the pose of the file until then).
     */
    public void setAutoplay(boolean autoplay) {
        this.autoplay = autoplay;
    }

    public boolean isAutoplay() {
        return autoplay;
    }

    /**
     * {@code beginElement}: begins the animations with this id at the time of the play (a file's
     * {@code begin="indefinite"}, or a begin on an event the engine read as indefinite), as their {@code restart}
     * allows. An id that no animation has: a WARNING once by id.
     */
    public void begin(String id) {
        int[] animations = animationsOf(id);
        if (animations.length == 0)
            return;
        float now = time();
        for (int a : animations)
            state().begin(a, now);
        dirty = true;
    }

    /** {@code endElement}: ends the active animations with this id at the time of the play. */
    public void end(String id) {
        int[] animations = animationsOf(id);
        if (animations.length == 0)
            return;
        float now = time();
        // Resolved up to now first: an interval that began since the last draw is ended too
        state().advance(now);
        for (int a : animations)
            state().end(a, now);
        dirty = true;
    }

    private int[] animationsOf(String id) {
        int[] animations = id == null ? new int[0] : timeline.animationsOf(id);
        if (animations.length == 0 && warnedIds.add(String.valueOf(id)))
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG animation: the file has no animation with the id \"" + id
                    + "\"" + (timeline.isEmpty() ? " (it has no animation)" : ""));
        return animations;
    }

    /**
     * True when the file has animations, the play is not paused (or waits for its first draw) and something may
     * still change: an animation is active or may begin.
     */
    public boolean isRunning() {
        if (timeline.isEmpty() || paused || (!started && !autoplay))
            return false;
        return state == null || !started || state.isRunning();
    }

    /** True when the file has animations. */
    public boolean hasAnimations() {
        return !timeline.isEmpty();
    }

    /** Told the begins, repetitions and ends of the animations; null for none. */
    public void setListener(ISVGAnimationListener listener) {
        this.listener = listener;
        if (state != null)
            state.setEvents(listener == null ? null : events);
    }

    // ---- Renderer ----

    private double reading() {
        IClock c = clock();
        return c == null ? 0 : c.now() + c.sinceAdvance();
    }

    private IClock clock() {
        if (clock == null && defaultClock != null)
            clock = defaultClock.get();
        return clock;
    }

    private void rebase() {
        baseTime = time();
        anchor = reading();
    }

    private SVGTimelineState state() {
        if (state == null) {
            state = timeline.newState();
            state.setEvents(listener == null ? null : events);
        }
        return state;
    }

    // The timeline of the document drawn now (setSVG, reload): a new play at the same time
    void setTimeline(SVGTimeline drawn) {
        if (drawn == timeline)
            return;
        timeline = drawn;
        state = null;
        lastPose = new float[drawn.slotCount() * SVGTimeline.POSE_STRIDE];
        lastActive = false;
        warnedCycles = false;
        warnedStall = false;
        dirty = true;
        if (!drawn.isEmpty() && started)
            state().seek(time());
        if (!drawn.isEmpty() && registry != null && !inRegistry) {
            inRegistry = true;
            registry.register(registered);
        }
    }

    // The play of the timeline, created at the first use; null when the file has no animation
    SVGTimelineState timelineState() {
        return timeline.isEmpty() ? null : state();
    }

    /*
     * At the draw of the renderer: the time of now, the intervals resolved up to it (events told), the pose evaluated
     * when the time changed; the handles told when the pose differs from the last one
     */
    void frame(SVGElementStates states, String name) {
        if (timeline.isEmpty())
            return;
        if (timeline.brokenCycles() > 0 && !warnedCycles) {
            warnedCycles = true;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": " + timeline.brokenCycles()
                    + " begin or end time(s) of animations left out, in a cycle that never advances in time");
        }
        if (!started) {
            if (!autoplay)
                return;
            started = true;
            paused = false;
            baseTime = 0;
            anchor = reading();
        }
        float now = time();
        if (!dirty && now == lastEvaluated)
            return;
        SVGTimelineState play = state();
        if (now < play.now())
            play.seek(now);
        else
            play.advance(now);
        if (play.stalled() && !warnedStall) {
            warnedStall = true;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": animations that begin and end at the"
                    + " same time forever, stopped at " + now + " s");
        }
        play.evaluate(now);
        if (registry != null)
            registry.countEvaluated(play.evaluatedCount());
        lastEvaluated = now;
        dirty = false;
        boolean active = false;
        for (int slot = 0; slot < timeline.slotCount(); slot++)
            active |= play.activeMask(slot) != 0;
        float[] pose = play.pose();
        boolean changed = active != lastActive;
        for (int i = 0; i < pose.length && !changed; i++)
            changed = Float.floatToIntBits(pose[i]) != Float.floatToIntBits(lastPose[i]);
        if (!changed)
            return;
        System.arraycopy(pose, 0, lastPose, 0, pose.length);
        lastActive = active;
        states.animationChanged(active);
    }

    // The events of the timeline to the listener of the game
    private final class Events implements SVGTimelineState.IEvents {
        @Override
        public void begin(int animation, float time) {
            if (listener == null)
                return;
            try {
                listener.onBegin(timeline.animation(animation));
            } catch (RuntimeException e) {
                Logger.Error(Logger.CATEGORY_RESOURCES, "SVG animation: the listener failed at a begin", e);
            }
        }

        @Override
        public void repeat(int animation, int iteration, float time) {
            if (listener == null)
                return;
            try {
                listener.onRepeat(timeline.animation(animation), iteration);
            } catch (RuntimeException e) {
                Logger.Error(Logger.CATEGORY_RESOURCES, "SVG animation: the listener failed at a repeat", e);
            }
        }

        @Override
        public void end(int animation, float time) {
            if (listener == null)
                return;
            try {
                listener.onEnd(timeline.animation(animation));
            } catch (RuntimeException e) {
                Logger.Error(Logger.CATEGORY_RESOURCES, "SVG animation: the listener failed at an end", e);
            }
        }
    }

    // What the registry of the engine sees of this player (svg-time, stats)
    private final class Registered implements SVGAnimationRegistry.IPlayer {
        @Override
        public boolean isRunning() {
            return SVGAnimationPlayer.this.isRunning();
        }

        @Override
        public void debugSeek(float seconds) {
            pause();
            seek(seconds);
        }

        @Override
        public void debugResume() {
            play();
        }
    }
}
