package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathMeasure;
import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.ESVGCalcMode;
import io.github.mightycode.mightylib.resources.svg.ESVGGradientType;
import io.github.mightycode.mightylib.resources.svg.ESVGMotionRotate;
import io.github.mightycode.mightylib.resources.svg.ESVGRestart;
import io.github.mightycode.mightylib.resources.svg.ESVGTransformType;
import io.github.mightycode.mightylib.resources.svg.ESVGValueMode;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.utils.internal.Durations;
import org.joml.Vector2f;

import java.util.Arrays;

/**
 * One play of a {@link SVGTimeline} (mutable, without GL, one by renderer, the thread that owns it): the SMIL
 * intervals of each animation as time advances, then the pose of every animated node at a time.
 * <p>
 * Intervals: an animation begins at the first of its begin times not before the end of its previous interval (the
 * smallest of them for the first; an interval that ends before 0 is never made), ends at its active duration or at
 * its first end time after its begin, the earlier; {@code restart="always"} begins again at a begin time inside the
 * interval, {@code whenNotActive} waits for its end, {@code never} plays once. When an interval is made, its begin and
 * (when known) its end become begin or end times of the animations that refer to it (id.begin, id.end plus their
 * offset; an end cut short later moves them). Events (begin, repeat, end) are processed in the order of their times,
 * and told to the listener during an advance, not a seek. A same instant that never stops making events (a cycle the
 * timeline could not see) stops the advance, {@link #stalled()}.
 * <p>
 * Pose: by animated node and attribute, the animations active or frozen at the time in the SMIL sandwich (sorted by
 * the begin of their interval then by their order in the document): each one replaces the value below it, or adds to
 * it ({@code additive="sum"}; a transformation multiplies it on the right); a motion is applied after the
 * transformation of the node. A list of dashes and a path are never added: interpolated between values of the same
 * shape (lists of the same length, paths of the same commands), else the nearest one. Animated gradients have their
 * own poses ({@link #gradientPose()}). Nothing allocated once grown.
 */
public final class SVGTimelineState {
    /** Events of the intervals, on the thread of the advance, in the order of their times. */
    public interface IEvents {
        void begin(int animation, float time);

        void repeat(int animation, int iteration, float time);

        void end(int animation, float time);
    }

    private static final byte IDLE = 0;
    private static final byte ACTIVE = 1;
    // Events at one instant beyond which the advance stops
    private static final int MAX_EVENTS_AT_ONE_TIME = 10_000;

    private static final int END = 0;
    private static final int REPEAT = 1;
    private static final int BEGIN = 2;
    private static final int RESTART = 3;

    private final SVGTimeline timeline;
    private final int count;
    private final Instances[] begins;
    private final Instances[] ends;
    private final byte[] states;
    private final float[] intervalBegins;
    private final float[] intervalEnds;
    private final int[] intervals;
    private final int[] iterations;
    // Whether the end of the current interval was given to the animations that wait for it
    private final boolean[] endPropagated;
    // The begin of the next interval already given to the sync bases that reach before it, NaN when none
    private final float[] plannedBegins;
    private boolean resolved;
    private float now = Float.NEGATIVE_INFINITY;
    // The time of the last event: later than now by the rounding of the ticks at most (Durations)
    private float lastEvent = Float.NEGATIVE_INFINITY;
    private boolean stalled;
    private IEvents events;

    private final float[] pose;
    private final long[] activeMasks;
    private final float[] motions;
    private final int[] sandwich;
    private final float[] value = new float[6];
    private final float[] matrix = new float[6];
    private final float[] segment = new float[2];
    private final Vector2f point = new Vector2f();
    private final Vector2f tangent = new Vector2f();
    private int evaluated;
    // Simple time of the animation being applied
    private float fraction;
    private int iteration;

    // By slot: the animated dashes (count -1: those of the file) and the animated path (commands of one of the
    // values, owned by the timeline; coordinates in a buffer of the slot)
    private final float[][] dashes;
    private final int[] dashCounts;
    private final byte[][] pathCommands;
    private final float[][] pathCoordinates;
    private final int[] pathCoordinateCounts;
    private final boolean[] pathAnimated;
    private long geometryStamp;
    // By gradient slot
    private final float[] gradientPose;
    private final boolean[] gradientActive;
    private long gradientStamp;

    SVGTimelineState(SVGTimeline timeline) {
        this.timeline = timeline;
        count = timeline.animationCount();
        begins = new Instances[count];
        ends = new Instances[count];
        for (int a = 0; a < count; a++) {
            begins[a] = new Instances();
            ends[a] = new Instances();
        }
        states = new byte[count];
        intervalBegins = new float[count];
        intervalEnds = new float[count];
        intervals = new int[count];
        iterations = new int[count];
        endPropagated = new boolean[count];
        plannedBegins = new float[count];
        Arrays.fill(plannedBegins, Float.NaN);
        int slots = timeline.slotCount();
        pose = new float[slots * SVGTimeline.POSE_STRIDE];
        activeMasks = new long[slots];
        motions = new float[slots * 3];
        int longest = 0;
        for (int[] list : timeline.sandwiches)
            longest = Math.max(longest, list.length);
        for (int[][] tracks : timeline.trackAnimations) {
            for (int[] list : tracks)
                longest = Math.max(longest, list.length);
        }
        sandwich = new int[longest];
        System.arraycopy(timeline.basePoses, 0, pose, 0, pose.length);
        dashes = new float[slots][];
        dashCounts = new int[slots];
        Arrays.fill(dashCounts, -1);
        pathCommands = new byte[slots][];
        pathCoordinates = new float[slots][];
        pathCoordinateCounts = new int[slots];
        pathAnimated = new boolean[slots];
        gradientPose = timeline.baseGradientPoses.clone();
        gradientActive = new boolean[timeline.gradientSlotCount()];
    }

