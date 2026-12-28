package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Occluders: values checked, anchor read once per drawing, the list drawn from a copy, one lighting at a time
class Occluder2DTest {
    @Test
    void sizeAndState() {
        Occluder2D occluder = new Occluder2D(2f, 3f).setPosition(4f, 5f);
        assertEquals(2f, occluder.getWidth());
        assertEquals(3f, occluder.getHeight());
        assertEquals(4f, occluder.getPosition().x());
        assertTrue(occluder.isEnabled());
        assertFalse(occluder.setEnabled(false).isEnabled());
        assertNull(occluder.getLighting());
        assertThrows(IllegalArgumentException.class, () -> occluder.setSize(-1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> occluder.setSize(1f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new Occluder2D(Float.POSITIVE_INFINITY, 1f));
    }

    @Test
    void turnedAroundItsCenter() {
        Occluder2D occluder = new Occluder2D(0.7f, 0.3f).setPosition(4.1f, 5.3f);
        assertEquals(0f, occluder.getRotation());
        float[] corners = new float[8];
        occluder.placeForDrawing();
        occluder.drawnCorners(corners);
        assertArrayEquals(new float[]{4.1f - 0.35f, 5.3f - 0.15f, 4.1f + 0.35f, 5.3f - 0.15f, 4.1f + 0.35f,
                5.3f + 0.15f, 4.1f - 0.35f, 5.3f + 0.15f}, corners, "not turned: the sides of its box, exactly");

        // A quarter turn: x goes to y (the way of a PointLight2D)
        assertEquals((float) Math.PI / 2, occluder.setRotation((float) Math.PI / 2).getRotation());
        occluder.drawnCorners(corners);
        assertArrayEquals(new float[]{4.25f, 4.95f, 4.25f, 5.65f, 3.95f, 5.65f, 3.95f, 4.95f}, corners, 1e-5f);

        assertThrows(IllegalArgumentException.class, () -> occluder.setRotation(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> occluder.setRotation(Float.NEGATIVE_INFINITY));
        assertEquals((float) Math.PI / 2, occluder.getRotation(), "kept");
    }

    @Test
    void anchorReadOncePerDrawing() {
        int[] reads = {0};
        Occluder2D occluder = new Occluder2D(1f, 1f).setPosition(9f, 9f)
                .setAnchor((self, out) -> out.set(++reads[0], 2f));
        occluder.placeForDrawing();
        assertEquals(1, reads[0]);
        assertEquals(1f, occluder.getDrawnPosition().x());
        assertEquals(1f, occluder.getDrawnPosition().x());
        assertEquals(1, reads[0], "not read again outside a drawing");
        occluder.placeForDrawing();
        assertEquals(2, reads[0], "read again at the next drawing");
        assertEquals(2f, occluder.getDrawnPosition().x());

        occluder.setAnchor(null);
        occluder.placeForDrawing();
        assertEquals(9f, occluder.getDrawnPosition().x(), "its own position without anchor");
    }

    @Test
    void occludersAddedOrRemovedWhileDrawnSeenAtTheNext() {
        OccluderList list = new OccluderList(null);
        Occluder2D first = new Occluder2D(1f, 1f);
        Occluder2D second = new Occluder2D(1f, 1f);
        assertTrue(list.add(first));
        assertFalse(list.add(first));
        assertEquals(1, list.startDrawing());

        list.add(second);
        assertSame(first, list.drawnAt(0), "the copy of this drawing");
        list.remove(first);
        assertNull(list.drawnAt(0), "removed: skipped");
        assertEquals(1, list.startDrawing());
        assertSame(second, list.drawnAt(0));
        assertEquals(1, list.occluders().size());
        assertThrows(UnsupportedOperationException.class, () -> list.occluders().add(first));
    }

    @Test
    void oneLightingAtATime() {
        OccluderList one = new OccluderList(null);
        OccluderList other = new OccluderList(null);
        Occluder2D occluder = new Occluder2D(1f, 1f);
        one.add(occluder);
        assertThrows(IllegalArgumentException.class, () -> other.add(occluder));
        assertThrows(IllegalArgumentException.class, () -> one.add(null));
        assertFalse(other.remove(occluder));
        one.clear();
        assertTrue(other.add(occluder));
    }
}
