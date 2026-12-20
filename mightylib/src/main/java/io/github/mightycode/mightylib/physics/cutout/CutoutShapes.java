package io.github.mightycode.mightylib.physics.cutout;

/**
 * The shapes of the engine for a {@link CutoutZone2D}: a circle and a rectangle, centered on the position of the
 * zone.
 */
public final class CutoutShapes {
    /** The largest radius of a circle, in pixels: its width {@code 2 * radius} is an {@code int}. */
    public static final int MAX_RADIUS = Integer.MAX_VALUE / 2;

    private CutoutShapes() {
    }

    /**
     * A circle centered on the corner of pixels at the position of the zone, {@code 2 * radius} pixels wide and high,
     * symmetric: the pixel {@code (px, py)} is inside when {@code (2 px + 1)² + (2 py + 1)² <= (2 radius)²}
     * (relative to the position). Shrunk by an inset, it is the circle of the radius minus the inset.
     * @param radius in pixels, from 1 to {@link #MAX_RADIUS}
     * @throws IllegalArgumentException for a radius out of these bounds
     */
    public static ICutoutShape2D circle(int radius) {
        if (radius < 1 || radius > MAX_RADIUS)
            throw new IllegalArgumentException("The radius of a circle is from 1 to " + MAX_RADIUS + " pixels, got "
                    + radius);
        return new Circle(radius);
    }

    /**
     * A rectangle of {@code width} by {@code height} pixels centered on the position of the zone: it starts
     * {@code width / 2} pixels to its left and {@code height / 2} pixels above it (halves rounded down).
     * @throws IllegalArgumentException for a side below 1
     */
    public static ICutoutShape2D rectangle(int width, int height) {
        if (width < 1 || height < 1)
            throw new IllegalArgumentException("A rectangle is at least one pixel wide and high, got " + width + " x "
                    + height);
        return new Rectangle(width, height);
    }

    /** The radius in pixels of a circle of {@link #circle}, 0 for another shape. */
    public static int radiusOf(ICutoutShape2D shape) {
        return shape instanceof Circle ? ((Circle) shape).radius : 0;
    }

    private static final class Circle implements ICutoutShape2D {
        private final int radius;

        private Circle(int radius) {
            this.radius = radius;
        }

        @Override
        public void bounds(int[] out) {
            out[0] = -radius;
            out[1] = -radius;
            out[2] = 2 * radius;
            out[3] = 2 * radius;
        }

        @Override
        public boolean rowSpan(int row, int inset, int[] out) {
            long shrunk = (long) radius - Math.max(0, inset);
            // Rows outside its height first: the squares below stay within a long
            if (shrunk <= 0 || row < -shrunk || row >= shrunk)
                return false;

            // (2 px + 1)² <= (2 r)² - (2 row + 1)²: the largest k with (2 k + 1)² <= room gives -k - 1 .. k
            long across = 2L * row + 1;
            long room = 4 * shrunk * shrunk - across * across;
            if (room < 1)
                return false;

            long root = (long) Math.sqrt((double) room);
            while (root * root > room)
                --root;
            while ((root + 1) * (root + 1) <= room)
                ++root;
            int half = (int) ((root - 1) / 2);
            out[0] = -half - 1;
            out[1] = half;
            return true;
        }

        @Override
        public String toString() {
            return "circle " + radius;
        }
    }

    private static final class Rectangle implements ICutoutShape2D {
        private final int width;
        private final int height;

        private Rectangle(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void bounds(int[] out) {
            out[0] = -(width / 2);
            out[1] = -(height / 2);
            out[2] = width;
            out[3] = height;
        }

        @Override
        public boolean rowSpan(int row, int inset, int[] out) {
            int shrink = Math.max(0, inset);
            int top = -(height / 2);
            if (row < top + shrink || row > top + height - 1 - shrink)
                return false;

            int left = -(width / 2);
            int first = left + shrink;
            int last = left + width - 1 - shrink;
            if (first > last)
                return false;

            out[0] = first;
            out[1] = last;
            return true;
        }

        @Override
        public String toString() {
            return "rectangle " + width + " x " + height;
        }
    }
}