    public SVGTimeline timeline() {
        return timeline;
    }

    /** Told the events of the following advances; null for none. */
    public void setEvents(IEvents events) {
        this.events = events;
        // Repeats are counted from now on: not every one since the begin
        for (int a = 0; a < count; a++) {
            if (states[a] == ACTIVE)
                iterations[a] = currentIteration(a, now);
        }
    }

    /** The time the intervals are resolved up to, negative infinity before the first advance. */
    public float now() {
        return now;
    }

    /** True when an instant made events without end and the advance stopped there. */
    public boolean stalled() {
        return stalled;
    }

    /** Back before the start: no interval, the static begin and end times only (the begins given by the game lost). */
    public void reset() {
        for (int a = 0; a < count; a++) {
            begins[a].clear();
            ends[a].clear();
            for (float time : timeline.staticBegins[a])
                begins[a].add(time, -1, 0);
            for (float time : timeline.staticEnds[a])
                ends[a].add(time, -1, 0);
            states[a] = IDLE;
            intervals[a] = 0;
            iterations[a] = 0;
            endPropagated[a] = false;
            plannedBegins[a] = Float.NaN;
        }
        now = Float.NEGATIVE_INFINITY;
        lastEvent = Float.NEGATIVE_INFINITY;
        stalled = false;
        resolved = true;
    }

    /** Resolves the intervals up to a time (an earlier time does nothing), telling the events. */
    public void advance(float time) {
        run(time, true);
    }

    /**
     * Resolves the intervals from the start up to a time, without events; the repetitions passed are counted as
     * told (the next advance tells only those after the time).
     */
    public void seek(float time) {
        reset();
        run(time, false);
        for (int a = 0; a < count; a++) {
            if (states[a] == ACTIVE)
                iterations[a] = currentIteration(a, time);
        }
    }

    /**
     * {@code beginElement}: a begin time of the animation now (it begins at the next advance, as its restart allows);
     * one its restart refuses (never, played already; whenNotActive, active), or given twice, is dropped.
     */
    public void begin(int animation, float time) {
        if (!resolved)
            reset();
        ESVGRestart restart = timeline.animations[animation].timing().restart();
        if (restart == ESVGRestart.NEVER && intervals[animation] > 0)
            return;
        if (restart == ESVGRestart.WHEN_NOT_ACTIVE && states[animation] == ACTIVE)
            return;
        float begin = resolved(time);
        if (begins[animation].contains(begin))
            return;
        begins[animation].add(begin, -1, 0);
    }

    // A time of the game at an event told in advance is the one of this event: before it, it would come too late
    private float resolved(float time) {
        return lastEvent > time && Durations.IsOver((double) lastEvent - time) ? lastEvent : time;
    }

    /** {@code endElement}: the animation ends now when it is active. */
    public void end(int animation, float time) {
        if (!resolved)
            reset();
        float end = resolved(time);
        if (states[animation] == ACTIVE && end >= intervalBegins[animation] && end < intervalEnds[animation])
            setEnd(animation, end);
    }

    /** True when the animation is in an interval at the last advance. */
    public boolean isActive(int animation) {
        return states[animation] == ACTIVE;
    }

    /** True when an animation may still begin or is active: nothing more happens otherwise (all ended or frozen). */
    public boolean isRunning() {
        for (int a = 0; a < count; a++) {
            if (states[a] == ACTIVE)
                return true;
            SVGAnimation animation = timeline.animations[a];
            boolean mayBegin = !(animation.timing().restart() == ESVGRestart.NEVER && intervals[a] > 0);
            if (mayBegin && begins[a].firstAtOrAfter(intervals[a] > 0 ? intervalEnds[a] : Float.NEGATIVE_INFINITY)
                    >= 0)
                return true;
        }
        return false;
    }

    private void run(float time, boolean fire) {
        if (!resolved)
            reset();
        IEvents told = fire ? events : null;
        float lastTime = Float.NaN;
        int sameTime = 0;
        while (true) {
            plan();
            int best = -1;
            int bestKind = 0;
            float bestTime = Float.POSITIVE_INFINITY;
            for (int a = 0; a < count; a++) {
                SVGAnimation animation = timeline.animations[a];
                if (states[a] == ACTIVE) {
                    if (better(intervalEnds[a], END, bestTime, bestKind)) {
                        best = a;
                        bestKind = END;
                        bestTime = intervalEnds[a];
                    }
                    float duration = animation.timing().duration();
                    if (told != null && Float.isFinite(duration)) {
                        float repeat = intervalBegins[a] + (iterations[a] + 1) * duration;
                        if (repeat < intervalEnds[a] && better(repeat, REPEAT, bestTime, bestKind)) {
                            best = a;
                            bestKind = REPEAT;
                            bestTime = repeat;
                        }
                    }
                    if (animation.timing().restart() == ESVGRestart.ALWAYS) {
                        int i = begins[a].firstAfter(intervalBegins[a]);
                        if (i >= 0) {
                            float restart = begins[a].time(i);
                            if (restart < intervalEnds[a] && better(restart, RESTART, bestTime, bestKind)) {
                                best = a;
                                bestKind = RESTART;
                                bestTime = restart;
                            }
                        }
                    }
                } else if (!(animation.timing().restart() == ESVGRestart.NEVER && intervals[a] > 0)) {
                    int i = begins[a].firstAtOrAfter(intervals[a] > 0 ? intervalEnds[a] : Float.NEGATIVE_INFINITY);
                    if (i >= 0 && better(begins[a].time(i), BEGIN, bestTime, bestKind)) {
                        best = a;
                        bestKind = BEGIN;
                        bestTime = begins[a].time(i);
                    }
                }
            }
            // At the tick that reaches it, whose time may fall short of it
            if (best < 0 || !Durations.IsOver((double) bestTime - time))
                break;
            lastEvent = bestTime;
            if (bestTime == lastTime) {
                if (++sameTime > MAX_EVENTS_AT_ONE_TIME) {
                    stalled = true;
                    break;
                }
            } else {
                lastTime = bestTime;
                sameTime = 0;
            }
            switch (bestKind) {
                case END:
                    states[best] = IDLE;
                    ends[best].removeUpTo(bestTime);
                    if (told != null)
                        told.end(best, bestTime);
                    break;
                case REPEAT:
                    iterations[best]++;
                    if (told != null)
                        told.repeat(best, iterations[best], bestTime);
                    break;
                case RESTART:
                    setEnd(best, bestTime);
                    states[best] = IDLE;
                    if (told != null)
                        told.end(best, bestTime);
                    beginInterval(best, bestTime, told);
                    break;
                default:
                    beginInterval(best, bestTime, told);
                    break;
            }
        }
        if (time > now)
            now = time;
    }

