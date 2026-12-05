package io.github.mightycode.mightylib.resources.svg;

// The document of the fallback SVGData: a 16 x 16 black square with a magenta checkerboard of 4 x 4 cells, as the
// fallback texture, read from a text written here
final class FallbackSVG {
    static final int SIZE = 16;
    private static final int CELL = 4;

    private FallbackSVG() {
    }

    static SVGDocument document() {
        StringBuilder cells = new StringBuilder();
        for (int y = 0; y < SIZE; y += CELL) {
            for (int x = (y / CELL) % 2 * CELL; x < SIZE; x += 2 * CELL)
                cells.append('M').append(x).append(' ').append(y).append('h').append(CELL).append('v').append(CELL)
                        .append('h').append(-CELL).append('Z');
        }
        String content = "<svg xmlns='http://www.w3.org/2000/svg' width='" + SIZE + "' height='" + SIZE
                + "' viewBox='0 0 " + SIZE + " " + SIZE + "'><rect width='" + SIZE + "' height='" + SIZE
                + "' fill='black'/><path id='checkerboard' fill='magenta' d='" + cells + "'/></svg>";
        return SVGReader.read(content);
    }
}
