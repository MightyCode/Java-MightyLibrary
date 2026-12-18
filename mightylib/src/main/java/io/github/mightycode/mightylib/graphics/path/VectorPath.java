package io.github.mightycode.mightylib.graphics.path;

import java.util.Arrays;

/**
 * Immutable 2D path in absolute coordinates, made only of moves, lines, quadratic and cubic curves and closes (arcs
 * are converted to cubic curves by the {@link Builder}). Read it command by command ({@link #command(int)},
 * {@link #coordinate(int)}) or with {@link #forEach(ISegmentVisitor)}; neither allocates. Every drawing command
 * follows a move. Readable from any thread.
 *
 * <pre>{@code
 * VectorPath triangle = new VectorPath.Builder()
 *         .moveTo(0, 0).lineTo(10, 0).lineTo(5, 8).close()
 *         .build();
 * }</pre>
 */
public final class VectorPath {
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
    public static final VectorPath EMPTY = new VectorPath(new byte[0], new float[0]);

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
    private VectorPath(byte[] commands, float[] coordinates) {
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

    // The arrays themselves, for the flattener: never changed
    byte[] commandArray() {
        return commands;
    }

    float[] coordinateArray() {
        return coordinates;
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

    /**
     * Builds a {@link VectorPath} in absolute coordinates. A drawing command without a move before it starts at the
     * current point: (0, 0) at first, the start of the closed subpath after a {@link #close()}. Several moves in a
     * row keep only the last, and a move alone at the end is dropped. The builder may go on after {@link #build()}
     * (the path does not share its arrays). Not thread-safe.
     */
    public static final class Builder {
        private byte[] commands = new byte[16];
        private float[] coordinates = new float[64];
        private int commandCount;
        private int coordinateCount;

        private float currentX, currentY;
        private float startX, startY;
        // A drawing command after a close starts a new subpath at the start of the closed one
        private boolean moveNeeded = true;

        /** X of the current point: the end of the last command. */
        public float currentX() {
            return currentX;
        }

        /** Y of the current point: the end of the last command. */
        public float currentY() {
            return currentY;
        }

        /** True before any command. */
        public boolean isEmpty() {
            return commandCount == 0;
        }

        /**
         * Back to a builder without any command, its arrays kept: to build a path again at each frame without
         * allocating ({@link PathFlattener#flatten(Builder, float, Polylines)} reads it without building a path).
         */
        public Builder clear() {
            commandCount = 0;
            coordinateCount = 0;
            currentX = currentY = startX = startY = 0;
            moveNeeded = true;
            return this;
        }

        // For the flattener: the arrays themselves and the commands of the path build() would make
        byte[] commandArray() {
            return commands;
        }

        float[] coordinateArray() {
            return coordinates;
        }

        int builtCommandCount() {
            return commandCount > 0 && commands[commandCount - 1] == MOVE_TO ? commandCount - 1 : commandCount;
        }

        /** Starts a new subpath at (x, y). */
        public Builder moveTo(float x, float y) {
            if (commandCount > 0 && commands[commandCount - 1] == MOVE_TO) {
                coordinates[coordinateCount - 2] = x;
                coordinates[coordinateCount - 1] = y;
            } else {
                add(MOVE_TO);
                addPoint(x, y);
            }
            currentX = startX = x;
            currentY = startY = y;
            moveNeeded = false;
            return this;
        }

        public Builder lineTo(float x, float y) {
            beginSegment();
            add(LINE_TO);
            addPoint(x, y);
            currentX = x;
            currentY = y;
            return this;
        }

        /** Quadratic curve of control point (x1, y1) to (x, y). */
        public Builder quadTo(float x1, float y1, float x, float y) {
            beginSegment();
            add(QUAD_TO);
            addPoint(x1, y1);
            addPoint(x, y);
            currentX = x;
            currentY = y;
            return this;
        }

        /** Cubic curve of control points (x1, y1) and (x2, y2) to (x, y). */
        public Builder cubicTo(float x1, float y1, float x2, float y2, float x, float y) {
            beginSegment();
            add(CUBIC_TO);
            addPoint(x1, y1);
            addPoint(x2, y2);
            addPoint(x, y);
            currentX = x;
            currentY = y;
            return this;
        }

        /**
         * Elliptical arc of SVG from the current point to (x, y), stored as cubic curves of at most 90 degrees each.
         * Same rules as SVG: an end equal to the current point draws nothing, a radius of zero draws a line, radii
         * too small to join the two points are scaled up just enough, negative radii count as positive.
         *
         * @param rx            radius along the x axis of the ellipse
         * @param ry            radius along the y axis of the ellipse
         * @param angleDegrees  rotation of the ellipse, in degrees
         * @param largeArc      true for the arc of more than 180 degrees of the two possible
         * @param sweep         true for the arc of increasing angle (clockwise with y down)
         */
        public Builder arcTo(float rx, float ry, float angleDegrees, boolean largeArc, boolean sweep,
                             float x, float y) {
            arc(currentX, currentY, rx, ry, angleDegrees, largeArc, sweep, x, y);
            return this;
        }

        /** Closes the subpath with a line back to its start; ignored when no subpath is open. */
        public Builder close() {
            if (moveNeeded)
                return this;
            add(CLOSE);
            currentX = startX;
            currentY = startY;
            moveNeeded = true;
            return this;
        }

        /** The path of every command so far; {@link VectorPath#EMPTY} when nothing is drawn. */
        public VectorPath build() {
            int commandEnd = commandCount;
            int coordinateEnd = coordinateCount;
            // A move alone at the end draws nothing: dropped
            if (commandEnd > 0 && commands[commandEnd - 1] == MOVE_TO) {
                commandEnd--;
                coordinateEnd -= 2;
            }
            if (commandEnd == 0)
                return EMPTY;
            return new VectorPath(Arrays.copyOf(commands, commandEnd), Arrays.copyOf(coordinates, coordinateEnd));
        }

        private void beginSegment() {
            if (moveNeeded) {
                // The current point is the start of the closed subpath (or 0, 0 before any move)
                add(MOVE_TO);
                addPoint(currentX, currentY);
                startX = currentX;
                startY = currentY;
                moveNeeded = false;
            }
        }

        private void add(byte command) {
            if (commandCount == commands.length)
                commands = Arrays.copyOf(commands, commandCount * 2);
            commands[commandCount++] = command;
        }

        private void addPoint(float x, float y) {
            if (coordinateCount + 2 > coordinates.length)
                coordinates = Arrays.copyOf(coordinates, coordinates.length * 2);
            coordinates[coordinateCount++] = x;
            coordinates[coordinateCount++] = y;
        }

        // Center parameterization of the implementation notes of SVG
        private void arc(float x1, float y1, float rxIn, float ryIn, float angleDegrees,
                         boolean largeArc, boolean sweep, float x2, float y2) {
            if (x1 == x2 && y1 == y2)
                return;
            double rx = Math.abs(rxIn);
            double ry = Math.abs(ryIn);
            if (rx == 0 || ry == 0) {
                lineTo(x2, y2);
                return;
            }
            double phi = Math.toRadians(angleDegrees % 360.0);
            double cos = Math.cos(phi);
            double sin = Math.sin(phi);
            double dx = (x1 - x2) / 2.0;
            double dy = (y1 - y2) / 2.0;
            double x1p = cos * dx + sin * dy;
            double y1p = -sin * dx + cos * dy;

            // Radii too small to join the points: scaled up just enough
            double lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
            if (lambda > 1) {
                double scale = Math.sqrt(lambda);
                rx *= scale;
                ry *= scale;
            }
            double rx2 = rx * rx;
            double ry2 = ry * ry;
            double numerator = rx2 * ry2 - rx2 * y1p * y1p - ry2 * x1p * x1p;
            double denominator = rx2 * y1p * y1p + ry2 * x1p * x1p;
            double coefficient = denominator == 0 ? 0 : Math.sqrt(Math.max(0, numerator / denominator));
            if (largeArc == sweep)
                coefficient = -coefficient;
            double cxp = coefficient * rx * y1p / ry;
            double cyp = -coefficient * ry * x1p / rx;
            double cx = cos * cxp - sin * cyp + (x1 + x2) / 2.0;
            double cy = sin * cxp + cos * cyp + (y1 + y2) / 2.0;

            double theta1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
            double delta = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry);
            if (!sweep && delta > 0)
                delta -= 2 * Math.PI;
            else if (sweep && delta < 0)
                delta += 2 * Math.PI;

            int segments = Math.max(1, (int) Math.ceil(Math.abs(delta) / (Math.PI / 2) - 1e-7));
            double step = delta / segments;
            double k = 4.0 / 3.0 * Math.tan(step / 4);
            double t1 = theta1;
            double startCos = Math.cos(t1), startSin = Math.sin(t1);
            for (int i = 0; i < segments; i++) {
                double t2 = t1 + step;
                double endCos = Math.cos(t2), endSin = Math.sin(t2);
                double c1x = startCos - k * startSin, c1y = startSin + k * startCos;
                double c2x = endCos + k * endSin, c2y = endSin - k * endCos;
                boolean last = i == segments - 1;
                cubicTo(
                        mapX(c1x, c1y, cx, rx, ry, cos, sin), mapY(c1x, c1y, cy, rx, ry, cos, sin),
                        mapX(c2x, c2y, cx, rx, ry, cos, sin), mapY(c2x, c2y, cy, rx, ry, cos, sin),
                        last ? x2 : mapX(endCos, endSin, cx, rx, ry, cos, sin),
                        last ? y2 : mapY(endCos, endSin, cy, rx, ry, cos, sin));
                t1 = t2;
                startCos = endCos;
                startSin = endSin;
            }
        }

        private static float mapX(double x, double y, double cx, double rx, double ry, double cos, double sin) {
            return (float) (cx + rx * cos * x - ry * sin * y);
        }

        private static float mapY(double x, double y, double cy, double rx, double ry, double cos, double sin) {
            return (float) (cy + rx * sin * x + ry * cos * y);
        }

        // Signed angle from u to v
        private static double angle(double ux, double uy, double vx, double vy) {
            return Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
        }
    }
}
