package io.github.mightycode.mightylib.resources.animation;

import org.joml.Vector2i;
import org.joml.Vector4i;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A named animation of a set ({@link AnimationSetData}), immutable: its frames, the direction they are played in and
 * the number of turns (0: loops). The names of its points, boxes and events are interned: a point is read by an index
 * found once ({@link #pointIndex}), without allocation. Built by {@link #builder(String)}.
 */
public final class AnimationClip {
    private final String name;
    private final FrameData[] frames;
    private final EAnimationDirection direction;
    private final int repeat;
    private final float duration;
    private final String[] pointNames;
    private final String[] boxNames;
    // One turn: the frame of each step, the time of the turn at its start, the duration of the turn
    private final int[] turnFrames;
    private final float[] turnStarts;
    private final float turnDuration;
    // A clip that ends: its steps (the turns, then the first step again for a ping-pong) and their duration
    private final int stepCount;
    private final float playDuration;

    private AnimationClip(String name, FrameData[] frames, EAnimationDirection direction, int repeat,
                          String[] pointNames, String[] boxNames) {
        this.name = name;
        this.frames = frames;
        this.direction = direction;
        this.repeat = repeat;
        this.pointNames = pointNames;
        this.boxNames = boxNames;

        float total = 0f;
        for (FrameData frame : frames)
            total += frame.duration();
        this.duration = total;

        turnFrames = TurnFrames(frames.length, direction);
        turnStarts = new float[turnFrames.length];
        float time = 0f;
        for (int step = 0; step < turnFrames.length; ++step) {
            turnStarts[step] = time;
            time += frames[turnFrames[step]].duration();
        }
        turnDuration = time;

        // A ping-pong ends where it started: the first frame of a turn after the last turn
        boolean pingPong = direction == EAnimationDirection.PING_PONG
                || direction == EAnimationDirection.PING_PONG_REVERSE;
        boolean back = pingPong && frames.length > 1;
        stepCount = repeat == 0 ? -1 : repeat * turnFrames.length + (back ? 1 : 0);
        playDuration = repeat == 0 ? turnDuration
                : repeat * turnDuration + (back ? frames[turnFrames[0]].duration() : 0f);
    }

    // The frames of one turn in this direction: a ping-pong never plays the frame of an end twice in a row
    private static int[] TurnFrames(int count, EAnimationDirection direction) {
        int length = (direction == EAnimationDirection.PING_PONG || direction == EAnimationDirection.PING_PONG_REVERSE)
                && count > 1 ? 2 * count - 2 : count;
        int[] steps = new int[length];
        for (int step = 0; step < length; ++step) {
            int forward = step < count ? step : 2 * count - 2 - step;
            boolean reverse = direction == EAnimationDirection.REVERSE
                    || direction == EAnimationDirection.PING_PONG_REVERSE;
            steps[step] = reverse ? count - 1 - forward : forward;
        }

        return steps;
    }

    /** A builder of a clip of this name. */
    public static Builder builder(String name) {
        return new Builder(name);
    }

    public String name() {
        return name;
    }

    /** At least 1. */
    public int frameCount() {
        return frames.length;
    }

    /** @throws IndexOutOfBoundsException out of 0 to frameCount() - 1 */
    public FrameData frame(int index) {
        return frames[index];
    }

    public EAnimationDirection direction() {
        return direction;
    }

    /** Number of turns played before the clip ends; 0: it loops. */
    public int repeat() {
        return repeat;
    }

    public boolean isLooping() {
        return repeat == 0;
    }

    /** Sum of the durations of its frames, seconds (one way: a turn of a ping-pong plays most frames twice). */
    public float duration() {
        return duration;
    }

    /**
     * Seconds of a play of the clip at speed 1: its turns (and the frame back to the start of a ping-pong), or one
     * turn for a clip that loops. The unit of {@link Animation#progress()}.
     */
    public float playDuration() {
        return playDuration;
    }

    /** Number of steps of one turn: the frames once, or the way there and back of a ping-pong. */
    public int turnLength() {
        return turnFrames.length;
    }

    /** The frame shown at this step of a turn (from 0). */
    public int turnFrame(int step) {
        return turnFrames[step];
    }

    // The time of a turn at the start of this step, seconds
    float turnStart(int step) {
        return turnStarts[step];
    }

    // Seconds of one turn
    float turnDuration() {
        return turnDuration;
    }

    // Steps of a play of a clip that ends; -1 for a clip that loops
    int stepCount() {
        return stepCount;
    }

    /** Number of names of points of the clip (the frames have some of them). */
    public int pointCount() {
        return pointNames.length;
    }

    public String pointName(int index) {
        return pointNames[index];
    }

    /** The index of the point of this name in the frames of this clip, -1 if none. No allocation. */
    public int pointIndex(String pointName) {
        return IndexOf(pointNames, pointName);
    }

    public int boxCount() {
        return boxNames.length;
    }

    public String boxName(int index) {
        return boxNames[index];
    }

    /** The index of the box of this name in the frames of this clip, -1 if none. No allocation. */
    public int boxIndex(String boxName) {
        return IndexOf(boxNames, boxName);
    }

    private static int IndexOf(String[] names, String name) {
        for (int i = 0; i < names.length; ++i) {
            // Interned names: the same string most of the time
            if (names[i] == name || names[i].equals(name))
                return i;
        }

        return -1;
    }

    /**
     * Builds a clip frame by frame: {@link #frame} starts a frame, the calls that follow (origin, point, box, event)
     * complete it. Not thread-safe; one clip per builder.
     */
    public static final class Builder {
        private final String name;
        private EAnimationDirection direction = EAnimationDirection.FORWARD;
        private int repeat;
        private final Vector2i defaultOrigin = new Vector2i();
        private final List<PendingFrame> frames = new ArrayList<>();
        private final Map<String, Integer> pointIndexes = new LinkedHashMap<>();
        private final Map<String, Integer> boxIndexes = new LinkedHashMap<>();

        private Builder(String name) {
            this.name = Objects.requireNonNull(name, "name").intern();
        }

        /** FORWARD by default. */
        public Builder direction(EAnimationDirection direction) {
            this.direction = Objects.requireNonNull(direction, "direction");
            return this;
        }

        /**
         * Number of turns before the clip ends; 0 (default): loops.
         * @throws IllegalArgumentException if negative
         */
        public Builder repeat(int repeat) {
            if (repeat < 0)
                throw new IllegalArgumentException("repeat must be 0 (loop) or more, got " + repeat);

            this.repeat = repeat;
            return this;
        }

        /** The origin of the frames that set none, pixels from their top left corner; (0, 0) by default. */
        public Builder defaultOrigin(int x, int y) {
            defaultOrigin.set(x, y);
            return this;
        }

        /**
         * Starts a frame: its rectangle in the texture (pixels) and its duration.
         * @throws IllegalArgumentException if the duration is not &gt; 0 and finite, or the size negative
         */
        public Builder frame(int x, int y, int width, int height, float duration) {
            if (!(duration > 0) || Float.isInfinite(duration))
                throw new IllegalArgumentException("duration must be greater than 0, got " + duration);
            if (width < 0 || height < 0)
                throw new IllegalArgumentException("size must not be negative, got " + width + " x " + height);

            frames.add(new PendingFrame(new Vector4i(x, y, width, height), duration));
            return this;
        }

        /** The origin of the current frame, pixels from its top left corner. */
        public Builder origin(int x, int y) {
            current().origin = new Vector2i(x, y);
            return this;
        }

        /** A point of the current frame, pixels from its origin (y downwards); a second one of a name replaces it. */
        public Builder point(String pointName, int x, int y) {
            int index = indexOf(pointIndexes, pointName);
            current().points.put(index, new int[]{x, y});
            return this;
        }

        /**
         * A box of the current frame: its top left corner from the origin, its size, pixels.
         * @throws IllegalArgumentException if the size is negative
         */
        public Builder box(String boxName, int x, int y, int width, int height) {
            if (width < 0 || height < 0)
                throw new IllegalArgumentException("box size must not be negative, got " + width + " x " + height);

            int index = indexOf(boxIndexes, boxName);
            current().boxes.put(index, new int[]{x, y, width, height});
            return this;
        }

        /** An event of the current frame, sent when the frame is entered, after the ones added before. */
        public Builder event(String eventName) {
            current().events.add(Objects.requireNonNull(eventName, "event").intern());
            return this;
        }

        /** Number of frames started. */
        public int frameCount() {
            return frames.size();
        }

        /** @throws IllegalStateException without frame */
        public AnimationClip build() {
            if (frames.isEmpty())
                throw new IllegalStateException("The clip " + name + " has no frame");

            int pointCount = pointIndexes.size();
            int boxCount = boxIndexes.size();
            FrameData[] built = new FrameData[frames.size()];
            for (int i = 0; i < built.length; ++i) {
                PendingFrame frame = frames.get(i);
                int[] points = new int[2 * pointCount];
                boolean[] hasPoints = new boolean[pointCount];
                for (Map.Entry<Integer, int[]> point : frame.points.entrySet()) {
                    System.arraycopy(point.getValue(), 0, points, 2 * point.getKey(), 2);
                    hasPoints[point.getKey()] = true;
                }
                int[] boxes = new int[4 * boxCount];
                boolean[] hasBoxes = new boolean[boxCount];
                for (Map.Entry<Integer, int[]> box : frame.boxes.entrySet()) {
                    System.arraycopy(box.getValue(), 0, boxes, 4 * box.getKey(), 4);
                    hasBoxes[box.getKey()] = true;
                }
                Vector2i origin = frame.origin != null ? frame.origin : new Vector2i(defaultOrigin);
                built[i] = new FrameData(frame.rectangle, origin, frame.duration, points, hasPoints, boxes,
                        hasBoxes, frame.events.toArray(new String[0]));
            }

            return new AnimationClip(name, built, direction, repeat,
                    pointIndexes.keySet().toArray(new String[0]), boxIndexes.keySet().toArray(new String[0]));
        }

        private PendingFrame current() {
            if (frames.isEmpty())
                throw new IllegalStateException("No frame started: call frame first");

            return frames.get(frames.size() - 1);
        }

        private static int indexOf(Map<String, Integer> indexes, String name) {
            String interned = Objects.requireNonNull(name, "name").intern();
            Integer index = indexes.get(interned);
            if (index == null) {
                index = indexes.size();
                indexes.put(interned, index);
            }

            return index;
        }
    }

    private static final class PendingFrame {
        private final Vector4i rectangle;
        private final float duration;
        private Vector2i origin;
        private final Map<Integer, int[]> points = new LinkedHashMap<>();
        private final Map<Integer, int[]> boxes = new LinkedHashMap<>();
        private final List<String> events = new ArrayList<>();

        private PendingFrame(Vector4i rectangle, float duration) {
            this.rectangle = rectangle;
            this.duration = duration;
        }
    }

    @Override
    public String toString() {
        return "AnimationClip[" + name + ", " + frames.length + " frames, " + direction + ", repeat " + repeat
                + ", points " + Arrays.toString(pointNames) + ", boxes " + Arrays.toString(boxNames) + "]";
    }
}
