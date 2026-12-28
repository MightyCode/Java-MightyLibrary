package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The folder of the player: data/ of the working folder in development, the one of the user once packaged
// (-Dmightylib.packaged=true); the folder given by the game wins
class PlayerFolderOptionTest {
    @AfterEach
    void clearProperty() {
        System.clearProperty(EngineConfig.PACKAGED_PROPERTY);
    }

    private static String folderName(EngineConfig config) {
        Path folder = Path.of(config.getPlayerDataFolder());
        assertTrue(folder.isAbsolute(), folder.toString());
        return folder.getFileName().toString();
    }

    @Test
    void aGameBeingDevelopedKeepsItsDataInItsFolder() {
        EngineConfig config = new EngineConfig().setProjectName("Tanks").setPlayerFolderName("Duel");
        assertFalse(config.isPackaged());
        assertEquals(EngineConfig.DEFAULT_PLAYER_DATA_FOLDER, config.getPlayerDataFolder());

        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "false");
        assertEquals(EngineConfig.DEFAULT_PLAYER_DATA_FOLDER, config.getPlayerDataFolder());
    }

    @Test
    void aPackagedGameHasTheFolderOfItsProject() {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        EngineConfig config = new EngineConfig();
        assertTrue(config.isPackaged());
        assertEquals("MightyLibrary", folderName(config));
        assertEquals("Tanks- the duel", folderName(config.setProjectName("Tanks: the duel")));
    }

    @Test
    void theNameOfTheFolderWinsOverTheProject() {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        EngineConfig config = new EngineConfig().setPlayerFolderName("Tanks").setProjectName("Tanks: the duel");
        assertEquals("Tanks", folderName(config));

        assertThrows(IllegalArgumentException.class, () -> config.setPlayerFolderName("Tanks: the duel"));
        assertEquals("Tanks", config.getPlayerFolderName());
    }

    @Test
    void theFolderGivenByTheGameWins() {
        EngineConfig config = new EngineConfig().setPlayerDataFolder("saves");
        assertEquals("saves", config.getPlayerDataFolder());
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        assertEquals("saves", config.getPlayerDataFolder());
    }

    // The test kit replaces the default folder only, packaged or not
    @Test
    void theDefaultFolderIsNotAFolderGiven() {
        assertFalse(new EngineConfig().isPlayerDataFolderGiven());
        assertFalse(new EngineConfig().setPlayerDataFolder(EngineConfig.DEFAULT_PLAYER_DATA_FOLDER)
                .isPlayerDataFolderGiven());
        assertTrue(new EngineConfig().setPlayerDataFolder("saves").isPlayerDataFolderGiven());
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        assertFalse(new EngineConfig().isPlayerDataFolderGiven());
    }
}