    private static boolean better(float time, int kind, float bestTime, int bestKind) {
        return time < bestTime || (time == bestTime && kind < bestKind);
    }

    private void beginInterval(int a, float begin, IEvents told) {
        begins[a].removeUpTo(begin);
        float end = endOf(a, begin);
        // No end time after it (only offsets): no interval
        if (Float.isNaN(end))
            return;
        // The first interval is the first that ends after the start of the document (or begins and ends at 0)
        if (intervals[a] == 0 && (end < 0 || (end == 0 && begin != 0)))
            return;
        states[a] = ACTIVE;
        intervalBegins[a] = begin;
        intervalEnds[a] = end;
        intervals[a]++;
        iterations[a] = 0;
        endPropagated[a] = false;
        ends[a].removeBefore(begin);
        if (told != null)
            told.begin(a, begin);
        int[] targets = timeline.edgeTargets[a];
        for (int i = 0; i < targets.length; i++) {
            if (timeline.edgeFromEnd[a][i])
                continue;
            float time = begin + timeline.edgeOffsets[a][i];
            // One that reaches back was given at the plan: moved there if the begin changed
            if (timeline.edgeOffsets[a][i] < 0)
                place(a, i, time, a * 2, intervals[a]);
            else
                feed(a, i, time, a * 2, intervals[a]);
        }
        plannedBegins[a] = Float.NaN;
        propagateEnd(a);
    }

    /*
     * The sync bases that reach before the begin of an animation (id.begin-1s) need it before it comes: the next begin
     * of each waiting animation is given to them as soon as it is known, and moved when it changes
     */
    private void plan() {
        for (int a = 0; a < count; a++) {
            if (!timeline.reachesBack[a] || states[a] == ACTIVE)
                continue;
            SVGAnimation animation = timeline.animations[a];
            if (animation.timing().restart() == ESVGRestart.NEVER && intervals[a] > 0)
                continue;
            int i = begins[a].firstAtOrAfter(intervals[a] > 0 ? intervalEnds[a] : Float.NEGATIVE_INFINITY);
            if (i < 0)
                continue;
            float begin = begins[a].time(i);
            if (begin == plannedBegins[a])
                continue;
            plannedBegins[a] = begin;
            int[] targets = timeline.edgeTargets[a];
            for (int edge = 0; edge < targets.length; edge++) {
                if (!timeline.edgeFromEnd[a][edge] && timeline.edgeOffsets[a][edge] < 0)
                    place(a, edge, begin + timeline.edgeOffsets[a][edge], a * 2, intervals[a] + 1);
            }
        }
    }

    // A time of a sync base moved when it was given already (same source and interval), else given
    private void place(int a, int edge, float time, int source, int generation) {
        int target = timeline.edgeTargets[a][edge];
        boolean intoEnds = timeline.edgeIntoEnds[a][edge];
        Instances list = intoEnds ? ends[target] : begins[target];
        if (!list.move(source, generation, time)) {
            feed(a, edge, time, source, generation);
            return;
        }
        if (intoEnds && states[target] == ACTIVE) {
            float recomputed = endOf(target, intervalBegins[target]);
            if (!Float.isNaN(recomputed) && recomputed != intervalEnds[target])
                setEnd(target, recomputed);
        }
    }

    // The end of an interval beginning then: its active duration or its first end time, NaN when none can end it
    private float endOf(int a, float begin) {
        float active = begin + timeline.intermediateDurations[a];
        if (!timeline.hasEnds[a])
            return active;
        int i = ends[a].firstAtOrAfter(begin);
        if (i >= 0)
            return Math.min(active, ends[a].time(i));
        return timeline.endsOnlyOffsets[a] ? Float.NaN : active;
    }

    // The end of the current interval given to those that wait for it, once it is known
    private void propagateEnd(int a) {
        float end = intervalEnds[a];
        if (endPropagated[a] || !Float.isFinite(end))
            return;
        endPropagated[a] = true;
        int[] targets = timeline.edgeTargets[a];
        for (int i = 0; i < targets.length; i++) {
            if (timeline.edgeFromEnd[a][i])
                feed(a, i, end + timeline.edgeOffsets[a][i], a * 2 + 1, intervals[a]);
        }
    }

