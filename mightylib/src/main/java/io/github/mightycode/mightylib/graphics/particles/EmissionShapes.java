package io.github.mightycode.mightylib.graphics.particles;

import java.util.Objects;
import java.util.Random;

/** The shapes of emission of the engine. Two shapes made with the same values are equal. */
public final class EmissionShapes {
    private static final float TURN = (float) (2 * Math.PI);
    private static final IEmissionShape POINT = new Point();

    private EmissionShapes() {}

    /** Every particle born on the emitter, going anywhere around. */
    public static IEmissionShape point() {
        return POINT;
    }

    /**
     * Particles born anywhere in a disc around the emitter, going away from its center.
     *
     * @throws IllegalArgumentException when the radius is negative or not finite
     */
    public static IEmissionShape circle(float radius) {
        return new Circle(Positive(radius, "radius"));
    }

    /**
     * Particles born anywhere in a rectangle centered on the emitter, going anywhere around.
     *
     * @throws IllegalArgumentException when a size is negative or not finite
     */
    public static IEmissionShape rectangle(float width, float height) {
        return new Rectangle(Positive(width, "width"), Positive(height, "height"));
    }

    /**
     * Particles born anywhere on the segment between two points given from the emitter, going anywhere around.
     *
     * @throws IllegalArgumentException when a coordinate is not finite
     */
    public static IEmissionShape line(float fromX, float fromY, float toX, float toY) {
        if (!Float.isFinite(fromX) || !Float.isFinite(fromY) || !Float.isFinite(toX) || !Float.isFinite(toY))
            throw new IllegalArgumentException("finite ends of a line expected, got " + fromX + ", " + fromY + ", "
                    + toX + ", " + toY);
        return new Line(fromX, fromY, toX, toY);
    }

    private static float Positive(float value, String what) {
        if (!(value >= 0) || Float.isInfinite(value))
            throw new IllegalArgumentException("a " + what + " of 0 or more expected, got " + value);
        return value;
    }

    private static final class Point implements IEmissionShape {
        @Override
        public void emit(Random random, EmissionPoint point) {
            point.set(0, 0, random.nextFloat() * TURN);
        }

        @Override
        public String toString() {
            return "point";
        }
    }

    private static final class Circle implements IEmissionShape {
        private final float radius;

        private Circle(float radius) {
            this.radius = radius;
        }

        @Override
        public void emit(Random random, EmissionPoint point) {
            float angle = random.nextFloat() * TURN;
            // The square root spreads the births evenly over the area
            float distance = radius * (float) Math.sqrt(random.nextFloat());
            point.set((float) Math.cos(angle) * distance, (float) Math.sin(angle) * distance, angle);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Circle && Float.compare(((Circle) other).radius, radius) == 0;
        }

        @Override
        public int hashCode() {
            return Float.hashCode(radius);
        }

        @Override
        public String toString() {
            return "circle(" + radius + ")";
        }
    }

    private static final class Rectangle implements IEmissionShape {
        private final float width;
        private final float height;

        private Rectangle(float width, float height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void emit(Random random, EmissionPoint point) {
            float x = (random.nextFloat() - 0.5f) * width;
            float y = (random.nextFloat() - 0.5f) * height;
            point.set(x, y, random.nextFloat() * TURN);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Rectangle))
                return false;
            Rectangle rectangle = (Rectangle) other;
            return Float.compare(rectangle.width, width) == 0 && Float.compare(rectangle.height, height) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(width, height);
        }

        @Override
        public String toString() {
            return "rectangle(" + width + ", " + height + ")";
        }
    }

    private static final class Line implements IEmissionShape {
        private final float fromX;
        private final float fromY;
        private final float toX;
        private final float toY;

        private Line(float fromX, float fromY, float toX, float toY) {
            this.fromX = fromX;
            this.fromY = fromY;
            this.toX = toX;
            this.toY = toY;
        }

        @Override
        public void emit(Random random, EmissionPoint point) {
            float amount = random.nextFloat();
            point.set(fromX + (toX - fromX) * amount, fromY + (toY - fromY) * amount, random.nextFloat() * TURN);
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Line))
                return false;
            Line line = (Line) other;
            return Float.compare(line.fromX, fromX) == 0 && Float.compare(line.fromY, fromY) == 0
                    && Float.compare(line.toX, toX) == 0 && Float.compare(line.toY, toY) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(fromX, fromY, toX, toY);
        }

        @Override
        public String toString() {
            return "line(" + fromX + ", " + fromY + ", " + toX + ", " + toY + ")";
        }
    }
}
