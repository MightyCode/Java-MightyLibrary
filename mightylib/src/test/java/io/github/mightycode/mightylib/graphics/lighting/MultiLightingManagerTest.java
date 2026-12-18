package io.github.mightycode.mightylib.graphics.lighting;

import io.github.mightycode.mightylib.graphics.lighting.lights.DirectionalLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.LightDecrease;
import io.github.mightycode.mightylib.graphics.lighting.lights.PointLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.SpotLight;
import io.github.mightycode.mightylib.graphics.renderer.IUniformTarget;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// The values the manager writes into its renderers, on a target without GL
class MultiLightingManagerTest {
    // The values by name, as a renderer holds them
    private static final class Target implements IUniformTarget {
        final Map<String, Object> values = new HashMap<>();

        @Override
        public IUniformTarget addShaderValue(String name, Class<?> type, Object object) {
            values.put(name, object);
            return this;
        }

        @Override
        public IUniformTarget updateShaderValue(String name, Object object) {
            if (!values.containsKey(name))
                throw new IllegalArgumentException("No shader value " + name);
            values.put(name, object);
            return this;
        }

        @Override
        public IUniformTarget removeShaderValue(String name) {
            values.remove(name);
            return this;
        }

        @Override
        public boolean hasShaderValue(String name) {
            return values.containsKey(name);
        }
    }

    private static PointLight point(float x) {
        return new PointLight(new Vector3f(0.1f), new Vector3f(0.5f), new Vector3f(1)).setPosition(new Vector3f(x, 0, 0));
    }

    private static MultiLightingManager manager() {
        return new MultiLightingManager("dirLight", "pointLights", "spotLight")
                .setDirectionalLight(new DirectionalLight(new Vector3f(0.1f), new Vector3f(0.5f), new Vector3f(1)))
                .setSpotLight(new SpotLight(new Vector3f(0.1f), new Vector3f(0.5f), new Vector3f(1),
                        new LightDecrease(1, 0.09f, 0.032f)));
    }

    @Test
    void aPointLightAddedBeforeTheRendererIsInItsStructure() {
        MultiLightingManager lights = manager();
        lights.addPointLight(point(1));
        Target renderer = new Target();
        lights.addRenderer(renderer);

        assertEquals(1, renderer.values.get("numberPointLights"));
        assertTrue(renderer.hasShaderValue("pointLights[0].position"), renderer.values.keySet().toString());
    }

    @Test
    void aPointLightAddedAfterTheRendererIsInItsStructureAndCounted() {
        MultiLightingManager lights = manager();
        lights.addPointLight(point(1));
        Target renderer = new Target();
        lights.addRenderer(renderer);

        lights.addPointLight(point(2));

        assertEquals(2, renderer.values.get("numberPointLights"));
        assertEquals(new Vector3f(2, 0, 0), renderer.values.get("pointLights[1].position"));
        assertFalse(renderer.hasShaderValue("dirLight[1].position"), "not in the structure of the directional light");
    }
}
