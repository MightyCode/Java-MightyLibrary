package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Zones of ambient light: values checked, anchor read once per drawing, one lighting at a time, drawn by their order
class AmbientLightZone2DTest {
    // The zones in the order they are drawn: the last one wins
    private static List<AmbientLightZone2D> drawn(AmbientLightZoneList list) {
        List<AmbientLightZone2D> zones = new ArrayList<>();
        for (int i = 0, count = list.startDrawing(); i < count; ++i)
            zones.add(list.drawnAt(i));
        return zones;
    }

    @Test
    void valuesAndDefaults() {
        AmbientLightZone2D zone = new AmbientLightZone2D(2f, 3f).setPosition(4f, 5f);
        assertEquals(2f, zone.getWidth());
        assertEquals(3f, zone.getHeight());
        assertEquals(5f, zone.getPosition().y());
        assertEquals(0f, zone.getColor().x, "black");
        assertEquals(0, zone.getOrder());
        assertEquals(0f, zone.getEdgeFadeLeft(), "sharp");
        assertTrue(zone.isEnabled());
        assertFalse(zone.setEnabled(false).isEnabled());
        assertNull(zone.getLighting());

        Color4f given = new Color4f(0.5f, 0.2f, 1f, 1f);
        zone.setColor(given);
        given.x = 0.9f;
        zone.getColor().y = 0.9f;
        assertEquals(0.5f, zone.getColor().x, "a copy, in and out");
        assertEquals(0.2f, zone.getColor().y);
        assertEquals(Light2D.ToLinear(0.5f), zone.linearColor().x());
        assertEquals(1f, zone.linearColor().z(), 1e-6f);

        zone.setEdgeFade(1f, 2f, 3f, 4f);
        assertEquals(1f, zone.getEdgeFadeLeft());
        assertEquals(2f, zone.getEdgeFadeTop());
        assertEquals(3f, zone.getEdgeFadeRight());
        assertEquals(4f, zone.getEdgeFadeBottom());
        zone.setEdgeFade(5f);
        assertEquals(5f, zone.getEdgeFadeLeft());
        assertEquals(5f, zone.getEdgeFadeBottom());
    }