    // A time given by a sync base; one that can never be used is dropped (the lists stay small in a loop)
    private void feed(int a, int edge, float time, int source, int generation) {
        int target = timeline.edgeTargets[a][edge];
        if (timeline.edgeIntoEnds[a][edge]) {
            if (states[target] == ACTIVE) {
                ends[target].add(time, source, generation);
                if (time >= intervalBegins[target] && time < intervalEnds[target])
                    setEnd(target, time);
            } else {
                ends[target].removeBefore(Math.min(time, now));
                ends[target].add(time, source, generation);
            }
            return;
        }
        ESVGRestart restart = timeline.animations[target].timing().restart();
        if (restart == ESVGRestart.NEVER && intervals[target] > 0)
            return;
        if (states[target] == ACTIVE && restart != ESVGRestart.ALWAYS && time < intervalEnds[target])
            return;
        if (states[target] != ACTIVE && intervals[target] > 0 && time < intervalEnds[target])
            return;
        begins[target].add(time, source, generation);
    }

    // A new end for the current interval: those that wait for it are moved
    private void setEnd(int a, float end) {
        float old = intervalEnds[a];
        if (end == old)
            return;
        intervalEnds[a] = end;
        if (!endPropagated[a]) {
            propagateEnd(a);
            return;
        }
        int[] targets = timeline.edgeTargets[a];
        for (int i = 0; i < targets.length; i++) {
            if (!timeline.edgeFromEnd[a][i])
                continue;
            int target = targets[i];
            float time = end + timeline.edgeOffsets[a][i];
            boolean intoEnds = timeline.edgeIntoEnds[a][i];
            Instances list = intoEnds ? ends[target] : begins[target];
            if (!list.move(a * 2 + 1, intervals[a], time))
                list.add(time, a * 2 + 1, intervals[a]);
            if (intoEnds && states[target] == ACTIVE) {
                float recomputed = endOf(target, intervalBegins[target]);
                if (!Float.isNaN(recomputed) && recomputed != intervalEnds[target])
                    setEnd(target, recomputed);
            }
        }
    }

    private int currentIteration(int a, float time) {
        float duration = timeline.animations[a].timing().duration();
        if (!Float.isFinite(duration) || !(time > intervalBegins[a]))
            return 0;
        return iterationAt((double) time - intervalBegins[a], duration);
    }

    // The repetitions passed, the one that the tick reaches included
    private static int iterationAt(double elapsed, float duration) {
        double iteration = Math.floor(elapsed / duration);
        return (int) (Durations.IsOver((iteration + 1) * duration - elapsed) ? iteration + 1 : iteration);
    }

    // ---- Pose ----

    /** Animations whose value was computed by the last {@link #evaluate(float)}. */
    public int evaluatedCount() {
        return evaluated;
    }

    /**
     * The pose of every slot at a time (resolved up to it first: {@link #advance(float)}): the pose of the file where
     * no animation is active or frozen.
     */
    public void evaluate(float time) {
        evaluated = 0;
        System.arraycopy(timeline.basePoses, 0, pose, 0, pose.length);
        int slots = timeline.slotCount();
        for (int s = 0; s < slots; s++) {
            activeMasks[s] = 0L;
            dashCounts[s] = -1;
            pathAnimated[s] = false;
            int at = s * SVGTimeline.POSE_STRIDE;
            boolean motion = false;
            motions[s * 3] = motions[s * 3 + 1] = motions[s * 3 + 2] = 0;
            for (int attribute : timeline.slotAttributes[s]) {
                int[] list = timeline.sandwiches[s * SVGTimeline.ATTRIBUTE_COUNT + attribute];
                int n = contributions(list, time);
                if (n == 0)
                    continue;
                activeMasks[s] |= 1L << attribute;
                ESVGAnimatedAttribute kind = SVGTimeline.ATTRIBUTES[attribute];
                for (int k = 0; k < n; k++)
                    apply(sandwich[k], kind, time, at, s);
                if (kind == ESVGAnimatedAttribute.MOTION)
                    motion = true;
            }
            if (motion) {
                SVGAnimationMath.Transform(ESVGTransformType.ROTATE, motions[s * 3 + 2], 0, 0, matrix, 0);
                matrix[4] = motions[s * 3];
                matrix[5] = motions[s * 3 + 1];
                SVGAnimationMath.PreMulInto(pose, at + SVGTimeline.POSE_TRANSFORM, matrix, 0);
                activeMasks[s] |= 1L << ESVGAnimatedAttribute.TRANSFORM.ordinal();
            }
            Clamp(pose, at + SVGTimeline.POSE_OPACITY, 3);
            Clamp(pose, at + SVGTimeline.POSE_FILL, 4);
            Clamp(pose, at + SVGTimeline.POSE_STROKE, 4);
            if (pose[at + SVGTimeline.POSE_STROKE_WIDTH] < 0)
                pose[at + SVGTimeline.POSE_STROKE_WIDTH] = 0;
        }
        stampGeometry();
        evaluateGradients(time);
    }

    // A number that changes when the animated dashes or paths do (FNV-1a over their values)
    private void stampGeometry() {
        long hash = 0xcbf29ce484222325L;
        for (int s = 0; s < dashCounts.length; s++) {
            hash = (hash ^ dashCounts[s]) * 0x100000001b3L;
            for (int k = 0; k < dashCounts[s]; k++)
                hash = (hash ^ Float.floatToIntBits(dashes[s][k])) * 0x100000001b3L;
            if (!pathAnimated[s])
                continue;
            hash = (hash ^ System.identityHashCode(pathCommands[s])) * 0x100000001b3L;
            for (int k = 0; k < pathCoordinateCounts[s]; k++)
                hash = (hash ^ Float.floatToIntBits(pathCoordinates[s][k])) * 0x100000001b3L;
        }
        geometryStamp = hash;
    }

