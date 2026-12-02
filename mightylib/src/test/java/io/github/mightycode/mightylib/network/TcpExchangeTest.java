package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// A server on a free port (0) and a client of the same thread on the port obtained: whole messages both ways, in the
// same format, then closed
class TcpExchangeTest {
    private static final long TIMEOUT_MS = 5_000;

    private final List<LogEntry> errors = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level() == ELogLevel.ERROR)
            errors.add(entry);
    };

    private ServerTcp server;
    private ClientTcp client;

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void close() {
        try {
            if (client != null && client.isConnected())
                client.closeConnection();
            if (server != null)
                server.closeConnection();
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), errors);
    }

    private static NetworkConfiguration configuration(int port) {
        NetworkConfiguration configuration = new NetworkConfiguration("test", null);
        configuration.init("localhost", "test", port);
        return configuration;
    }

    // The next message of a side, polled until it arrived
    private static String next(Supplier<String> read) {
        long end = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < end) {
            String message = read.get();
            if (message != null)
                return message;
            Thread.onSpinWait();
        }
        return fail("no message in " + TIMEOUT_MS + " ms");
    }

    private void connect() {
        server = new ServerTcp(configuration(0));
        assertEquals(-1, server.getLocalPort(), "no port before it is opened");
        server.tryCreateConnection();
        int port = server.getLocalPort();
        assertTrue(port > 0, "port " + port);

        client = new ClientTcp(configuration(port));
        client.tryCreateConnection();
        assertTrue(client.isConnected());
        // The client connected first: accepted at once
        server.acceptConnection();
        assertTrue(server.hasClient());
    }

    @Test
    void aMessageGoesEachWay() {
        connect();
        assertNull(server.readMessage(), "nothing sent yet");
        assertNull(client.readMessage(), "nothing sent yet");

        client.sendMessage("Bonjour, serveur : é ü 漢");
        assertEquals("Bonjour, serveur : é ü 漢", next(server::readMessage));

        server.sendMessage("Hello client");
        assertEquals("Hello client", next(client::readMessage));
    }

    // Messages sent one after the other arrive one by one, whole, in order, even empty
    @Test
    void theMessagesStayApart() {
        connect();
        client.sendMessage("first");
        client.sendMessage("");
        client.sendMessage("third");
        assertEquals("first", next(server::readMessage));
        assertEquals("", next(server::readMessage));
        assertEquals("third", next(server::readMessage));

        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 20_000; ++i)
            longText.append((char) ('a' + i % 26));
        server.sendMessage(longText.toString());
        assertEquals(longText.toString(), next(client::readMessage));
    }

    @Test
    void closingFreesThePort() {
        connect();
        client.closeConnection();
        assertFalse(client.isConnected());
        server.closeConnection();
        assertFalse(server.hasClient());
        assertEquals(-1, server.getLocalPort());

        // Without a client, the port is closed too
        server.tryCreateConnection();
        assertTrue(server.getLocalPort() > 0);
        server.closeConnection();
        assertEquals(-1, server.getLocalPort());
    }
}
