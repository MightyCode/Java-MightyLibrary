package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.utils.math.KeyTreeNode;

import java.util.List;

/** The nodes of the gain tree the data of a game names: its scripts, its maps. */
public final class SoundNodes {
    private SoundNodes() {}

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
}
