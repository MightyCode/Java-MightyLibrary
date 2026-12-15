package io.github.mightycode.mightylib.resources.animation.internal;

import io.github.mightycode.mightylib.resources.animation.FrameData;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.joml.Vector4i;

// The points and boxes of a frame placed in the world: one calculation for the renderer of the animations and for
// the animation component of an entity without renderer
public final class FramePlacement {
    private FramePlacement() {}

    // A point of a frame (pixels from its origin, y downwards) placed at x, y, in units
    public static boolean PointOf(FrameData frame, int index, float x, float y, float scaleX, float scaleY, float unit,
                                  boolean horizontalFlip, boolean verticalFlip, Vector2f out) {
        if (!frame.hasPoint(index))
            return false;

        float px = frame.pointX(index), py = frame.pointY(index);
        out.set(x + (horizontalFlip ? -px : px) * scaleX * unit, y + (verticalFlip ? -py : py) * scaleY * unit);
        return true;
    }

    // A box of a frame (pixels from its origin) placed at x, y, in units, mirrored around the origin by the flips
    public static boolean BoxOf(FrameData frame, int index, float x, float y, float scaleX, float scaleY, float unit,
                                boolean horizontalFlip, boolean verticalFlip, Vector4i work, Vector4f out) {
        if (!frame.hasBox(index))
            return false;

        Vector4i box = frame.box(index, work);
        float left = horizontalFlip ? -(box.x + box.z) : box.x;
        float top = verticalFlip ? -(box.y + box.w) : box.y;
        out.set(x + left * scaleX * unit, y + top * scaleY * unit, box.z * scaleX * unit, box.w * scaleY * unit);
        return true;
    }
}
