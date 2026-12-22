package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;
import java.util.Locale;

/** The nodes of the gain tree and the priorities the data of a game names: its scripts, its maps. */
public final class SoundNodes {
    // The node of the effects, when the project has one
    private static final String EFFECTS = "sfx";

    /** The names of the priorities, for the messages. */
    public static final String PRIORITIES = "low, normal, high or always";

    private SoundNodes() {}

    /** The priority of this name (low, normal, high, always), {@code null} for another text or none. */
    public static ESoundPriority Priority(String name) {
        for (ESoundPriority priority : ESoundPriority.values()) {
            if (priority.name().toLowerCase(Locale.ROOT).equals(name))
                return priority;
        }
        return null;
    }

    /** The sound service of the engine of the thread, {@code null} without one. */
    public static ISoundService Service() {
        Engine engine = Engine.currentOrNull();
        return engine == null || !engine.hasService(EngineServices.SOUND) ? null : engine.sound();
    }

    public static boolean Has(ISoundService service, String name) {
        List<KeyTreeNode<String, Float>> nodes = service.getGainNodes();
        for (int index = 0; index < nodes.size(); ++index) {
            if (nodes.get(index).getKey().equals(name))
                return true;
        }
        return false;
    }

    /** The node of a sound whose data names none: sfx if the project has it, else the root, {@code null} without tree. */
    public static String Default(ISoundService service) {
        String root = null;
        List<KeyTreeNode<String, Float>> nodes = service.getGainNodes();
        for (int index = 0; index < nodes.size(); ++index) {
            KeyTreeNode<String, Float> node = nodes.get(index);
            if (EFFECTS.equals(node.getKey()))
                return EFFECTS;
            if (root == null && node.parent() == null)
                root = node.getKey();
        }
        return root;
    }
}