    // The pose of every animated gradient at the time: stops kept in order, colors, opacities and radius bounded
    private void evaluateGradients(float time) {
        System.arraycopy(timeline.baseGradientPoses, 0, gradientPose, 0, gradientPose.length);
        long hash = 0xcbf29ce484222325L;
        for (int g = 0; g < gradientActive.length; g++) {
            gradientActive[g] = false;
            int start = timeline.gradientPoseStarts[g];
            int[][] tracks = timeline.trackAnimations[g];
            for (int t = 0; t < tracks.length; t++) {
                int n = contributions(tracks[t], time);
                if (n == 0)
                    continue;
                gradientActive[g] = true;
                ESVGAnimatedAttribute attribute = SVGTimeline.ATTRIBUTES[timeline.trackAttributes[g][t]];
                int at = start + SVGTimeline.GradientOffset(attribute, timeline.trackStops[g][t]);
                for (int k = 0; k < n; k++)
                    applyGradient(sandwich[k], attribute, time, at);
            }
            if (!gradientActive[g])
                continue;
            if (timeline.gradientSlot(g).type() == ESVGGradientType.RADIAL) {
                int radius = start + SVGTimeline.GRADIENT_GEOMETRY + 2;
                gradientPose[radius] = Math.max(0, gradientPose[radius]);
            }
            float previous = 0;
            for (int s = start + SVGTimeline.GRADIENT_STOPS; s < timeline.gradientPoseStarts[g + 1];
                 s += SVGTimeline.GRADIENT_STOP_STRIDE) {
                previous = Math.max(previous, Math.max(0, Math.min(1, gradientPose[s + SVGTimeline.STOP_OFFSET])));
                gradientPose[s + SVGTimeline.STOP_OFFSET] = previous;
                Clamp(gradientPose, s + SVGTimeline.STOP_COLOR, 5);
            }
            hash = (hash ^ g) * 0x100000001b3L;
            for (int i = start; i < timeline.gradientPoseStarts[g + 1]; i++)
                hash = (hash ^ Float.floatToIntBits(gradientPose[i])) * 0x100000001b3L;
        }
        gradientStamp = hash;
    }

    // One animation applied over the value below it in the pose of a gradient
    private void applyGradient(int a, ESVGAnimatedAttribute attribute, float time, int at) {
        evaluated++;
        SVGAnimation animation = timeline.animations[a];
        simpleTime(a, animation, time);
        if (attribute == ESVGAnimatedAttribute.GRADIENT_TRANSFORM) {
            values(a, animation, gradientPose, at, false);
            SVGAnimationMath.Transform(animation.transformType(), value[0], value[1], value[2], matrix, 0);
            if (animation.additive())
                SVGAnimationMath.MulInto(gradientPose, at, matrix, 0);
            else
                System.arraycopy(matrix, 0, gradientPose, at, 6);
            return;
        }
        int stride = attribute.stride();
        values(a, animation, gradientPose, at, true);
        for (int k = 0; k < stride; k++)
            gradientPose[at + k] = animation.additive() ? gradientPose[at + k] + value[k] : value[k];
    }

    // The fraction of the simple duration and the repetition of an animation at a time, frozen at its active end
    private void simpleTime(int a, SVGAnimation animation, float time) {
        float duration = animation.timing().duration();
        boolean frozen = states[a] != ACTIVE;
        // Its begin and its end may be told just before their time
        float elapsed = Math.max(0, (frozen ? intervalEnds[a] : Math.min(time, intervalEnds[a])) - intervalBegins[a]);
        if (!Float.isFinite(duration)) {
            fraction = 0;
            iteration = 0;
        } else {
            double ratio = elapsed / (double) duration;
            iteration = frozen ? (int) Math.floor(ratio) : iterationAt(elapsed, duration);
            fraction = (float) Math.max(0, ratio - iteration);
            // Frozen at the end of a repetition: its last value
            if (frozen && iteration > 0 && fraction < 1e-6) {
                iteration--;
                fraction = 1;
            }
        }
    }

    private static void Clamp(float[] values, int at, int n) {
        for (int i = at; i < at + n; i++) {
            if (!Float.isNaN(values[i]))
                values[i] = Math.max(0, Math.min(1, values[i]));
        }
    }

    // The animations of a sandwich active or frozen at the time, sorted by the begin of their interval then by their
    // order in the document, into the scratch list; their number
    private int contributions(int[] list, float time) {
        int n = 0;
        for (int a : list) {
            boolean active = states[a] == ACTIVE && Durations.IsOver((double) intervalBegins[a] - time);
            boolean frozen = states[a] != ACTIVE && intervals[a] > 0 && timeline.animations[a].timing().freeze();
            if (!active && !frozen)
                continue;
            int k = n++;
            while (k > 0 && (intervalBegins[sandwich[k - 1]] > intervalBegins[a]
                    || (intervalBegins[sandwich[k - 1]] == intervalBegins[a] && sandwich[k - 1] > a))) {
                sandwich[k] = sandwich[k - 1];
                k--;
            }
            sandwich[k] = a;
        }
        return n;
    }

