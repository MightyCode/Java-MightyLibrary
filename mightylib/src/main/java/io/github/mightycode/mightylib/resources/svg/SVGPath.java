package io.github.mightycode.mightylib.resources.svg;

import java.util.Arrays;

/**
 * Immutable path of an SVG shape in absolute coordinates (user units of its node), made only of moves, lines,
 * quadratic and cubic curves and closes: relative commands, shorthands and arcs of the file are already converted.
 * Read it command by command ({@link #command(int)}, {@link #coordinate(int)}) or with
 * {@link #forEach(ISegmentVisitor)}; neither allocates. Every drawing command follows a move.
 */
public final class SVGPath {
    /** Starts a subpath at (x, y). */
    public static final byte MOVE_TO = 0;
    /** Line to (x, y). */
    public static final byte LINE_TO = 1;
    /** Quadratic curve: control point (x1, y1), end (x, y). */
    public static final byte QUAD_TO = 2;
    /** Cubic curve: control points (x1, y1) and (x2, y2), end (x, y). */
    public static final byte CUBIC_TO = 3;
    /** Closes the subpath with a line back to its start, which becomes the current point. */
    public static final byte CLOSE = 4;

    private static final int[] COORDINATES = {2, 2, 4, 6, 0};

    /** Path without any command. */
    public static final SVGPath EMPTY = new SVGPath(new byte[0], new float[0]);

    /**
     * Receives the commands of a path in order, from {@link #forEach(ISegmentVisitor)}.
     */
    public interface ISegmentVisitor {
        void moveTo(float x, float y);

        void lineTo(float x, float y);

        void quadTo(float x1, float y1, float x, float y);

        void cubicTo(float x1, float y1, float x2, float y2, float x, float y);

        void close();
    }

    private final byte[] commands;
    private final float[] coordinates;
    private final float minX, minY, maxX, maxY;

    // The arrays are owned by the path (never shared with the builder)
    SVGPath(byte[] commands, float[] coordinates) {
        this.commands = commands;
        this.coordinates = coordinates;
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (int i = 0; i + 1 < coordinates.length; i += 2) {
            x0 = Math.min(x0, coordinates[i]);
            y0 = Math.min(y0, coordinates[i + 1]);
            x1 = Math.max(x1, coordinates[i]);
            y1 = Math.max(y1, coordinates[i + 1]);
        }
        if (coordinates.length == 0) {
            x0 = y0 = x1 = y1 = 0;
        }
        this.minX = x0;
        this.minY = y0;
        this.maxX = x1;
        this.maxY = y1;
    }

    /** Number of coordinates (x and y each count) read by a command. */
    public static int coordinatesOf(byte command) {
        return COORDINATES[command];
    }

    public boolean isEmpty() {
        return commands.length == 0;
    }

    public int commandCount() {
        return commands.length;
    }

    /** One of {@link #MOVE_TO}, {@link #LINE_TO}, {@link #QUAD_TO}, {@link #CUBIC_TO}, {@link #CLOSE}. */
    public byte command(int index) {
        return commands[index];
    }

    /** Number of coordinates of all the commands, in order (x then y of each point). */
    public int coordinateCount() {
        return coordinates.length;
    }

    public float coordinate(int index) {
        return coordinates[index];
    }

    /** Copy of the commands. */
    public byte[] commands() {
        return Arrays.copyOf(commands, commands.length);
    }

    /** Copy of the coordinates. */
    public float[] coordinates() {
        return Arrays.copyOf(coordinates, coordinates.length);
    }

    /** Box of every point, control points included (contains the drawn path); 0 for an empty path. */
    public float minX() {
        return minX;
    }

    public float minY() {
        return minY;
    }

    public float maxX() {
        return maxX;
    }

    public float maxY() {
        return maxY;
    }

    /** Gives every command to the visitor, in order, without allocating. */
    public void forEach(ISegmentVisitor visitor) {
        int c = 0;
        for (byte command : commands) {
            switch (command) {
                case MOVE_TO:
                    visitor.moveTo(coordinates[c], coordinates[c + 1]);
                    break;
                case LINE_TO:
                    visitor.lineTo(coordinates[c], coordinates[c + 1]);
                    break;
                case QUAD_TO:
                    visitor.quadTo(coordinates[c], coordinates[c + 1], coordinates[c + 2], coordinates[c + 3]);
                    break;
                case CUBIC_TO:
                    visitor.cubicTo(coordinates[c], coordinates[c + 1], coordinates[c + 2], coordinates[c + 3],
                            coordinates[c + 4], coordinates[c + 5]);
                    break;
                default:
                    visitor.close();
                    break;
            }
            c += COORDINATES[command];
        }
    }

    // Memory held by the arrays
    long estimatedBytes() {
        return 64L + commands.length + coordinates.length * 4L;
    }

    /** The commands in the syntax of SVG ("M 0 0 L 1 0 Z"), absolute. */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        int c = 0;
        for (byte command : commands) {
            if (builder.length() > 0)
                builder.append(' ');
            builder.append("MLQCZ".charAt(command));
            for (int i = 0; i < COORDINATES[command]; i++)
                builder.append(' ').append(coordinates[c + i]);
            c += COORDINATES[command];
        }
        return builder.toString();
    }
}
