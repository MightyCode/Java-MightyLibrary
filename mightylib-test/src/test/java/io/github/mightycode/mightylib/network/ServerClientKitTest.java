package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// A dedicated server and its client in one JVM: two headless test engines on the thread of the test, each with its
// network configuration in its resources. The client is a CommunicationThread made in a worker task of its engine: its
// resources come from the engine of the thread (a worker has its engine, not a view). Messages both ways, read between
// the steps of both engines; no error, the problems of each engine its own
class ServerClientKitTest {
    private static final long TIMEOUT_MS = 5_000;
    private static final String CATEGORY = "server-client-kit-test";

    // The network configurations are resources of the game: its plugin registers their loader
    private static final class NetworkGame implements IPlugin {
        @Override
        public String namespace() {
            return "networkgame";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new NetworkConfigurationLoader());
        }
    }

    private static EngineConfig config(String project, Path game) {
        return new EngineConfig()
                .setProjectName(project)
                .setResourcesFolder(game.toString())
                .setResourcesLoadingMethod(new Resources.AllResourcesMethod())
                .addPlugin(new NetworkGame());
    }

    // A source of resources with networkConfigs/<name>.cfg: address, id, port
    private static Path source(Path folder, String name, int port) throws IOException {
        Path file = folder.resolve(NetworkConfigurationLoader.CONFIG_FOLDER).resolve(name + ".cfg");
        Files.createDirectories(file.getParent());
        Files.write(file, ("address = localhost\nid = " + name + "\nport = " + port + "\n")
                .getBytes(StandardCharsets.UTF_8));
        return folder;
    }

    // The next message of a side, the engines stepped while it travels
    private static String next(Supplier<String> read, TestEngine server, TestEngine client) {
        long end = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < end) {
            server.step();
            client.step();
            String message = read.get();
            if (message != null)
                return message;
        }
        return fail("no message in " + TIMEOUT_MS + " ms");
    }

    private static List<String> problems(TestEngine engine) {
        return engine.problems().stream().map(LogEntry::message).collect(Collectors.toList());
    }

    @Test
    void aServerAndItsClientRunInOneJvm(@TempDir Path game, @TempDir Path serverSource, @TempDir Path clientSource)
            throws Exception {
        try (TestEngine server = MightyTest.headless(config("server", game))
                .addSource(source(serverSource, "server", 0)).start().loadUntilDone()) {
            // The server, made under its engine from its configuration: a free port (0)
            ServerTcp serverTcp = server.supply(() -> new ServerTcp(server.resources()
                    .getResource(NetworkConfiguration.class, "server")));
            ClientThread clientThread = null;
            try {
                serverTcp.tryCreateConnection();
                int port = serverTcp.getLocalPort();
                assertTrue(port > 0, "port " + port);

                try (TestEngine client = MightyTest.headless(config("client", game))
                        .addSource(source(clientSource, "client", port)).start().loadUntilDone()) {
                    // Made off the main thread of the client, in one of its workers: the resources of its engine
                    clientThread = client.engine().workers().supply(ClientThread::new)
                            .get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
                    clientThread.setup("client");
                    ClientTcp clientTcp = clientThread.getClient();
                    clientTcp.tryCreateConnection();
                    assertTrue(clientTcp.isConnected());
                    server.run(serverTcp::acceptConnection);
                    assertTrue(serverTcp.hasClient());

                    clientTcp.sendMessage("Bonjour, serveur");
                    assertEquals("Bonjour, serveur", next(serverTcp::readMessage, server, client));
                    server.run(() -> serverTcp.sendMessage("Hello client"));
                    assertEquals("Hello client", next(clientTcp::readMessage, server, client));

                    // Each engine its own problems
                    server.run(() -> Logger.Warn(CATEGORY, "warning of the server"));
                    client.run(() -> Logger.Warn(CATEGORY, "warning of the client"));
                    assertEquals(List.of("warning of the server"), problems(server));
                    assertEquals(List.of("warning of the client"), problems(client));

                    // The connections first, then the engines
                    clientThread.doStop();
                    assertFalse(clientTcp.isConnected());
                }
            } finally {
                if (clientThread != null)
                    clientThread.doStop();
                serverTcp.closeConnection();
            }
            assertEquals(-1, serverTcp.getLocalPort());
        }
    }
}
