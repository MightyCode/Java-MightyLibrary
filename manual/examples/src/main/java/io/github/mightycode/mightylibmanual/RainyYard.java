package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.ParticleStream;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.ArrayArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.Scene;

/**
 * The example of the guide Particles: a rain read from its file, which splashes on the ground of the physics, chips
 * played once where something breaks, and a lamp written in Lua that smokes until it is struck.
 */
public class RainyYard extends Scene {
    private static final int CELL = 16;

    /** The settings of the game: its files in its jar. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new YardPlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/yard/)
    private static final class YardPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "yard";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    private EntityWorld world;
    private ArcadeWorld2D physics;
    private ParticleStream rain;
    private Entity lamp;

    // @start region=scene
    // The effects this scene plays, loaded before its launch (assets/yard/batchs/yard.batch)
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"yard"};
    }

    @Override
    public void launch(String[] args) {
        // The ground: the drops stop on the solid cells of the physics of the world
        ArrayArcadeGrid ground = new ArrayArcadeGrid(80, 45, CELL).fill(0, 40, 80, 5, EArcadeCell.SOLID);
        physics = new ArcadeWorld2D().setGrid(ground);
        world = new EntityWorld("yard").setPhysics(physics);

        // A rain that never stops, over the ground: kept to move it or stop it
        ParticleEffectData effect = resources().getResource(ParticleEffectData.class, "rain");
        rain = world.particles().stream(effect, 640, 100);

        lamp = new Entity("lamp").setBox(300, 620, 8, 20);
        lamp.add(new ScriptComponent("lamp"));
        world.add(lamp);
    }

    /** Something breaks there: an effect played once, in front of the entities of the layer 0. */
    public void breakAt(float x, float y) {
        ParticleEffectData chips = resources().getResource(ParticleEffectData.class, "chips");
        world.particles().burst(chips, x, y, new ParticleOptions().layer(1).scale(2));
    }

    @Override
    public void update() {
        super.update();
        physics.step();
        // The particles of the world move with it
        world.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // Its entities and its particles, by layer
        world.draw();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (world != null) {
            world.clear();
            // What the particles took to be drawn is given back
            world.unregister();
        }
    }
    // @end

    public EntityWorld world() {
        return world;
    }

    public ParticleStream rain() {
        return rain;
    }

    public Entity lamp() {
        return lamp;
    }
}
