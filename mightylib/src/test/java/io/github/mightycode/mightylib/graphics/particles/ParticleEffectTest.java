package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.FloatRange;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The description of an effect: what its builders refuse, its follow-ups, its shapes. */
class ParticleEffectTest {
    private static ParticleEmitter.Builder burst() {
        return ParticleEmitter.builder().burst(1);
    }

    private static void refused(Runnable build, String expected) {
        IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class, build::run);
        assertTrue(refusal.getMessage().contains(expected), refusal.getMessage());
    }

    @Test
    void anEmitterKeepsWhatItsBuilderWasGiven() {
        ParticleEmitter emitter = ParticleEmitter.builder().burst(3, 5).rate(12).regular().duration(0.5f)
                .warmUp(2).shape(EmissionShapes.circle(4)).lifetime(1, 3).speed(20, 60).direction(-2, -1).gravity(1, 400)
                .drag(0.5f).size(1, 2).scale(FloatCurve.linear(1, 0)).color(new Vector4f(1, 0, 0, 1))
                .alpha(FloatCurve.linear(1, 0)).rotation(0, 1).spin(-1, 1).texture("effects").region(0, 0, 4, 4)
                .region(4, 0, 4, 8).blend(EBlendMode.ADDITIVE).layer(1).space(EParticleSpace.FRAME).capacity(64)
                .whenFull(EWhenFull.REPLACE_OLDEST).collision(EParticleCollision.BOUNCE).bounce(0.8f).then("next")
                .build();
        assertEquals(5, emitter.burst().max());
        assertEquals(12, emitter.rate());
        assertTrue(emitter.isRegular());
        assertEquals(0.5f, emitter.duration());
        assertEquals(2, emitter.warmUp());
        assertEquals(EmissionShapes.circle(4), emitter.shape());
        assertEquals(3, emitter.lifetime().max());
        assertEquals(FloatRange.of(1), emitter.gravityX());
        assertEquals(FloatRange.of(400), emitter.gravityY());
        assertEquals(2, emitter.regionCount());
        assertEquals(4, emitter.regionX(1));
        assertEquals(0, emitter.regionY(1));
        assertEquals(4, emitter.regionWidth(1));
        assertEquals(8, emitter.regionHeight(1));
        assertEquals("effects", emitter.texture());
        assertNull(emitter.animation());
        assertEquals(EBlendMode.ADDITIVE, emitter.blend());
        assertEquals(64, emitter.capacity());
        assertEquals("next", emitter.then());
        assertTrue(emitter.behaviors().isEmpty());
    }

    @Test
    void theDefaultsOfAnEmitter() {
        ParticleEmitter emitter = burst().build();
        assertEquals(Float.POSITIVE_INFINITY, emitter.duration());
        assertFalse(emitter.isRegular());
        assertEquals(EmissionShapes.point(), emitter.shape());
        assertEquals(1, emitter.lifetime().min());
        assertNull(emitter.direction());
        assertNull(emitter.size());
        assertEquals(EBlendMode.ALPHA, emitter.blend());
        assertEquals(EParticleSpace.WORLD, emitter.space());
        assertEquals(EWhenFull.REFUSE, emitter.whenFull());
        assertEquals(EParticleCollision.NONE, emitter.collision());
        assertEquals(256, emitter.capacity());
        assertNull(burst().infiniteLifetime().build().lifetime());
    }

    @Test
    void twoEmittersOfTheSameValuesAreEqual() {
        ParticleEmitter first = burst().texture("t").region(0, 0, 4, 4).shape(EmissionShapes.rectangle(2, 3)).build();
        ParticleEmitter second = burst().texture("t").region(0, 0, 4, 4).shape(EmissionShapes.rectangle(2, 3)).build();
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, burst().texture("t").region(0, 0, 4, 5).shape(EmissionShapes.rectangle(2, 3)).build());
        assertNotEquals(first, burst().texture("t").region(0, 0, 4, 4).build());
    }

    @Test
    void anEmitterBuilderRefusesEachBadValue() {
        refused(() -> ParticleEmitter.builder().build(), "a burst or a rate");
        refused(() -> burst().capacity(0), "capacity");
        refused(() -> burst().burst(-1), "burst");
        refused(() -> burst().rate(-1), "rate");
        refused(() -> burst().rate(Float.NaN), "rate");
        refused(() -> burst().duration(0), "duration");
        refused(() -> burst().warmUp(11), "warm-up");
        refused(() -> burst().warmUp(-1), "warm-up");
        refused(() -> burst().lifetime(0), "lifetime");
        refused(() -> burst().lifetime(2, 1), "range");
        refused(() -> burst().gravity(Float.NaN, 0), "gravity");
        refused(() -> burst().drag(-1), "drag");
        refused(() -> burst().size(-1), "size");
        refused(() -> burst().texture(""), "texture");
        refused(() -> burst().region(0, 0, 0, 4), "region");
        refused(() -> burst().region(-1, 0, 4, 4), "region");
        refused(() -> burst().animation("set", ""), "clip");
        refused(() -> burst().blend(EBlendMode.MULTIPLY), "ALPHA or ADDITIVE");
        refused(() -> burst().bounce(2), "bounce");
        refused(() -> burst().then(""), "emitter");
        refused(() -> burst().texture("a").animation("b", "c").build(), "not both");
        refused(() -> burst().region(0, 0, 4, 4).build(), "regions without");
        refused(() -> burst().direction(0, 10).build(), "full turn");
        assertThrows(NullPointerException.class, () -> burst().shape(null));
        assertThrows(NullPointerException.class, () -> burst().behavior(null));
    }

    @Test
    void anEffectKnowsItsFollowUps() {
        ParticleEffect effect = ParticleEffect.builder()
                .emitter("drop", burst().then("splash"))
                .emitter("splash", burst().then("mist"))
                .emitter("mist", burst())
                .emitter("ember", ParticleEmitter.builder().rate(3))
                .build();
        assertEquals(List.of("drop", "splash", "mist", "ember"), effect.names());
        assertEquals(4, effect.emitterCount());
        assertFalse(effect.isFollowUp(0));
        assertTrue(effect.isFollowUp(1));
        assertTrue(effect.isFollowUp(2));
        assertFalse(effect.isFollowUp(3));
        assertEquals(1, effect.then(0));
        assertEquals(-1, effect.then(2));
        assertEquals(3, effect.indexOf("ember"));
        assertEquals(-1, effect.indexOf("none"));
        assertNull(effect.emitter("none"));
        assertEquals(effect.emitter(3), effect.emitter("ember"));
        assertEquals("ember", effect.name(3));
        assertEquals(List.of("main"), ParticleEffect.of(burst().build()).names());
    }

    @Test
    void aFollowUpWithoutImageDrawsTheOneOfWhatItFollows() {
        ParticleEffect effect = ParticleEffect.builder()
                .emitter("plain", burst().then("mark"))
                .emitter("debris", burst().texture("effects").region(0, 0, 4, 4).then("mark"))
                .emitter("mark", burst().then("dust"))
                .emitter("dust", burst().then("smoke"))
                .emitter("smoke", burst().animation("set", "clip")).build();
        assertSame(effect.emitter("plain"), effect.imageOf(0), "nothing to take");
        assertSame(effect.emitter("debris"), effect.imageOf(1));
        assertSame(effect.emitter("debris"), effect.imageOf(2), "the first it follows that has an image");
        assertSame(effect.emitter("debris"), effect.imageOf(3), "along the chain");
        assertSame(effect.emitter("smoke"), effect.imageOf(4), "its own");
    }

    @Test
    void anEffectBuilderRefusesEachBadEffect() {
        refused(() -> ParticleEffect.builder().build(), "at least one emitter");
        refused(() -> ParticleEffect.builder().emitter("", burst()), "name");
        refused(() -> ParticleEffect.builder().emitter("a", burst()).emitter("a", burst()), "two emitters");
        refused(() -> ParticleEffect.builder().emitter("a", burst().then("b")).build(), "unknown emitter");
        refused(() -> ParticleEffect.builder().emitter("a", burst().then("a")).build(), "come back");
        refused(() -> ParticleEffect.builder().emitter("a", burst().then("b")).emitter("b", burst().then("c"))
                .emitter("c", burst().then("a")).build(), "come back");
        refused(() -> ParticleEffect.builder().emitter("a", burst().then("b"))
                .emitter("b", ParticleEmitter.builder().rate(2)).build(), "has none");
        refused(() -> ParticleEffect.builder().emitter("a", burst().then("b"))
                .emitter("b", burst().rate(2)).build(), "has a rate");
    }

    @Test
    void twoEffectsOfTheSameEmittersAreEqual() {
        ParticleEffect first = ParticleEffect.builder().emitter("a", burst().then("b")).emitter("b", burst()).build();
        ParticleEffect second = ParticleEffect.builder().emitter("a", burst().then("b")).emitter("b", burst()).build();
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, ParticleEffect.builder().emitter("a", burst()).emitter("b", burst()).build());
        assertNotEquals(first, ParticleEffect.builder().emitter("a", burst().then("c")).emitter("c", burst()).build());
    }

    @Test
    void theShapesPlaceTheBirths() {
        Random random = new Random(5);
        EmissionPoint point = new EmissionPoint();
        for (int i = 0; i < 200; ++i) {
            EmissionShapes.point().emit(random, point);
            assertEquals(0, point.x());
            assertEquals(0, point.y());
            assertTrue(point.direction() >= 0 && point.direction() <= 2 * Math.PI);

            EmissionShapes.circle(3).emit(random, point);
            assertTrue(Math.hypot(point.x(), point.y()) <= 3.001);
            // Away from the center
            assertEquals(Math.atan2(point.y(), point.x()), Math.atan2(Math.sin(point.direction()),
                    Math.cos(point.direction())), 1e-3);

            EmissionShapes.rectangle(8, 2).emit(random, point);
            assertTrue(Math.abs(point.x()) <= 4 && Math.abs(point.y()) <= 1);

            EmissionShapes.line(1, 1, 5, 3).emit(random, point);
            assertTrue(point.x() >= 1 && point.x() <= 5);
            assertEquals(1 + (point.x() - 1) / 2, point.y(), 1e-4);
        }
    }

    @Test
    void theShapesRefuseBadSizesAndCompareByValue() {
        assertThrows(IllegalArgumentException.class, () -> EmissionShapes.circle(-1));
        assertThrows(IllegalArgumentException.class, () -> EmissionShapes.rectangle(1, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> EmissionShapes.line(0, 0, Float.POSITIVE_INFINITY, 0));
        assertEquals(EmissionShapes.rectangle(1, 2), EmissionShapes.rectangle(1, 2));
        assertNotEquals(EmissionShapes.rectangle(1, 2), EmissionShapes.rectangle(2, 1));
        assertEquals(EmissionShapes.line(0, 1, 2, 3), EmissionShapes.line(0, 1, 2, 3));
        assertEquals(EmissionShapes.line(0, 1, 2, 3).hashCode(), EmissionShapes.line(0, 1, 2, 3).hashCode());
        assertNotEquals(EmissionShapes.circle(1), EmissionShapes.circle(2));
        assertEquals("circle(1.0)", EmissionShapes.circle(1).toString());
    }
}
