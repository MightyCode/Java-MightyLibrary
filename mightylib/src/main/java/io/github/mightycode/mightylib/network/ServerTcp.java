package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

/**
 * A TCP server of one client: opens the port of its configuration, accepts a client, then exchanges whole text
 * messages with it (the same format as {@link ClientTcp}). Used by one thread at a time.
 */
public final class ServerTcp {
    private final NetworkConfiguration configuration;
    private ServerSocket serverSocket;
    private Socket client;
    private DataInputStream in;
    private DataOutputStream out;

    public ServerTcp(NetworkConfiguration configuration){
        this.configuration = configuration;
    }

    /** Opens the port of the configuration (0: a free port, see {@link #getLocalPort()}); a failure is logged. */
    public void tryCreateConnection(){
        try {
            serverSocket = new ServerSocket(configuration.getPort());
            Logger.Info(Logger.CATEGORY_NETWORK, "Server on port " + serverSocket.getLocalPort());
        } catch (IOException e) {
            serverSocket = null;
            Logger.LogException("Network server can't open the port " + configuration.getPort(), e);
        }
    }

    /**
     * The port the server listens on after {@link #tryCreateConnection()}: the one of the configuration, or the free
     * port obtained for the port 0. -1 before, if the port could not be opened, or once closed.
     */
    public int getLocalPort() {
        return serverSocket == null ? -1 : serverSocket.getLocalPort();
    }

    public boolean hasClient() {
        return client != null;
    }

    /**
     * Waits for a client and accepts it. A client that connected before is accepted at once (the system keeps it
     * waiting): a server and a client of the same thread connect without another thread.
     *
     * @throws IllegalStateException if the port is not open
     */
    public void acceptConnection() {
        if (serverSocket == null)
            throw new IllegalStateException("No port open: tryCreateConnection first, or it failed");

        try {
            client = serverSocket.accept();
            out = MessageFrames.output(client);
            in = MessageFrames.input(client);
        } catch (IOException e) {
            client = null;
            Logger.LogException("Network server can't accept a client", e);
        }
    }

    public void waitForConnection() {
        while (!hasClient()) {
            try {
                // Polled until a client connects (old network code, see later.md)
                //noinspection BusyWait
                Thread.sleep(100);
            } catch (InterruptedException e) {
                // Asked to stop waiting: keep the interrupted state for the caller
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /** Sends a whole message to the client; nothing without a client, a failure is logged. */
    public void sendMessage(String message) {
        if (client == null)
            return;

        try {
            MessageFrames.write(out, message);
        } catch (IOException e) {
            Logger.LogException("Network server can't send a message", e);
        }
    }

    /** The next whole message of the client, null when none has fully arrived yet (or without a client): never blocks. */
    public String readMessage() {
        if (client == null) {
            Logger.Info(Logger.CATEGORY_NETWORK, "Can't read message while connection not initialized");
            return null;
        }

        try {
            return MessageFrames.readIfComplete(in);
        } catch (IOException e) {
            Logger.LogException("Network server can't read a message", e);
            return null;
        }
    }

    /** Closes the client and the port, whichever is open: the server can open its port again. */
    public void closeConnection() {
        try {
            if (client != null)
                client.close();
            if (serverSocket != null)
                serverSocket.close();
        } catch (IOException e) {
            Logger.LogException("Network server can't close the connection", e);
        } finally {
            client = null;
            in = null;
            out = null;
            serverSocket = null;
        }
    }
}
