package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.inputs.EGamepadBackend;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// -Dmightylib.gamepads=sdl|glfw|none wins over the configuration; another value is ignored
class GamepadsOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.GAMEPADS_PROPERTY);
    }

    @Test
    void sdlByDefaultThenTheConfiguration() {
        EngineConfig config = new EngineConfig();
        assertEquals(EGamepadBackend.SDL, config.getGamepadBackend());

        config.setGamepadBackend(EGamepadBackend.GLFW);
        assertEquals(EGamepadBackend.GLFW, config.getGamepadBackend());
        assertThrows(NullPointerException.class, () -> config.setGamepadBackend(null));
    }

    @Test
    void theOptionWinsAndAnUnknownValueIsIgnored() {
        EngineConfig config = new EngineConfig().setGamepadBackend(EGamepadBackend.GLFW);

        System.setProperty(EngineConfig.GAMEPADS_PROPERTY, " None ");
        assertEquals(EGamepadBackend.NONE, config.getGamepadBackend());

        System.setProperty(EngineConfig.GAMEPADS_PROPERTY, "sdl");
        assertEquals(EGamepadBackend.SDL, config.getGamepadBackend());

        System.setProperty(EngineConfig.GAMEPADS_PROPERTY, "xinput");
        assertEquals(EGamepadBackend.GLFW, config.getGamepadBackend());
    }
}
