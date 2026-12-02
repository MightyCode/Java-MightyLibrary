package io.github.mightycode.mightylib.network;

import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;

/**
 * A TCP client: connects to the address and the port of its configuration, then exchanges whole text messages with
 * the server (the same format as {@link ServerTcp}: the length, then the text in UTF-8).
 */
public final class ClientTcp {
    private final NetworkConfiguration configuration;
    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;

    private long lastHeartbeat;
    private static final int HEARTBEAT_INTERVAL_MS = 10000;
    private static final int HEARTBEAT_TIMEOUT_MS = 15000;

    private volatile boolean running = true;

    // Written by the connection thread, read by the engine
    private volatile boolean TryingConnection;

    public ClientTcp(NetworkConfiguration configuration){
        this.configuration = configuration;
    }

    public void tryCreateConnection() {
        try {
            TryingConnection = true;
            open(new Socket(configuration.getAddress(), configuration.getPort()));
            TryingConnection = false;
        } catch (IOException e) {
            TryingConnection = false;
            socket = null;
            Logger.Info(Logger.CATEGORY_NETWORK, "Can't create socket with address : " + configuration.getAddress()
                    + " and port : " + configuration.getPort());
        }
    }

    public boolean isTryingConnection() {
        return TryingConnection;
    }

    // The streams of the messages, with the socket; the socket is closed if they cannot be opened
    private void open(Socket opened) throws IOException {
        try {
            in = MessageFrames.input(opened);
            out = MessageFrames.output(opened);
        } catch (IOException e) {
            in = null;
            out = null;
            try {
                opened.close();
            } catch (IOException closing) {
                e.addSuppressed(closing);
            }
            throw e;
        }
        socket = opened;
    }

    /** Sends a whole message to the server; logged when not connected or when it fails. */
    public void sendMessage(String message) {
        try {
            if (socket != null && socket.isConnected()) {
                MessageFrames.write(out, message);
            } else {
                Logger.Info(Logger.CATEGORY_NETWORK, "Unable to send message: Socket is not connected or is closed.");
            }
        } catch (IOException e) {
            Logger.LogException("Network client can't send a message", e);
        }
    }


    public boolean isConnected() {
        return socket != null && socket.isConnected();
    }

    /**
     * The next whole message of the server, null when none has fully arrived yet (or not connected): never blocks.
     * A connection reset by the network closes the client and gives "Connection lost with the server.". A server
     * that closes its side normally is not seen here (nothing more arrives): only the heartbeat started by
     * {@link #connect()} closes the client, after its time-out.
     */
    public String readMessage() {
        if (socket == null || !socket.isConnected()) {
            Logger.Info(Logger.CATEGORY_NETWORK, "Can't read message while connection not initialized or disconnected");
            return null;
        }

        String message = null;

        try {
            message = MessageFrames.readIfComplete(in);
            if (message != null)
                lastHeartbeat = System.currentTimeMillis();
        } catch (EOFException | SocketException e) {
            Logger.Info(Logger.CATEGORY_NETWORK, "Connection lost with the server. (EOF or SocketException)");
            closeConnection();
            return "Connection lost with the server.";
        } catch (SocketTimeoutException e) {
            Logger.Info(Logger.CATEGORY_NETWORK, "Socket read timed out. Connection may be lost.");
            closeConnection();
            return "Connection lost with the server.";
        } catch (IOException e) {
            Logger.LogException("Network client can't read a message", e);
        }

        return message;
    }

    private void heartbeatLoop() {
        while (running) {
            if (System.currentTimeMillis() - lastHeartbeat > HEARTBEAT_TIMEOUT_MS) {
                Logger.Info(Logger.CATEGORY_NETWORK, "Heartbeat timeout. Closing connection.");
                closeConnection();
            }

            try {
                // Heartbeat period: the loop sends and checks at this rhythm
                //noinspection BusyWait
                Thread.sleep(HEARTBEAT_INTERVAL_MS);
            } catch (InterruptedException e) {
                // Asked to stop: keep the interrupted state for the thread owner
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    public void connect() {
        try {
            open(new Socket(configuration.getAddress(), configuration.getPort()));
            this.socket.setSoTimeout(HEARTBEAT_INTERVAL_MS);
            lastHeartbeat = System.currentTimeMillis(); // Initialize lastHeartbeat at the time of connection
            startDaemon(this::heartbeatLoop, "MightyLibrary-Network-Heartbeat");
            startReading();
        } catch (IOException e) {
            Logger.LogException("Network client can't connect to " + configuration.getAddress() + ":" + configuration.getPort(), e);
        }
    }




    public void closeConnection() {
        running = false; // Stop the heartbeat loop
        TryingConnection = false;
        if (socket == null) {
            Logger.Info(Logger.CATEGORY_NETWORK, "Can't close uncreated connection.");
            return;
        }

        try {
            socket.shutdownInput();
            socket.shutdownOutput();
            socket.close();
            socket = null;
            in = null;
            out = null;
        } catch (IOException e) {
            if (e instanceof SocketException && e.getMessage().equals("Socket is closed")) {
                Logger.Info(Logger.CATEGORY_NETWORK, "Socket was already closed.");
            } else {
                socket = null;
                Logger.LogException("Network client can't close the connection", e);
            }
        }
    }


    public void startReading() {
        startDaemon(() -> {
            while (running) { // Only read messages while running
                readMessage();
            }
        }, "MightyLibrary-Network-Reader");
    }

    // Named for profilers and thread dumps, daemon so it never keeps the program alive
    private static void startDaemon(Runnable loop, String name) {
        EngineThreads.daemon(loop, name).start();
    }
}
