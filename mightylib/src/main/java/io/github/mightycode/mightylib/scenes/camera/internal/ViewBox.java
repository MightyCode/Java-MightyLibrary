package io.github.mightycode.mightylib.scenes.camera.internal;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;

/*
 * The box of the world a camera shows, in world units, without GL: read from its matrices, so of the view drawn now
 * (between two ticks included) and of whatever a camera of a game writes in them (Camera2D.writeView). For a turned
 * camera, the bounding box of its view turned back. What a system draws by its box is culled with it (the lights, the
 * cutout zones); the 2D batch culls its draws with the same OfClip.
 */
public final class ViewBox {
    private final Matrix4f clip = new Matrix4f();
    private final Vector2f center = new Vector2f();
    // minX, minY, maxX, maxY
    private final float[] box = new float[4];
    private final float[] inverse = new float[4];

    // The view drawn now by the camera
    public void viewOf(Camera2D camera) {
        clip.set((Matrix4fc) camera.getProjection().getObject()).mul((Matrix4fc) camera.getView().getObject());
        if (OfClip(clip, 0f, box, inverse, 0))
            return;

        // Matrices of a game that are not flat ones (a perspective): the size of the view around its center
        camera.getDrawnViewCenter(center);
        float halfWidth = camera.getViewWidth() * 0.5f;
        float halfHeight = camera.getViewHeight() * 0.5f;
        box[0] = center.x - halfWidth;
        box[1] = center.y - halfHeight;
        box[2] = center.x + halfWidth;
        box[3] = center.y + halfHeight;
    }

    /*
     * The box of the clip space (-1..1) in world units, for draws at z 0: written at box[at..at + 3] (minX, minY,
     * maxX, maxY), made wider by slack times its largest coordinates (the rounding of floats), and the linear part of
     * the inverse transform at inverse[at..at + 3]. False, nothing written, when clip is not an invertible affine 2D
     * transform (a perspective, a flat scale).
     */
    public static boolean OfClip(Matrix4fc clip, float slack, float[] box, float[] inverse, int at) {
        if (clip.m03() != 0f || clip.m13() != 0f || clip.m23() != 0f || clip.m33() != 1f)
            return false;

        // clip = A * world + t, A = [a c; b d] (columns: world x, world y)
        float a = clip.m00(), b = clip.m01(), c = clip.m10(), d = clip.m11();
        float tx = clip.m30(), ty = clip.m31();
        float determinant = a * d - b * c;
        if (determinant == 0f || !Float.isFinite(determinant))
            return false;

        // world = A^-1 * (clip - t), A^-1 = [p q; r s]
        float p = d / determinant, q = -c / determinant, r = -b / determinant, s = a / determinant;
        float centerX = -(p * tx + q * ty), centerY = -(r * tx + s * ty);
        // Half extents of the image of the square -1..1: the sum of the absolute columns
        float halfX = Math.abs(p) + Math.abs(q), halfY = Math.abs(r) + Math.abs(s);
        if (!Float.isFinite(centerX) || !Float.isFinite(centerY) || !Float.isFinite(halfX) || !Float.isFinite(halfY))
            return false;

        float slackX = slack * (Math.abs(centerX) + halfX), slackY = slack * (Math.abs(centerY) + halfY);
        box[at] = centerX - halfX - slackX;
        box[at + 1] = centerY - halfY - slackY;
        box[at + 2] = centerX + halfX + slackX;
        box[at + 3] = centerY + halfY + slackY;
        inverse[at] = p;
        inverse[at + 1] = q;
        inverse[at + 2] = r;
        inverse[at + 3] = s;
        return true;
    }

    // Whether a box in world units touches the view made larger by margin units on each side
    public boolean touches(float boxMinX, float boxMinY, float boxMaxX, float boxMaxY, float margin) {
        return boxMaxX >= box[0] - margin && boxMinX <= box[2] + margin
                && boxMaxY >= box[1] - margin && boxMinY <= box[3] + margin;
    }

    public float minX() {
        return box[0];
    }

    public float minY() {
        return box[1];
    }

    public float maxX() {
        return box[2];
    }

    public float maxY() {
        return box[3];
    }
}
