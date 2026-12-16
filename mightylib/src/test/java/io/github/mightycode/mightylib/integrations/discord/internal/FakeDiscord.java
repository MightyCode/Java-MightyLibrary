package io.github.mightycode.mightylib.integrations.discord.internal;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * A Discord client in memory: listens on its paths, answers the handshake by READY, answers SET_ACTIVITY (or by an
 * ERROR), and keeps every frame received. Thread-safe: the client may run on its own thread.
 */
public final class FakeDiscord implements IDiscordTransport {
    private final List<String> listening = new CopyOnWriteArrayList<>();
    private volatile boolean available = true;
    public volatile boolean answersReady = true;
    public volatile boolean answersActivities = true;
    // The message of the ERROR answered to SET_ACTIVITY, null to accept
    public volatile String refusal;
    // The payload of the CLOSE sent at the handshake instead of READY (wrong application identifier), null for none
    public volatile String closeAtHandshake;
    private final List<DiscordFrames.Frame> received = new CopyOnWriteArrayList<>();
    private volatile Connection current;
    private int opened;

    public FakeDiscord(String... paths) {
        Collections.addAll(listening, paths);
    }

    public static JSONObject json(DiscordFrames.Frame frame) {
        return new JSONObject(frame.payload());
    }

    public void start(String path) { listening.add(path); }

    // Discord quits: the connection closed, nothing listens anymore
    public void quit() {
        listening.clear();
        Connection connection = current;
        if (connection != null)
            connection.closedByDiscord = true;
    }

    public void setAvailable(boolean available) { this.available = available; }

    public synchronized int openedCount() { return opened; }

    public boolean isConnected() {
        Connection connection = current;
        return connection != null && !connection.closedByClient && !connection.closedByDiscord;
    }

    public List<DiscordFrames.Frame> received() { return new ArrayList<>(received); }

    public List<DiscordFrames.Frame> received(int opcode) {
        return received.stream().filter(frame -> frame.opcode() == opcode).collect(Collectors.toList());
    }

    // The SET_ACTIVITY received, their activity (JSONObject.NULL for a clear)
    public List<Object> activities() {
        List<Object> activities = new ArrayList<>();
        for (DiscordFrames.Frame frame : received(DiscordFrames.FRAME)) {
            JSONObject json = json(frame);
            if ("SET_ACTIVITY".equals(json.optString("cmd")))
                activities.add(json.getJSONObject("args").get("activity"));
        }
        return activities;
    }

    public void clearReceived() { received.clear(); }

    // A frame sent by Discord to the client
    public void send(int opcode, String payload) {
        current.toClient(DiscordFrames.encode(opcode, payload));
    }

    @Override
    public String name() { return "fake Discord"; }

    @Override
    public boolean isAvailable() { return available; }

    @Override
    public synchronized IDiscordConnection open(String path) throws IOException {
        if (!listening.contains(path))
            throw new IOException("Nothing listens on " + path);
        ++opened;
        current = new Connection();
        return current;
    }

    private final class Connection implements IDiscordConnection {
        private final ByteArrayOutputStream toClient = new ByteArrayOutputStream();
        private final DiscordFrames.Reader fromClient = new DiscordFrames.Reader();
        private volatile boolean closedByDiscord;
        private volatile boolean closedByClient;

        synchronized void toClient(byte[] bytes) {
            toClient.write(bytes, 0, bytes.length);
        }

        @Override
        public void write(byte[] bytes) throws IOException {
            if (closedByDiscord || closedByClient)
                throw new IOException("Closed");
            List<DiscordFrames.Frame> frames = new ArrayList<>();
            synchronized (this) {
                fromClient.feed(bytes, 0, bytes.length);
                DiscordFrames.Frame frame;
                while ((frame = fromClient.next()) != null)
                    frames.add(frame);
            }
            for (DiscordFrames.Frame frame : frames) {
                received.add(frame);
                answer(frame);
            }
        }

        private void answer(DiscordFrames.Frame frame) {
            if (frame.opcode() == DiscordFrames.HANDSHAKE) {
                if (closeAtHandshake != null) {
                    toClient(DiscordFrames.encode(DiscordFrames.CLOSE, closeAtHandshake));
                } else if (answersReady) {
                    toClient(DiscordFrames.encode(DiscordFrames.FRAME, "{\"cmd\":\"DISPATCH\",\"evt\":\"READY\","
                            + "\"data\":{\"v\":1,\"user\":{\"id\":\"42\",\"username\":\"player\"}}}"));
                }
            } else if (frame.opcode() == DiscordFrames.FRAME && answersActivities) {
                JSONObject command = json(frame);
                JSONObject answer = new JSONObject().put("cmd", command.optString("cmd"))
                        .put("nonce", command.optString("nonce"));
                String message = refusal;
                if (message != null)
                    answer.put("evt", "ERROR").put("data", new JSONObject().put("code", 4000).put("message", message));
                else
                    answer.put("evt", JSONObject.NULL).put("data", new JSONObject());
                toClient(DiscordFrames.encode(DiscordFrames.FRAME, answer.toString()));
            }
        }

        @Override
        public synchronized int read(byte[] buffer) {
            byte[] pending = toClient.toByteArray();
            if (pending.length == 0)
                return closedByDiscord ? -1 : 0;
            int count = Math.min(buffer.length, pending.length);
            System.arraycopy(pending, 0, buffer, 0, count);
            toClient.reset();
            toClient.write(pending, count, pending.length - count);
            return count;
        }

        @Override
        public void close() {
            closedByClient = true;
        }
    }
}
