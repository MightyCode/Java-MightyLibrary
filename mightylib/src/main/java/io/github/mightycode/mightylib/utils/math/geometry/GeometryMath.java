package io.github.mightycode.mightylib.utils.math.geometry;

import org.joml.Vector2f;

/**
 * Geometry in 2D: cross products and convex corners (polygons are filled by graphics.path.PathTessellator).
 */
public final class GeometryMath {
    public static float CrossProductLength(float Ax, float Ay, float Bx,
                                           float By, float Cx, float Cy) {
        // Get the vectors' coordinates.
        float BAx = Ax - Bx;
        float BAy = Ay - By;
        float BCx = Cx - Bx;
        float BCy = Cy - By;

        // Calculate the Z coordinate of the cross product.
        return (BAx * BCy - BAy * BCx);
    }

    public static float CrossProductLength(Vector2f A, Vector2f B, Vector2f C) {
        return CrossProductLength(A.x, A.y, B.x, B.y, C.x, C.y);
    }

    public static boolean IsConvex(Vector2f A, Vector2f B, Vector2f C) {
        return CrossProductLength(A, B, C) < 0;
    }

    public static boolean IsConvex(float Ax, float Ay, float Bx, float By, float Cx, float Cy) {
        return CrossProductLength(Ax, Ay, Bx, By, Cx, Cy) < 0;
    }
}
