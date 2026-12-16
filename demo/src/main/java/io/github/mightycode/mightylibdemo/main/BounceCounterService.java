package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.ServiceKey;

/**
 * A service of the demo the scripts write to: counts the calls of demo.bounce(index), the function of Java the plugin
 * of the demo registers for the scripts (DemoPlugin), shown by LuaScripts2D.
 */
public final class BounceCounterService implements IEngineService {
    public static final ServiceKey<BounceCounterService> KEY =
            ServiceKey.of(Identifier.of(DemoPlugin.NAMESPACE, "bounces"), BounceCounterService.class);

    private long total;
    private long lastIndex;

    BounceCounterService() {}

    // Called by demo.bounce(index) of a script
    void count(long index) {
        ++total;
        lastIndex = index;
    }

    public long total() {
        return total;
    }

    // The index given by the last call, 0 before the first one
    public long lastIndex() {
        return lastIndex;
    }
}
