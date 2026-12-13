package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// -Dmightylib.scripting=off runs no script; another value is ignored
class ScriptingOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.SCRIPTING_PROPERTY);
    }

    @Test
    void onlyOffStopsTheScripts() {
        EngineConfig config = new EngineConfig();
        assertFalse(config.isScriptingOff());

        System.setProperty(EngineConfig.SCRIPTING_PROPERTY, " Off ");
        assertTrue(config.isScriptingOff());

        System.setProperty(EngineConfig.SCRIPTING_PROPERTY, "lua");
        assertFalse(config.isScriptingOff());
    }
}
