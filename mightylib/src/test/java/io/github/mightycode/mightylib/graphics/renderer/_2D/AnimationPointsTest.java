package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.FrameData;
import io.github.mightycode.mightylib.resources.animation.internal.FramePlacement;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.joml.Vector4i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The points and boxes of a frame in units of the world, without GL (Animation2DRenderer.point and box): flips,
// scale, pixels per unit
class AnimationPointsTest {
    private static final float EPSILON = 1e-6f;

    // A frame of 16 x 32 pixels, origin (8, 32): hand (6, -10), hurt (-5, -16, 10, 16)
    private static final AnimationClip CLIP = AnimationClip.builder("attack").frame(0, 0, 16, 32, 0.1f)
            .origin(8, 32).point("hand", 6, -10).box("hurt", -5, -16, 10, 16)
            .frame(16, 0, 16, 32, 0.1f).build();
    private static final FrameData FRAME = CLIP.frame(0);
    private static final int HAND = CLIP.pointIndex("hand");
    private static final int HURT = CLIP.boxIndex("hurt");

    private static Vector2f point(float scale, float unit, boolean horizontalFlip, boolean verticalFlip) {
        Vector2f out = new Vector2f();
        assertTrue(FramePlacement.PointOf(FRAME, HAND, 100f, 50f, scale, scale, unit, horizontalFlip,
                verticalFlip, out));
        return out;
    }

    private static Vector4f box(float scale, float unit, boolean horizontalFlip, boolean verticalFlip) {
        Vector4f out = new Vector4f();
        assertTrue(FramePlacement.BoxOf(FRAME, HURT, 100f, 50f, scale, scale, unit, horizontalFlip,
                verticalFlip, new Vector4i(), out));
        return out;
    }

    @Test
    void aPointIsFromThePositionOfTheOrigin() {
        assertEquals(new Vector2f(106f, 40f), point(1f, 1f, false, false));
    }

    @Test
    void theFlipsMirrorAPointAroundTheOrigin() {
        assertEquals(new Vector2f(94f, 40f), point(1f, 1f, true, false));
        assertEquals(new Vector2f(106f, 60f), point(1f, 1f, false, true));
        assertEquals(new Vector2f(94f, 60f), point(1f, 1f, true, true));
    }

    @Test
    void theScaleAndThePixelsPerUnitApply() {
        // PPU 16: 6 pixels = 0.375 unit; PPU 32: half
        Vector2f ppu16 = point(1f, 1f / 16, false, false);
        assertEquals(100.375f, ppu16.x, EPSILON);
        assertEquals(50f - 10f / 16, ppu16.y, EPSILON);
        Vector2f ppu32 = point(1f, 1f / 32, false, false);
        assertEquals(100.1875f, ppu32.x, EPSILON);
        Vector2f scaled = point(2f, 1f / 16, true, false);
        assertEquals(100f - 0.75f, scaled.x, EPSILON);
    }

    @Test
    void aBoxIsItsCornerAndSize() {
        assertEquals(new Vector4f(95f, 34f, 10f, 16f), box(1f, 1f, false, false));
        Vector4f units = box(2f, 1f / 16, false, false);
        assertEquals(100f - 10f / 16, units.x, EPSILON);
        assertEquals(50f - 2f, units.y, EPSILON);
        assertEquals(20f / 16, units.z, EPSILON);
        assertEquals(2f, units.w, EPSILON);
    }

    // A flipped box is the rectangle mirrored around the origin: same size
    @Test
    void aFlippedBoxIsMirroredAroundTheOrigin() {
        assertEquals(new Vector4f(95f, 34f, 10f, 16f), box(1f, 1f, true, false), "a centered box is unchanged");
        AnimationClip offCenter = AnimationClip.builder("hit").frame(0, 0, 16, 16, 0.1f).box("hit", 2, -6, 8, 4)
                .build();
        Vector4f out = new Vector4f();
        assertTrue(FramePlacement.BoxOf(offCenter.frame(0), 0, 0f, 0f, 1f, 1f, 1f, true, true, new Vector4i(),
                out));
        assertEquals(new Vector4f(-10f, 2f, 8f, 4f), out);
    }

    @Test
    void aFrameWithoutThePointOrTheBoxLeavesOutUnchanged() {
        FrameData second = CLIP.frame(1);
        Vector2f point = new Vector2f(7f, 7f);
        assertFalse(FramePlacement.PointOf(second, HAND, 0f, 0f, 1f, 1f, 1f, false, false, point));
        assertEquals(new Vector2f(7f, 7f), point);
        Vector4f box = new Vector4f(1f);
        assertFalse(FramePlacement.BoxOf(second, HURT, 0f, 0f, 1f, 1f, 1f, false, false, new Vector4i(), box));
        assertEquals(new Vector4f(1f), box);
        assertFalse(FramePlacement.PointOf(FRAME, -1, 0f, 0f, 1f, 1f, 1f, false, false, point), "no such name");
    }
}