    // One animation applied over the value below it in the pose of the slot
    private void apply(int a, ESVGAnimatedAttribute attribute, float time, int at, int slot) {
        evaluated++;
        SVGAnimation animation = timeline.animations[a];
        simpleTime(a, animation, time);
        int offset = Offset(attribute);
        switch (attribute) {
            case STROKE_DASHARRAY:
                dashArray(a, animation, slot);
                break;
            case PATH:
                path(a, animation, slot);
                break;
            case TRANSFORM: {
                values(a, animation, pose, at + offset, false);
                SVGAnimationMath.Transform(animation.transformType(), value[0], value[1], value[2], matrix, 0);
                if (animation.additive())
                    SVGAnimationMath.MulInto(pose, at + offset, matrix, 0);
                else
                    System.arraycopy(matrix, 0, pose, at + offset, 6);
                break;
            }
            case MOTION:
                motion(a, animation, fraction, iteration, slot);
                break;
            default: {
                int stride = attribute.stride();
                values(a, animation, pose, at + offset, true);
                for (int k = 0; k < stride; k++) {
                    float below = pose[at + offset + k];
                    pose[at + offset + k] = animation.additive() && !Float.isNaN(below) ? below + value[k] : value[k];
                }
                break;
            }
        }
    }

    static int Offset(ESVGAnimatedAttribute attribute) {
        switch (attribute) {
            case OPACITY:
                return SVGTimeline.POSE_OPACITY;
            case FILL_OPACITY:
                return SVGTimeline.POSE_FILL_OPACITY;
            case STROKE_OPACITY:
                return SVGTimeline.POSE_STROKE_OPACITY;
            case FILL:
                return SVGTimeline.POSE_FILL;
            case STROKE:
                return SVGTimeline.POSE_STROKE;
            case STROKE_DASHOFFSET:
                return SVGTimeline.POSE_DASH_OFFSET;
            case VISIBILITY:
                return SVGTimeline.POSE_VISIBILITY;
            case DISPLAY:
                return SVGTimeline.POSE_DISPLAY;
            case STROKE_WIDTH:
                return SVGTimeline.POSE_STROKE_WIDTH;
            default:
                return attribute.geometry() ? SVGTimeline.POSE_GEOMETRY + attribute.geometryIndex()
                        : SVGTimeline.POSE_TRANSFORM;
        }
    }

    /*
     * The value of the animation function into value: its values interpolated at the fraction, a to animation from
     * the value below, read in source at below (for a transformation, from the identity of its type), the repetitions
     * accumulated
     */
    private void values(int a, SVGAnimation animation, float[] source, int below, boolean hasBelow) {
        int stride = animation.attribute().stride();
        ESVGCalcMode mode = animation.calcMode();
        if (animation.valueMode() == ESVGValueMode.TO) {
            SVGAnimationMath.Segment(fraction, 2, timeline.times[a], mode, animation, segment);
            boolean second = segment[0] >= 1;
            float local = mode == ESVGCalcMode.DISCRETE ? (second ? 1 : 0) : segment[1];
            for (int k = 0; k < stride; k++) {
                float from = hasBelow ? source[below + k] : Identity(animation.transformType(), k);
                float to = animation.value(0, k);
                value[k] = Float.isNaN(from) || Float.isNaN(to) ? (local >= 0.5f ? to : from)
                        : from + (to - from) * local;
            }
            return;
        }
        int count = animation.valueCount();
        SVGAnimationMath.Segment(fraction, count, timeline.times[a], mode, animation, segment);
        int index = (int) segment[0];
        float local = segment[1];
        boolean interpolate = count > 1 && mode != ESVGCalcMode.DISCRETE;
        for (int k = 0; k < stride; k++) {
            float first = animation.value(index, k);
            value[k] = interpolate ? first + (animation.value(index + 1, k) - first) * local : first;
            if (animation.accumulate() && iteration > 0)
                value[k] += iteration * animation.value(count - 1, k);
        }
    }

    // The 0 or 1 of a to animation that can't be interpolated: its value from the middle (discrete: at its time)
    private float step(int a, SVGAnimation animation, boolean interpolated) {
        ESVGCalcMode mode = animation.calcMode();
        SVGAnimationMath.Segment(fraction, 2, timeline.times[a], mode, animation, segment);
        if (mode == ESVGCalcMode.DISCRETE)
            return segment[0] >= 1 ? 1 : 0;
        return interpolated ? segment[1] : (segment[1] >= 0.5f ? 1 : 0);
    }

    // The dashes of the slot replaced by those of the animation at its time
    private void dashArray(int a, SVGAnimation animation, int slot) {
        if (animation.valueMode() == ESVGValueMode.TO) {
            // From the dashes below: those of the animations below, else those of the file
            float[] from = dashCounts[slot] >= 0 ? dashes[slot] : timeline.baseDashes[slot];
            int fromCount = dashCounts[slot] >= 0 ? dashCounts[slot] : from.length;
            int toCount = animation.valueLength(0);
            boolean same = fromCount == toCount && animation.calcMode() != ESVGCalcMode.DISCRETE;
            float local = step(a, animation, same);
            if (same) {
                float[] out = dashBuffer(slot, toCount);
                for (int k = 0; k < toCount; k++)
                    out[k] = from[k] + (animation.value(0, k) - from[k]) * local;
            } else if (local >= 0.5f) {
                float[] out = dashBuffer(slot, toCount);
                for (int k = 0; k < toCount; k++)
                    out[k] = animation.value(0, k);
            } else if (dashCounts[slot] < 0) {
                System.arraycopy(from, 0, dashBuffer(slot, fromCount), 0, fromCount);
            }
            return;
        }
        int count = animation.valueCount();
        ESVGCalcMode mode = animation.calcMode();
        SVGAnimationMath.Segment(fraction, count, timeline.times[a], mode, animation, segment);
        int index = (int) segment[0];
        // Interpolated values have the same length (the reader makes the others discrete)
        boolean interpolate = count > 1 && mode != ESVGCalcMode.DISCRETE;
        int length = animation.valueLength(index);
        float[] out = dashBuffer(slot, length);
        for (int k = 0; k < length; k++) {
            float first = animation.value(index, k);
            out[k] = interpolate ? first + (animation.value(index + 1, k) - first) * segment[1] : first;
        }
    }

