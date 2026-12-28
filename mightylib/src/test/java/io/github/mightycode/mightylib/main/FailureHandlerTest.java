package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// MainLoop.run tells the failure of its engine to the handler of the game. The engine fails before its window: a plugin
// that can't register
class FailureHandlerTest {
    @TempDir
    Path player;

    private final List<EngineFailure> failures = new ArrayList<>();

    @AfterEach
    void clearProperties() {
        System.clearProperty(EngineConfig.PACKAGED_PROPERTY);
        System.clearProperty(EngineConfig.ERROR_DIALOG_PROPERTY);
    }

    private EngineConfig failing() {
        return new EngineConfig().setProjectName("Tanks").setPlayerDataFolder(player.toString()).setMaxThreads(1)
                .setFailureHandler(failures::add)
                .setStartScene(() -> fail("The engine does not start"))
                .addPlugin(new IPlugin() {
                    @Override
                    public String namespace() { return "broken"; }

                    @Override
                    public void register(EngineRegistry registry) {
                        throw new IllegalStateException("broken plugin");
                    }
                });
    }

    @Test
    void theHandlerOfAPackagedGameIsCalledOnceEverythingIsStopped() {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        Path log = player.resolve("logs").resolve("latest.log");
        EngineConfig config = failing().setFailureHandler(failure -> {
            failures.add(failure);
            assertNull(Engine.currentOrNull());
            assertNull(EngineLoop.currentOrNull());
            assertEquals(0, Workers.ThreadCount());
            // The end of the engine is in the file: closed
            assertTrue(read(failure.logFile()).contains("broken plugin"));
        });

        assertEquals(ListError.PLUGIN_REGISTRATION_FAIL, MainLoop.run(config));

        assertEquals(1, failures.size());
        EngineFailure failure = failures.get(0);
        assertEquals("Tanks", failure.projectName());
        assertEquals(ListError.PLUGIN_REGISTRATION_FAIL, failure.status());
        assertNull(failure.error());
        assertEquals(log, failure.logFile());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void nothingIsToldDuringTheDevelopmentUnlessAsked() {
        assertEquals(ListError.PLUGIN_REGISTRATION_FAIL, MainLoop.run(failing()));
        assertEquals(List.of(), failures);

        System.setProperty(EngineConfig.ERROR_DIALOG_PROPERTY, "true");
        MainLoop.run(failing());
        assertEquals(1, failures.size());
    }

    @Test
    void theLaunchOptionSilencesAPackagedGame() {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, "true");
        System.setProperty(EngineConfig.ERROR_DIALOG_PROPERTY, "false");
        MainLoop.run(failing());
        assertEquals(List.of(), failures);

        // Unknown: ignored
        System.setProperty(EngineConfig.ERROR_DIALOG_PROPERTY, "maybe");
        assertTrue(new EngineConfig().isErrorDialog());
    }

    @Test
    void aHandlerThatFailsKeepsTheStatus() {
        System.setProperty(EngineConfig.ERROR_DIALOG_PROPERTY, "true");
        EngineConfig config = failing().setFailureHandler(failure -> {
            failures.add(failure);
            throw new IllegalStateException("broken handler");
        });
        assertEquals(ListError.PLUGIN_REGISTRATION_FAIL, MainLoop.run(config));
        assertEquals(1, failures.size());
    }
}
