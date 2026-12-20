package io.github.mightycode.mightylib.graphics.renderer._2D.light.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The light mode of a draw: the reception asked, the camera of the lighting for INHERIT, never lit without a lighting
class LightReceptionTest {
    @Test
    void anExplicitReceptionIsKept() {
        for (boolean lightingCamera : new boolean[]{false, true}) {
            assertEquals(LightModes.FULL, LightModes.Resolve(ELightReception2D.FULL, true, lightingCamera));
            assertEquals(LightModes.AMBIENT, LightModes.Resolve(ELightReception2D.AMBIENT, true, lightingCamera));
            assertEquals(LightModes.NONE, LightModes.Resolve(ELightReception2D.NONE, true, lightingCamera));
        }
    }

    @Test
    void inheritIsLitWithTheCameraOfTheLightingOnly() {
        assertEquals(LightModes.FULL, LightModes.Resolve(ELightReception2D.INHERIT, true, true));
        assertEquals(LightModes.NONE, LightModes.Resolve(ELightReception2D.INHERIT, true, false));
    }

    @Test
    void nothingIsLitWithoutALighting() {
        for (ELightReception2D reception : ELightReception2D.values()) {
            assertEquals(LightModes.NONE, LightModes.Resolve(reception, false, true));
            assertEquals(LightModes.NONE, LightModes.Resolve(reception, false, false));
        }
    }
}