    // The buffer of the dashes of a slot for count lengths (what it holds kept), which become its dashes
    private float[] dashBuffer(int slot, int count) {
        if (dashes[slot] == null || dashes[slot].length < count)
            dashes[slot] = dashes[slot] == null ? new float[Math.max(count, 4)]
                    : Arrays.copyOf(dashes[slot], Math.max(count, dashes[slot].length * 2));
        dashCounts[slot] = count;
        return dashes[slot];
    }

    // The path of the slot replaced by the one of the animation at its time
    private void path(int a, SVGAnimation animation, int slot) {
        byte[][] commands = timeline.pathCommands[a];
        float[][] coordinates = timeline.pathCoordinates[a];
        if (animation.valueMode() == ESVGValueMode.TO) {
            // From the path below: the one of the animations below, else the one of the file
            byte[] fromCommands = pathAnimated[slot] ? pathCommands[slot] : timeline.basePathCommands[slot];
            float[] from = pathAnimated[slot] ? pathCoordinates[slot] : timeline.basePathCoordinates[slot];
            boolean same = animation.calcMode() != ESVGCalcMode.DISCRETE && Arrays.equals(fromCommands, commands[0]);
            float local = step(a, animation, same);
            if (same)
                setPath(slot, commands[0], from, coordinates[0], local);
            else if (local >= 0.5f)
                setPath(slot, commands[0], coordinates[0], coordinates[0], 0);
            else if (!pathAnimated[slot])
                setPath(slot, fromCommands, from, from, 0);
            return;
        }
        int count = animation.valueCount();
        ESVGCalcMode mode = animation.calcMode();
        SVGAnimationMath.Segment(fraction, count, timeline.times[a], mode, animation, segment);
        int index = (int) segment[0];
        // Interpolated values have the same commands (the reader makes the others discrete)
        if (count > 1 && mode != ESVGCalcMode.DISCRETE)
            setPath(slot, commands[index], coordinates[index], coordinates[index + 1], segment[1]);
        else
            setPath(slot, commands[index], coordinates[index], coordinates[index], 0);
    }

    // The path of a slot: these commands, the coordinates between from and to (from may be its own buffer)
    private void setPath(int slot, byte[] commands, float[] from, float[] to, float local) {
        int count = to.length;
        if (pathCoordinates[slot] == null || pathCoordinates[slot].length < count)
            pathCoordinates[slot] = pathCoordinates[slot] == null ? new float[Math.max(count, 16)]
                    : Arrays.copyOf(pathCoordinates[slot], Math.max(count, pathCoordinates[slot].length * 2));
        float[] out = pathCoordinates[slot];
        for (int k = 0; k < count; k++)
            out[k] = from[k] + (to[k] - from[k]) * local;
        pathCommands[slot] = commands;
        pathCoordinateCounts[slot] = count;
        pathAnimated[slot] = true;
    }

    // The identity value of a transformation type, component k
    private static float Identity(ESVGTransformType type, int k) {
        return type == ESVGTransformType.SCALE && k < 2 ? 1 : 0;
    }

    // A motion: its position and angle added to (or replacing) those of the motions below it
    private void motion(int a, SVGAnimation animation, float fraction, int iteration, int slot) {
        float x, y;
        double direction;
        PathMeasure measure = timeline.measures[a];
        int m = slot * 3;
        if (measure != null) {
            float length = measure.length();
            float distance;
            float[] points = timeline.pointDistances[a];
            if (animation.calcMode() == ESVGCalcMode.PACED || points.length < 2) {
                distance = fraction * length;
            } else {
                SVGAnimationMath.Segment(fraction, points.length, timeline.times[a], animation.calcMode(), animation,
                        segment);
                int index = (int) segment[0];
                distance = animation.calcMode() == ESVGCalcMode.DISCRETE ? points[index]
                        : points[index] + (points[index + 1] - points[index]) * segment[1];
            }
            measure.point(distance, point);
            measure.tangent(distance, tangent);
            x = point.x;
            y = point.y;
            direction = Math.toDegrees(Math.atan2(tangent.y, tangent.x));
            if (animation.accumulate() && iteration > 0) {
                measure.point(length, point);
                x += iteration * point.x;
                y += iteration * point.y;
            }
        } else if (animation.valueMode() == ESVGValueMode.TO) {
            SVGAnimationMath.Segment(fraction, 2, timeline.times[a], animation.calcMode(), animation, segment);
            float local = animation.calcMode() == ESVGCalcMode.DISCRETE ? segment[0] : segment[1];
            float fromX = motions[m], fromY = motions[m + 1];
            x = fromX + (animation.value(0, 0) - fromX) * local;
            y = fromY + (animation.value(0, 1) - fromY) * local;
            direction = Math.toDegrees(Math.atan2(animation.value(0, 1) - fromY, animation.value(0, 0) - fromX));
        } else {
            int count = animation.valueCount();
            SVGAnimationMath.Segment(fraction, count, timeline.times[a], animation.calcMode(), animation, segment);
            int index = (int) segment[0];
            boolean interpolate = count > 1 && animation.calcMode() != ESVGCalcMode.DISCRETE;
            x = animation.value(index, 0);
            y = animation.value(index, 1);
            if (interpolate) {
                x += (animation.value(index + 1, 0) - x) * segment[1];
                y += (animation.value(index + 1, 1) - y) * segment[1];
            }
            int next = Math.min(index + 1, count - 1);
            int from = next == index ? Math.max(index - 1, 0) : index;
            direction = Math.toDegrees(Math.atan2(animation.value(next, 1) - animation.value(from, 1),
                    animation.value(next, 0) - animation.value(from, 0)));
            if (animation.accumulate() && iteration > 0) {
                x += iteration * animation.value(count - 1, 0);
                y += iteration * animation.value(count - 1, 1);
            }
        }
        float angle = animation.motionRotate() == ESVGMotionRotate.AUTO ? (float) direction
                : animation.motionRotate() == ESVGMotionRotate.AUTO_REVERSE ? (float) direction + 180
                : animation.motionAngle();
        if (animation.additive()) {
            motions[m] += x;
            motions[m + 1] += y;
            motions[m + 2] += angle;
        } else {
            motions[m] = x;
            motions[m + 1] = y;
            motions[m + 2] = angle;
        }
    }

