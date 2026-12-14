package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.resources.ResourceWatcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The hot reload of the resources at the start of an engine: on (polling) in debug mode, off in release, the
 * configuration (off included) then the launch option over the mode.
 */
class WatchResourcesOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.WATCH_RESOURCES_PROPERTY);
    }

    @Test
    void onInDebugOffInRelease() {
        assertEquals(ResourceWatcher.Mode.POLLING, new EngineConfig().setMode(EEngineMode.DEBUG).getWatchResources());
        assertNull(new EngineConfig().setMode(EEngineMode.RELEASE).getWatchResources());
    }

    @Test
    void theConfigurationWinsOverTheMode() {
        assertNull(new EngineConfig().setMode(EEngineMode.DEBUG).setWatchResources(null).getWatchResources());
        assertEquals(ResourceWatcher.Mode.SERVICE, new EngineConfig().setMode(EEngineMode.RELEASE)
                .setWatchResources(ResourceWatcher.Mode.SERVICE).getWatchResources());
    }

    @Test
    void theLaunchOptionWinsOverAll() {
        EngineConfig debug = new EngineConfig().setMode(EEngineMode.DEBUG)
                .setWatchResources(ResourceWatcher.Mode.POLLING);
        System.setProperty(EngineConfig.WATCH_RESOURCES_PROPERTY, " Off ");
        assertNull(debug.getWatchResources());
        System.setProperty(EngineConfig.WATCH_RESOURCES_PROPERTY, "service");
        assertEquals(ResourceWatcher.Mode.SERVICE, debug.getWatchResources());

        EngineConfig release = new EngineConfig().setMode(EEngineMode.RELEASE);
        System.setProperty(EngineConfig.WATCH_RESOURCES_PROPERTY, "poll");
        assertEquals(ResourceWatcher.Mode.POLLING, release.getWatchResources());
        System.setProperty(EngineConfig.WATCH_RESOURCES_PROPERTY, "sometimes");
        assertNull(release.getWatchResources(), "an unknown value: off (WARNING)");
    }
}
