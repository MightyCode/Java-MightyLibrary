package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.joml.Vector2fc;

// A box turned around its center, in world units (the occluders, the zones of ambient light)
final class TurnedBox {
    private TurnedBox() {}

    // Its four corners, x then y, from its top left one and clockwise when it is not turned; without a turn, the sides
    // of the box exactly
    static void Corners(Vector2fc center, float width, float height, float rotation, float[] out) {
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        float cos = rotation == 0f ? 1f : (float) Math.cos(rotation);
        float sin = rotation == 0f ? 0f : (float) Math.sin(rotation);
        for (int i = 0; i < 4; ++i) {
            float x = i == 0 || i == 3 ? -halfWidth : halfWidth;
            float y = i < 2 ? -halfHeight : halfHeight;
            out[i * 2] = center.x() + (x * cos - y * sin);
            out[i * 2 + 1] = center.y() + (x * sin + y * cos);
        }
    }

    // Whether the point is in it, its edges included
    static boolean Contains(Vector2fc center, float width, float height, float rotation, float x, float y) {
        float cos = rotation == 0f ? 1f : (float) Math.cos(rotation);
        float sin = rotation == 0f ? 0f : (float) Math.sin(rotation);
        float fromX = x - center.x();
        float fromY = y - center.y();
        return Math.abs(fromX * cos + fromY * sin) <= width * 0.5f
                && Math.abs(fromY * cos - fromX * sin) <= height * 0.5f;
    }
}
