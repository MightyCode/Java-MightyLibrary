package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import static org.junit.jupiter.api.Assertions.*;

// The values of a light, its box, its anchor read when the image is drawn, the lights drawn while some are added or
// removed; without GL
class Light2DTest {
    // A light with a fixed box, counting its draws
    private static final class Probe extends Light2D {
        int draws;

        @Override
        protected boolean bounds(float x, float y, Vector4f out) {
            out.set(x - 1f, y - 1f, x + 1f, y + 1f);
            return true;
        }

        @Override
        protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                            float intensity) {
            ++draws;
        }
    }

    @Test
    void theValuesAreBounded() {
        PointLight2D light = new PointLight2D();
        assertThrows(IllegalArgumentException.class, () -> light.setIntensity(-0.5f));
        assertThrows(IllegalArgumentException.class, () -> light.setIntensity(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> light.setIntensity(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> light.setSize(0f, 2f));
        assertThrows(IllegalArgumentException.class, () -> light.setFalloff(-1f));
        assertEquals(0f, light.getSourceWidth(), "given by a point");
        assertEquals(0f, light.getSourceHeight());
        light.setSource(3f, 0f);
        assertEquals(3f, light.getSourceWidth());
        assertEquals(0f, light.getSourceHeight(), "a thin line");
        assertThrows(IllegalArgumentException.class, () -> light.setSource(-1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> light.setSource(1f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> light.setSource(Float.POSITIVE_INFINITY, 1f));
        assertEquals(3f, light.getSourceWidth(), "kept when refused");
        assertThrows(IllegalArgumentException.class, () -> light.setColor(null));

        light.setIntensity(3.5f).setColor(new Color4f(1f, 0.5f, 0f, 1f));
        assertEquals(3.5f, light.getIntensity());
        assertEquals(0.5f, light.getColor().y);
        // Given in sRGB, decoded to linear when drawn
        Vector3f linear = new Vector3f();
        assertEquals(new Vector3f(1f, Light2D.ToLinear(0.5f), 0f), light.linearColor(linear));
        assertThrows(IllegalArgumentException.class, () -> light.setAirIntensity(-1f));
        assertEquals(0f, light.getAirIntensity());
        assertEquals(0.5f, light.setAirIntensity(0.5f).getAirIntensity());
        assertEquals(0.214f, Light2D.ToLinear(0.5f), 1e-3f);
    }

    @Test
    void theCommonSettersChainWithItsOwn() {
        PointLight2D light = new PointLight2D(8f, 8f).setColor(new Color4f(1f, 0.5f, 0f, 1f)).setIntensity(1.5f)
                .setPosition(3f, 4f).setFalloff(1f);
        assertEquals(1.5f, light.getIntensity());
        assertEquals(4f, light.getPosition().y());
        assertEquals(1f, light.getFalloff());

        // One added to Light2D is redefined too
        for (Method setter : Light2D.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(setter.getModifiers()) || setter.getReturnType() != Light2D.class)
                continue;
            Method own = assertDoesNotThrow(() -> PointLight2D.class.getMethod(setter.getName(),
                    setter.getParameterTypes()));
            assertEquals(PointLight2D.class, own.getReturnType(), setter.getName());
        }
    }

    @Test
    void shadowsOnDemand() {
        PointLight2D light = new PointLight2D();
        assertFalse(light.castsShadows(), "no shadows by default");
        assertTrue(light.getShadowDepth() < 0f, "the depth of its lighting by default");
        assertTrue(light.setShadows(true).castsShadows());
        assertEquals(16f, light.setShadowDepth(16f).getShadowDepth());
        assertEquals(-1f, light.setShadowDepth(-1f).getShadowDepth(), "back to the depth of the lighting");
        assertThrows(IllegalArgumentException.class, () -> light.setShadowDepth(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> light.setShadowDepth(Float.POSITIVE_INFINITY));
        assertNull(light.getOccluderLight(), "the look of its lighting by default");
        assertEquals(EOccluderLight2D.LIT, light.setOccluderLight(EOccluderLight2D.LIT).getOccluderLight());
        assertNull(light.setOccluderLight(null).getOccluderLight(), "back to the look of the lighting");
        assertNull(light.getShadowEdge(), "the edge of its lighting by default");
        assertEquals(EShadowEdge2D.SMOOTH, light.setShadowEdge(EShadowEdge2D.SMOOTH).getShadowEdge());
        assertNull(light.setShadowEdge(null).getShadowEdge(), "back to the edge of the lighting");
    }

    @Test
    void theEdgeOfTheShadowsIsInTheSignOfTheDepth() {
        for (float depth : new float[]{0f, 0.25f, 16f, 4096f}) {
            assertEquals(depth, Lighting2D.PackDepth(depth, EShadowEdge2D.HARD), "a hard edge changes nothing");
            float packed = Lighting2D.PackDepth(depth, EShadowEdge2D.SMOOTH);
            assertTrue(packed < 0f, "a smooth edge is negative, for the depth 0 too");
            assertEquals(depth, -packed - 1f, "and the depth is read back");
        }
    }

    @Test
    void theBoxOfAPointLightCoversItsTurn() {
        PointLight2D light = new PointLight2D(4f, 2f);
        Vector4f box = new Vector4f();
        assertTrue(light.bounds(10f, 20f, box));
        assertEquals(new Vector4f(8f, 19f, 12f, 21f), box);

        light.setRotation(0.7f);
        light.bounds(10f, 20f, box);
        float radius = (float) Math.sqrt(2f * 2f + 1f);
        assertEquals(10f - radius, box.x, 1e-5f);
        assertEquals(20f + radius, box.w, 1e-5f);
    }

    @Test
    void theAnchorIsReadWhenTheImageIsDrawn() {
        Probe light = new Probe();
        light.setPosition(3f, 4f);
        Vector2fc drawn = light.placeForDrawing();
        assertEquals(3f, drawn.x());
        assertEquals(4f, drawn.y());

        int[] reads = {0};
        light.setAnchor((l, out) -> out.set(10f + ++reads[0], 7f));
        assertEquals(0, reads[0], "not read before the image is drawn");
        light.placeForDrawing();
        assertEquals(1, reads[0]);
        assertEquals(11f, light.getDrawnPosition().x());
        assertEquals(3f, light.getPosition().x(), "its own position kept");
    }

    @Test
    void lightsAddedOrRemovedWhileDrawnWaitForTheNextDrawing() {
        LightList list = new LightList(null);
        Probe first = new Probe();
        Probe second = new Probe();
        Probe late = new Probe();
        assertTrue(list.add(first));
        assertFalse(list.add(first));
        list.add(second);

        int count = list.startDrawing();
        assertEquals(2, count);
        // While they are drawn: one removed, one added
        list.remove(second);
        list.add(late);
        assertSame(first, list.drawnAt(0));
        assertNull(list.drawnAt(1), "removed: skipped");
        assertEquals(2, list.lights().size());

        assertEquals(2, list.startDrawing());
        assertSame(first, list.drawnAt(0));
        assertSame(late, list.drawnAt(1));
        assertThrows(UnsupportedOperationException.class, () -> list.lights().add(second));

        // In one lighting at a time
        LightList other = new LightList(null);
        assertThrows(IllegalArgumentException.class, () -> other.add(first));
        assertFalse(other.remove(first));
        list.clear();
        assertTrue(other.add(first));
        assertEquals(0, list.startDrawing(), "emptied: nothing left to draw");
        assertEquals(1, other.size());
    }
}
