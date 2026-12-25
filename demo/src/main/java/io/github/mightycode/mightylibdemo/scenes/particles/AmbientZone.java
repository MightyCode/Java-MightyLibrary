package io.github.mightycode.mightylibdemo.scenes.particles;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

/**
 * Particles that never stop, in the dark: a dust seen only where a moving light passes (its emitter receives the light
 * as a sprite), and embers added to what is behind them, bright without light. Both already run at the launch
 * (warm-up).
 */
public final class AmbientZone {
    private final DemoZoneArea area;
    private PointLight2D light;
    private float time;

    public AmbientZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch(Particles2D particles, Lighting2D lighting, ParticleEffectData ambient) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18)
                .setText("Dust seen in the light alone, embers added to the dark");
        particles.stream(ambient, area.centerX(), area.centerY() + 20);
        light = new PointLight2D(300, 300);
        light.setIntensity(1.6f);
        lighting.add(light);
        moveLight();
    }

    /** seconds = the time of the particles passed at this tick. */
    public void update(float seconds) {
        time += seconds;
        moveLight();
    }

    private void moveLight() {
        light.setPosition(area.centerX() + 200 * (float) Math.sin(time * 0.6f), area.centerY());
    }

    public void display() {
        area.display();
    }

    public void unload() {
        area.unload();
    }
}
