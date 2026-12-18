package io.github.mightycode.mightylib.graphics.lighting;

import io.github.mightycode.mightylib.graphics.lighting.lights.DirectionalLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.PointLight;
import io.github.mightycode.mightylib.graphics.lighting.lights.SpotLight;
import io.github.mightycode.mightylib.graphics.renderer.IUniformTarget;

import java.util.ArrayList;
import java.util.List;

public final class MultiLightingManager {
    // The renderers (or materials) that receive the lights
    private final List<IUniformTarget> renderers;

    private DirectionalLight directionalLight;
    private final String directionalStructName;

    private final List<PointLight> pointLights;
    private final String pointStructName;

    private SpotLight spotLight;

    private final String spotStructName;

    public MultiLightingManager(String directionalStructName, String pointStructName, String spotStructName){
        renderers = new ArrayList<>();
        pointLights = new ArrayList<>();

        this.directionalStructName = directionalStructName;
        this.pointStructName = pointStructName;
        this.spotStructName = spotStructName;
    }

    public MultiLightingManager setDirectionalLight(DirectionalLight directionalLight){
        this.directionalLight = directionalLight;

        return this;
    }

    public MultiLightingManager setSpotLight(SpotLight spotLight){
        this.spotLight = spotLight;

        return this;
    }

    public void addPointLight(PointLight pointLight){
        pointLights.add(pointLight);

        pointLight.setLightCurrentNumber(pointLights.size() - 1);
        for (IUniformTarget renderer : renderers) {
            pointLight.addTo(renderer, pointStructName);

            renderer.updateShaderValue("numberPointLights", pointLights.size());
        }
    }

    public void addRenderer(IUniformTarget renderer){
        renderers.add(renderer);

        directionalLight.addTo(renderer, directionalStructName);
        spotLight.addTo(renderer, spotStructName);

        renderer.addShaderValue("numberPointLights", Integer.class, pointLights.size());
        for (int i = 0; i < pointLights.size(); ++i) {
            pointLights.get(i).setLightCurrentNumber(i);
            pointLights.get(i).addTo(renderer, pointStructName);
        }
    }

    public void update() {
        for (int i = 0; i < pointLights.size(); ++i)
            pointLights.get(i).setLightCurrentNumber(i);

        for (IUniformTarget renderer : renderers){
            directionalLight.update(renderer, directionalStructName);

            spotLight.update(renderer, spotStructName);

            for (PointLight pointLight : pointLights)
                pointLight.update(renderer, pointStructName);
        }
    }

    public SpotLight getSpotLight() {
        return spotLight;
    }
}
