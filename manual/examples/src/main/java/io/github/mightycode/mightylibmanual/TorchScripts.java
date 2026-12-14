package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.MapProperties;

/**
 * The example of the page about entity scripts for the animations, the effects, the entities a script creates and
 * its waits: a torch written only in Lua (assets/torch/scripts/torch.lua), lit by a signal, that spits embers
 * (ember.lua). The batch torch lists the script of the torch only.
 */
public final class TorchScripts {
    private TorchScripts() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "torch";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().classpath();
            }
        });
    }

    // @start region=torch
    /** A torch at this place, out or lit as it was left; the batch torch is loaded before. */
    public static Entity torch(EntityWorld world, float x, float y, boolean lit) {
        Entity torch = new Entity("torch").setBox(x, y, 1, 1);
        // Its script and nothing else: the animation is declared by the script
        torch.add(new ScriptComponent("torch", MapProperties.builder().bool("lit", lit).build()));
        world.add(torch);
        return torch;
    }
    // @end

    // @start region=light
    /** Lights a torch: a signal its script receives after the next update of the world. */
    public static void light(EntityWorld world, Entity torch) {
        world.signals().send(torch, "light", null, null);
    }
    // @end
}
