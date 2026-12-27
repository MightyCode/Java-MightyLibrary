package io.github.mightycode.mightylibdemo.scenes.greenhouse;

/** How big the beds of Greenhouse2D are drawn, whole multiples of their image: the bigger, the fewer beside each other. */
public enum EBedSize {
    SMALL(48),
    LARGE(96);

    /** The width of a line of beds, whatever their size. */
    static final int LINE = 960;

    private final int side;

    EBedSize(int side) { this.side = side; }

    /** In virtual pixels. */
    public int side() { return side; }

    /** The beds beside each other. */
    public int columns() { return LINE / side; }
}
