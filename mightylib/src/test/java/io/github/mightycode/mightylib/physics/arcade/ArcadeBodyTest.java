package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArcadeBodyTest {
    @Test
    void positionRoundedToTheNearestPixelWithItsRemainder() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        ArcadeBody body = world.createActor(1.5f, 0.25f, 1, 1);
        assertEquals(24, body.pixelX());
        assertEquals(4, body.pixelY());
        assertEquals(0, body.remainderX());

        body.setPosition(1.03125f, 0.53125f); // 16.5 and 8.5 pixels
        assertEquals(17, body.pixelX());
        assertEquals(-0.5f, body.remainderX());
        assertEquals(9, body.pixelY());
        assertEquals(1.03125f, body.x(), 1e-6);
        assertEquals(0.53125f, body.y(), 1e-6);

        body.setPosition(-0.1f, 0);
        assertEquals(-2, body.pixelX());
        assertEquals(-0.1f, body.x(), 1e-6);

        assertThrows(IllegalArgumentException.class, () -> body.setPosition(Float.NaN, 0));
        assertThrows(IllegalArgumentException.class, () -> body.setPosition(0, Float.POSITIVE_INFINITY));
    }

    @Test
    void sizeRoundedToTheNearestPixelAtLeastOne() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        ArcadeBody body = world.createActor(0, 0, 0.5f, 0.75f);
        assertEquals(8, body.pixelWidth());
        assertEquals(12, body.pixelHeight());
        assertEquals(0.5f, body.width());
        assertEquals(0.75f, body.height());

        body.setSize(1 / 32f, 0.1f); // 0.5 and 1.6 pixels
        assertEquals(1, body.pixelWidth());
        assertEquals(2, body.pixelHeight());

        assertThrows(IllegalArgumentException.class, () -> body.setSize(0.01f, 1));
        assertThrows(IllegalArgumentException.class, () -> body.setSize(1, 0));
        assertThrows(IllegalArgumentException.class, () -> body.setSize(1, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> world.createActor(0, 0, 0, 1));
    }

    @Test
    void pixelsPerUnitFixedOnceABodyExists() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        assertEquals(1, world.pixelsPerUnit());
        assertThrows(IllegalArgumentException.class, () -> world.setPixelsPerUnit(0));
        assertThrows(IllegalArgumentException.class, () -> world.setPixelsPerUnit(Float.NaN));
        world.setPixelsPerUnit(16);
        world.createActor(0, 0, 1, 1);
        assertThrows(IllegalStateException.class, () -> world.setPixelsPerUnit(8));
    }

    @Test
    void settings() {
        ArcadeBody body = new ArcadeWorld2D().createActor(0, 0, 1, 1);
        assertEquals(EArcadeRole.ACTOR, body.role());
        assertTrue(body.isInWorld());
        assertEquals(1, body.gravityScale());
        assertEquals(0, body.restitution());
        assertNull(body.userData());

        Object entity = new Object();
        body.setGravityScale(0.5f).setRestitution(0.8f, 3).setUserData(entity);
        assertEquals(0.5f, body.gravityScale());
        assertEquals(0.8f, body.restitution());
        assertEquals(3, body.bounceThreshold());
        assertSame(entity, body.userData());

        assertThrows(IllegalArgumentException.class, () -> body.setRestitution(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> body.setRestitution(0.5f, -1));
    }
}
