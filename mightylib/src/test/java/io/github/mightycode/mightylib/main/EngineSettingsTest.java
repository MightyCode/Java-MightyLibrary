package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The settings that were process-wide (mode, hidden windows, real devices ignored) belong to each engine
class EngineSettingsTest {
    @Test
    void eachEngineHasItsOwnSettings() {
        Engine debug = new Engine(new EngineConfig().setMode(EEngineMode.DEBUG));
        Engine release = new Engine(new EngineConfig());
        debug.setHiddenWindows(true);
        debug.setRealDevicesIgnored(true);

        assertEquals(EEngineMode.DEBUG, debug.config().getMode());
        assertEquals(EEngineMode.RELEASE, release.config().getMode());
        assertTrue(debug.isHiddenWindows());
        assertFalse(release.isHiddenWindows());
        assertTrue(MainAccess.engine().isRealDevicesIgnored(debug));
        assertFalse(MainAccess.engine().isRealDevicesIgnored(release));
    }
}