    // ---- Read after evaluate ----

    /** The pose of the slots: {@link SVGTimeline#POSE_STRIDE} floats by slot, layout {@code SVGTimeline.POSE_*}. */
    public float[] pose() {
        return pose;
    }

    /** True when an animation of this attribute is active or frozen on the slot at the last evaluation. */
    public boolean animatedNow(int slot, ESVGAnimatedAttribute attribute) {
        return (activeMasks[slot] & (1L << attribute.ordinal())) != 0;
    }

    /** The bits (1L << ordinal of ESVGAnimatedAttribute, 64 at most) of what is animated now on the slot, 0 when nothing. */
    public long activeMask(int slot) {
        return activeMasks[slot];
    }

    /** The dashes of the slot at the last evaluation: their number (even; 0: none), -1 when no animation gives any. */
    public int dashCount(int slot) {
        return dashCounts[slot];
    }

    /** The {@link #dashCount(int)} dash and gap lengths of the slot, in user units (a buffer of the state). */
    public float[] dashes(int slot) {
        return dashes[slot];
    }

    /** True when an animation gives the slot its path at the last evaluation (d or points). */
    public boolean pathAnimatedNow(int slot) {
        return pathAnimated[slot];
    }

    /** The commands (VectorPath.MOVE_TO...) of the animated path of the slot: all of the array, never changed. */
    public byte[] pathCommands(int slot) {
        return pathCommands[slot];
    }

    /** The coordinates of the animated path of the slot, in a buffer of the state. */
    public float[] pathCoordinates(int slot) {
        return pathCoordinates[slot];
    }

    /** A number that changes when the animated dashes or paths of the slots do. */
    public long geometryStamp() {
        return geometryStamp;
    }

    /**
     * The pose of the animated gradients: for each gradient slot, from {@link SVGTimeline#gradientPoseStart(int)},
     * layout {@code SVGTimeline.GRADIENT_*}.
     */
    public float[] gradientPose() {
        return gradientPose;
    }

    /** True when an animation of the gradient slot is active or frozen at the last evaluation (for the tests). */
    public boolean gradientAnimatedNow(int slot) {
        return gradientActive[slot];
    }

    /** A number that changes when the pose of the gradients animated now does. */
    public long gradientStamp() {
        return gradientStamp;
    }

    // ---- Instance times ----

    /*
     * Sorted instance times of an animation (begin or end), each with the sync base that gave it (an animation × 2,
     * + 1 for its end; -1 for an offset or the game) and the interval of that animation, so an end cut short moves its
     * time
     */
    static final class Instances {
        private float[] times = new float[4];
        private int[] sources = new int[4];
        private int[] generations = new int[4];
        private int size;

        void clear() {
            size = 0;
        }

        float time(int i) {
            return times[i];
        }

        void add(float time, int source, int generation) {
            if (Float.isNaN(time))
                return;
            if (size == times.length) {
                times = Arrays.copyOf(times, size * 2);
                sources = Arrays.copyOf(sources, size * 2);
                generations = Arrays.copyOf(generations, size * 2);
            }
            int i = size++;
            while (i > 0 && times[i - 1] > time) {
                times[i] = times[i - 1];
                sources[i] = sources[i - 1];
                generations[i] = generations[i - 1];
                i--;
            }
            times[i] = time;
            sources[i] = source;
            generations[i] = generation;
        }

        boolean contains(float t) {
            for (int i = 0; i < size; i++)
                if (times[i] == t)
                    return true;
            return false;
        }

        // The first time at or after t, -1 when none
        int firstAtOrAfter(float t) {
            for (int i = 0; i < size; i++)
                if (times[i] >= t)
                    return i;
            return -1;
        }

        int firstAfter(float t) {
            for (int i = 0; i < size; i++)
                if (times[i] > t)
                    return i;
            return -1;
        }

        void removeUpTo(float t) {
            int i = 0;
            while (i < size && times[i] <= t)
                i++;
            removeFirst(i);
        }

        void removeBefore(float t) {
            int i = 0;
            while (i < size && times[i] < t)
                i++;
            removeFirst(i);
        }

        private void removeFirst(int n) {
            if (n == 0)
                return;
            System.arraycopy(times, n, times, 0, size - n);
            System.arraycopy(sources, n, sources, 0, size - n);
            System.arraycopy(generations, n, generations, 0, size - n);
            size -= n;
        }

        // The time given by this source and interval moved, kept sorted; false when there is none
        boolean move(int source, int generation, float time) {
            for (int i = 0; i < size; i++) {
                if (sources[i] == source && generations[i] == generation) {
                    System.arraycopy(times, i + 1, times, i, size - i - 1);
                    System.arraycopy(sources, i + 1, sources, i, size - i - 1);
                    System.arraycopy(generations, i + 1, generations, i, size - i - 1);
                    size--;
                    add(time, source, generation);
                    return true;
                }
            }
            return false;
        }
    }
}