    @Test
    void valuesRefusedAreNotKept() {
        AmbientLightZone2D zone = new AmbientLightZone2D(2f, 3f).setEdgeFade(1f).setRotation(0.5f);
        assertThrows(IllegalArgumentException.class, () -> new AmbientLightZone2D(-1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> zone.setSize(1f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> zone.setSize(Float.POSITIVE_INFINITY, 1f));
        assertThrows(IllegalArgumentException.class, () -> zone.setColor(null));
        assertThrows(IllegalArgumentException.class, () -> zone.setEdgeFade(-1f));
        assertThrows(IllegalArgumentException.class, () -> zone.setEdgeFade(2f, 2f, 2f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> zone.setEdgeFade(Float.POSITIVE_INFINITY, 0f, 0f, 0f));
        assertThrows(IllegalArgumentException.class, () -> zone.setRotation(Float.NaN));
        assertEquals(2f, zone.getWidth());
        assertEquals(1f, zone.getEdgeFadeLeft(), "none of the four changed");
        assertEquals(0.5f, zone.getRotation());
    }

    @Test
    void cornersTurnedAroundItsCenter() {
        AmbientLightZone2D zone = new AmbientLightZone2D(0.7f, 0.3f).setPosition(4.1f, 5.3f);
        float[] corners = new float[8];
        zone.placeForDrawing();
        zone.drawnCorners(corners);
        assertArrayEquals(new float[]{4.1f - 0.35f, 5.3f - 0.15f, 4.1f + 0.35f, 5.3f - 0.15f, 4.1f + 0.35f,
                5.3f + 0.15f, 4.1f - 0.35f, 5.3f + 0.15f}, corners, "not turned: the sides of its box, exactly");
        zone.setRotation((float) Math.PI / 2).drawnCorners(corners);
        assertArrayEquals(new float[]{4.25f, 4.95f, 4.25f, 5.65f, 3.95f, 5.65f, 3.95f, 4.95f}, corners, 1e-5f,
                "the way of an Occluder2D");
    }

    @Test
    void coversThePointsOfItsBoxTurned() {
        AmbientLightZone2D zone = new AmbientLightZone2D(4f, 2f).setPosition(10f, 5f);
        zone.placeForDrawing();
        assertTrue(zone.covers(10f, 5f));
        assertTrue(zone.covers(12f, 6f), "its edges included");
        assertFalse(zone.covers(12.1f, 5f));
        assertFalse(zone.covers(10f, 6.1f));
        zone.setRotation((float) Math.PI / 6);
        // A corner of its box turned by 30 degrees, x going to y: (1.9, 0.9) from its center
        float x = (float) (1.9 * Math.cos(Math.PI / 6) - 0.9 * Math.sin(Math.PI / 6));
        float y = (float) (1.9 * Math.sin(Math.PI / 6) + 0.9 * Math.cos(Math.PI / 6));
        assertTrue(zone.covers(10f + x, 5f + y));
        assertFalse(zone.covers(10f + x, 5f - y), "turned the other way");
    }

    @Test
    void anchorReadOncePerDrawing() {
        int[] reads = {0};
        AmbientLightZone2D zone = new AmbientLightZone2D(1f, 1f).setPosition(9f, 9f)
                .setAnchor((self, out) -> out.set(++reads[0], 2f));
        zone.placeForDrawing();
        assertEquals(1f, zone.getDrawnPosition().x());
        assertEquals(1, reads[0]);
        zone.setAnchor(null).placeForDrawing();
        assertEquals(9f, zone.getDrawnPosition().x(), "its own position without anchor");
    }

    @Test
    void theLargestOrderThenTheLastAddedWins() {
        AmbientLightZoneList list = new AmbientLightZoneList(null);
        AmbientLightZone2D high = new AmbientLightZone2D(1f, 1f).setOrder(3);
        AmbientLightZone2D first = new AmbientLightZone2D(1f, 1f);
        AmbientLightZone2D second = new AmbientLightZone2D(1f, 1f);
        AmbientLightZone2D low = new AmbientLightZone2D(1f, 1f).setOrder(-1);
        for (AmbientLightZone2D zone : List.of(high, first, second, low))
            assertTrue(list.add(zone));
        assertEquals(List.of(low, first, second, high), drawn(list));
        assertEquals(List.of(high, first, second, low), list.zones(), "in the order they were added");

        first.setOrder(5);
        assertEquals(List.of(low, second, high, first), drawn(list), "an order changed while in the lighting");
        first.setOrder(0);
        assertEquals(List.of(low, first, second, high), drawn(list), "still the first added of its order");
    }

    @Test
    void zonesAddedOrRemovedWhileDrawnSeenAtTheNext() {
        AmbientLightZoneList list = new AmbientLightZoneList(null);
        AmbientLightZone2D first = new AmbientLightZone2D(1f, 1f);
        AmbientLightZone2D second = new AmbientLightZone2D(1f, 1f);
        assertTrue(list.add(first));
        assertFalse(list.add(first));
        assertEquals(1, list.startDrawing());

        list.add(second);
        assertSame(first, list.drawnAt(0), "the copy of this drawing");
        list.remove(first);
        assertNull(list.drawnAt(0), "removed: skipped");
        assertEquals(List.of(second), drawn(list));
        assertThrows(UnsupportedOperationException.class, () -> list.zones().add(first));
    }

    @Test
    void oneLightingAtATime() {
        AmbientLightZoneList one = new AmbientLightZoneList(null);
        AmbientLightZoneList other = new AmbientLightZoneList(null);
        AmbientLightZone2D zone = new AmbientLightZone2D(1f, 1f);
        one.add(zone);
        assertThrows(IllegalArgumentException.class, () -> other.add(zone));
        assertThrows(IllegalArgumentException.class, () -> one.add(null));
        assertFalse(other.remove(zone));
        one.clear();
        assertTrue(other.add(zone));
    }

    @Test
    void sortingAllocatesNothing() {
        AmbientLightZoneList list = new AmbientLightZoneList(null);
        AmbientLightZone2D[] zones = new AmbientLightZone2D[20];
        for (int i = 0; i < zones.length; ++i) {
            zones[i] = new AmbientLightZone2D(1f, 1f).setOrder(i * 7 % 5);
            list.add(zones[i]);
        }
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                zones[i % zones.length].setOrder(i % 11);
                list.startDrawing();
            }
        }, 240);
    }
}
