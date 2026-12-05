package io.github.mightycode.mightylib.resources.svg;

import java.util.Arrays;

// Builds an SVGPath in absolute coordinates: tracks the current point and the start of the subpath, adds the move
// that a command after a close implies, keeps only the last of several moves in a row
final class SVGPathBuilder {
    private byte[] commands = new byte[16];
    private float[] coordinates = new float[64];
    private int commandCount;
    private int coordinateCount;

    private float currentX, currentY;
    private float startX, startY;
    // A drawing command after a close starts a new subpath at the start of the closed one
    private boolean moveNeeded = true;

    float currentX() {
        return currentX;
    }

    float currentY() {
        return currentY;
    }

    int coordinateCount() {
        return coordinateCount;
    }

    boolean isEmpty() {
        return commandCount == 0;
    }

    void moveTo(float x, float y) {
        if (commandCount > 0 && commands[commandCount - 1] == SVGPath.MOVE_TO) {
            coordinates[coordinateCount - 2] = x;
            coordinates[coordinateCount - 1] = y;
        } else {
            add(SVGPath.MOVE_TO);
            addPoint(x, y);
        }
        currentX = startX = x;
        currentY = startY = y;
        moveNeeded = false;
    }

    void lineTo(float x, float y) {
        beginSegment();
        add(SVGPath.LINE_TO);
        addPoint(x, y);
        currentX = x;
        currentY = y;
    }

    void quadTo(float x1, float y1, float x, float y) {
        beginSegment();
        add(SVGPath.QUAD_TO);
        addPoint(x1, y1);
        addPoint(x, y);
        currentX = x;
        currentY = y;
    }

    void cubicTo(float x1, float y1, float x2, float y2, float x, float y) {
        beginSegment();
        add(SVGPath.CUBIC_TO);
        addPoint(x1, y1);
        addPoint(x2, y2);
        addPoint(x, y);
        currentX = x;
        currentY = y;
    }

    void close() {
        if (moveNeeded)
            return;
        add(SVGPath.CLOSE);
        currentX = startX;
        currentY = startY;
        moveNeeded = true;
    }

    private void beginSegment() {
        if (moveNeeded) {
            // The current point is the start of the closed subpath (or 0, 0 before any move)
            add(SVGPath.MOVE_TO);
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

    // A move alone at the end draws nothing: dropped
    SVGPath build() {
        int commandEnd = commandCount;
        int coordinateEnd = coordinateCount;
        if (commandEnd > 0 && commands[commandEnd - 1] == SVGPath.MOVE_TO) {
            commandEnd--;
            coordinateEnd -= 2;
        }
        if (commandEnd == 0)
            return SVGPath.EMPTY;
        return new SVGPath(Arrays.copyOf(commands, commandEnd), Arrays.copyOf(coordinates, coordinateEnd));
    }
}
