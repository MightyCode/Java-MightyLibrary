package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.AmbientLightZone2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Rooms with their own ambient light: a house seen from above, in a garden by day. Its kitchen is lit, its corridor
 * darkens away from the kitchen, its cellar is black but under a well of daylight; the player carries a lantern.
 */
// @start region=scene
public class DarkCellar extends Scene {
    private static final int TOP = 30;
    private static final int HEIGHT = 120;

    private EntityWorld world;
    private Entity player;

    @Override
    public void launch(String[] args) {
        // A white ground everywhere: what you see is the light it receives
        setClearColor(1f, 1f, 1f);

        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.7f, 0.7f, 0.8f, 1f));

        // The kitchen goes on under the corridor: the corridor fades from it, not from the garden
        lighting.addAmbientZone(room(20, 180).setColor(new Color4f(0.6f, 0.5f, 0.4f, 1f)));
        lighting.addAmbientZone(room(120, 80).setColor(new Color4f(0.1f, 0.1f, 0.15f, 1f)).setOrder(1)
                .setEdgeFade(50, 0, 0, 0));
        // Black, the color of a new zone
        lighting.addAmbientZone(room(200, 100));
        // The daylight that falls into the cellar, over it whatever the order they are added in
        lighting.addAmbientZone(new AmbientLightZone2D(40, 40).setPosition(240, 65).setOrder(1)
                .setColor(new Color4f(0.5f, 0.55f, 0.65f, 1f)).setEdgeFade(8));

        // The lantern adds its light to the one of the room it is in
        world = new EntityWorld("house");
        world.setLighting2D(lighting);
        player = new Entity("player").setBox(60, 90, 8, 8);
        RectangleRenderer square = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        square.setColorMode(new Color4f(0.8f, 0.3f, 0.2f, 1f));
        square.setSizePix(8, 8);
        player.add(new SpriteComponent(square)).setOwnsRenderer(true);
        player.add(new Light2DComponent(new PointLight2D(90, 90).setColor(new Color4f(1f, 0.8f, 0.5f, 1f))));
        world.add(player);
    }

    // A room of the house, from this left side and of this width
    private static AmbientLightZone2D room(float left, float width) {
        return new AmbientLightZone2D(width, HEIGHT).setPosition(left + width / 2, TOP + HEIGHT / 2f);
    }

    /** Moves the player, and its lantern with it. */
    public void movePlayer(float x, float y) {
        player.setPosition(x, y);
    }

    @Override
    public void update() {
        super.update();
        world.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        world.draw();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        world.clear();
    }
}
// @end
