package io.github.mightycode.mightylib.integrations.discord.internal;

import io.github.mightycode.mightylib.integrations.discord.DiscordActivity;
import io.github.mightycode.mightylib.integrations.discord.DiscordPlugin;
import io.github.mightycode.mightylib.integrations.discord.EDiscordState;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The client of the local IPC of Discord. Any thread sets the activity wanted, enables or stops the client; only the
 * thread of the client ({@link #run()}, or the tests through {@link #step(long)}) touches the connection: it connects
 * (candidate paths in their order), shakes hands, sends the last activity wanted once it changed and the minimal
 * interval passed (the changes in between are merged), answers PING, reads the answers (an ERROR of Discord is a
 * WARNING per different message) and tries again with a backoff when Discord is absent (one INFO per absence).
 * An activity left unanswered for {@link #ANSWER_TIMEOUT_MILLIS} closes the connection: a frozen Discord that reads
 * nothing anymore is never written to until the pipe is full (a write on a named pipe would block the thread).
 * At the stop, the activity shown is cleared then the connection closed, within {@link #CLOSE_TIMEOUT_MILLIS}.
 * Never logs the account of the player (the log file may leave in a crash report).
 */
public final class DiscordClient {
    public static final String CATEGORY = DiscordPlugin.LOG_CATEGORY;

    public static final long DEFAULT_MIN_INTERVAL_MILLIS = 4_000;
    public static final long FIRST_RETRY_MILLIS = 2_000;
    public static final long MAX_RETRY_MILLIS = 60_000;
    // Discord answers the handshake at once; without READY by then, the connection is given up
    public static final long HANDSHAKE_TIMEOUT_MILLIS = 5_000;
    // At the stop or the disable: the wait for the answer to the clear of the activity
    public static final long CLOSE_TIMEOUT_MILLIS = 500;
    // Discord answers each SET_ACTIVITY at once; still unanswered by then, the connection is given up
    public static final long ANSWER_TIMEOUT_MILLIS = 10_000;
    // The frames of Discord are read this often while connected (a named pipe can't be waited on)
    public static final long POLL_MILLIS = 100;
    // Disabled: woken by setEnabled, otherwise this long
    static final long IDLE_MILLIS = 60_000;
    // Past this many different messages, Discord's refusals are only counted (command discord), not warned
    static final int MAX_WARNED_MESSAGES = 32;
    private static final long NEVER = Long.MIN_VALUE;

    private enum Phase { IDLE, HANDSHAKE, READY, CLOSING, DISABLED, STOPPED }

    private final String applicationId;
    private final IDiscordTransport transport;
    private final Supplier<List<String>> paths;
    private final long minIntervalMillis;
    private final LongSupplier clock;
    private final long pid;

    // ---- Set by any thread, read by the thread of the client, guarded by lock ----
    private final Object lock = new Object();
    private DiscordActivity wanted;
    private long wantedVersion;
    private boolean enabled = true;
    private boolean stopRequested;
    private boolean woken;

    // ---- The thread of the client only ----
    private Phase phase = Phase.IDLE;
    private IDiscordConnection connection;
    private final DiscordFrames.Reader reader = new DiscordFrames.Reader();
    private final byte[] readBuffer = new byte[4096];
    private long nextAttempt = NEVER;
    private long backoff;
    private long handshakeDeadline;
    private long closeDeadline;
    private String clearNonce;
    private boolean clearAnswered;
    private long sentVersion = -1;
    private long lastSendAt = NEVER;
    private long nonceCounter;
    // The nonce of the last SET_ACTIVITY sent and the time of the oldest one still unanswered (NEVER: all answered);
    // Discord answers in order, so the answer to the last one answers them all
    private String lastNonce;
    private long unansweredSince = NEVER;
    private boolean absenceLogged;
    private boolean transportMissingLogged;
    private final Set<String> warnedMessages = new HashSet<>();

    // ---- Written by the thread of the client, read by any thread (command discord) ----
    private volatile EDiscordState state = EDiscordState.CONNECTING;
    private volatile String connectedPath;
    private volatile DiscordActivity shown;
    private volatile long nextDeadline;
    private final AtomicInteger sendCount = new AtomicInteger();
    private final AtomicInteger errorCount = new AtomicInteger();
    private volatile String lastError;
    private volatile JSONObject user;

    /**
     * @param paths the candidate paths, asked again at each attempt (Discord may start later in another folder)
     * @param clock milliseconds of a monotonic clock
     */
    public DiscordClient(String applicationId, IDiscordTransport transport, Supplier<List<String>> paths,
                         long minIntervalMillis, LongSupplier clock, long pid) {
        this.applicationId = Objects.requireNonNull(applicationId, "applicationId");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.paths = Objects.requireNonNull(paths, "paths");
        if (minIntervalMillis < 0)
            throw new IllegalArgumentException("Negative minimal interval " + minIntervalMillis);
        this.minIntervalMillis = minIntervalMillis;
        this.clock = Objects.requireNonNull(clock, "clock");
        this.pid = pid;
    }

    /** The milliseconds of {@link System#nanoTime()}. */
    public static long monotonicMillis() {
        return System.nanoTime() / 1_000_000L;
    }

    // ---- Any thread ----

    /** The activity wanted, sent by the thread of the client; null clears it. Never blocks. */
    public void setActivity(DiscordActivity activity) {
        synchronized (lock) {
            if (Objects.equals(activity, wanted))
                return;
            wanted = activity;
            ++wantedVersion;
            wake();
        }
    }

    public DiscordActivity activity() {
        synchronized (lock) {
            return wanted;
        }
    }

    /** False clears the activity shown and closes the connection; true opens it again. Never blocks. */
    public void setEnabled(boolean enabled) {
        synchronized (lock) {
            if (this.enabled == enabled)
                return;
            this.enabled = enabled;
            wake();
        }
    }

    public boolean isEnabled() {
        synchronized (lock) {
            return enabled;
        }
    }

    /** Asks the thread of the client to clear the activity, close and end. Never blocks. */
    public void requestStop() {
        synchronized (lock) {
            stopRequested = true;
            wake();
        }
    }

    public EDiscordState state() { return state; }

    // The path connected to, null when not connected
    public String connectedPath() { return connectedPath; }

    // The activity Discord shows (the last one sent on this connection), null when none
    public DiscordActivity shown() { return shown; }

    // The time of the clock when the thread of the client works again
    public long nextDeadline() { return nextDeadline; }

    public int sendCount() { return sendCount.get(); }

    public int errorCount() { return errorCount.get(); }

    // The message of the last ERROR answered by Discord, null when none
    public String lastError() { return lastError; }

    // The account of the player given by READY (id, username, global_name), null before; never to log
    public JSONObject user() { return user; }

    public String applicationId() { return applicationId; }

    public IDiscordTransport transport() { return transport; }

    public long minIntervalMillis() { return minIntervalMillis; }

    public long now() { return clock.getAsLong(); }

    private void wake() {
        woken = true;
        lock.notifyAll();
    }

    // ---- Thread of the client ----

    /**
     * The loop of the thread of the client: steps, then waits until the next deadline or a change, until stopped.
     * An interruption closes the connection at once and ends the loop (flag kept).
     */
    public void run() {
        try {
            while (true) {
                long next = step(clock.getAsLong());
                if (next < 0)
                    return;
                synchronized (lock) {
                    while (!woken) {
                        long wait = next - clock.getAsLong();
                        if (wait <= 0)
                            break;
                        lock.wait(wait);
                    }
                    woken = false;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            closeConnection();
            phase = Phase.STOPPED;
            state = EDiscordState.DISABLED;
        }
    }

    /**
     * One step of the client at the time {@code now} of its clock: reads what arrived, then connects, sends or closes
     * as needed. Returns the time of the next step, or -1 once stopped.
     */
    public long step(long now) {
        long next = doStep(now);
        nextDeadline = next;
        return next;
    }

    private long doStep(long now) {
        if (phase == Phase.STOPPED)
            return -1;

        boolean on;
        boolean stop;
        DiscordActivity activity;
        long version;
        synchronized (lock) {
            on = enabled;
            stop = stopRequested;
            activity = wanted;
            version = wantedVersion;
        }

        if (connection != null)
            receive(now);

        if (stop || !on)
            return close(now, stop);

        switch (phase) {
            case DISABLED:
                // Enabled again: at once, as at the start
                phase = Phase.IDLE;
                nextAttempt = NEVER;
                backoff = 0;
                absenceLogged = false;
                state = EDiscordState.CONNECTING;
                return connect(now);
            case IDLE:
                if (nextAttempt != NEVER && now < nextAttempt)
                    return nextAttempt;
                return connect(now);
            case HANDSHAKE:
                if (now >= handshakeDeadline) {
                    lost(now, "Discord did not answer the handshake");
                    return nextAttempt;
                }
                return Math.min(handshakeDeadline, now + POLL_MILLIS);
            case CLOSING:
                // Enabled again while closing: the connection is kept, the activity wanted sent again
                phase = Phase.READY;
                state = EDiscordState.CONNECTED;
                sentVersion = -1;
                return sendIfDue(now, activity, version);
            case READY:
                if (unansweredSince != NEVER && now >= unansweredSince + ANSWER_TIMEOUT_MILLIS) {
                    lost(now, "Discord did not answer an activity in " + ANSWER_TIMEOUT_MILLIS + " ms");
                    return nextAttempt;
                }
                return sendIfDue(now, activity, version);
            default:
                return -1;
        }
    }

    private long connect(long now) {
        if (!transport.isAvailable()) {
            if (!transportMissingLogged) {
                transportMissingLogged = true;
                Logger.Info(CATEGORY, "No " + transport.name() + " on this system (Java 16 or later is needed): no "
                        + "Discord presence");
            }
            state = EDiscordState.UNAVAILABLE;
            nextAttempt = Long.MAX_VALUE;
            return now + IDLE_MILLIS;
        }

        List<String> candidates = paths.get();
        for (String path : candidates) {
            IDiscordConnection opened;
            try {
                opened = transport.open(path);
            } catch (IOException e) {
                continue;
            }
            JSONObject handshake = new JSONObject().put("v", 1).put("client_id", applicationId);
            try {
                opened.write(DiscordFrames.encode(DiscordFrames.HANDSHAKE, handshake.toString()));
            } catch (IOException e) {
                opened.close();
                continue;
            }
            connection = opened;
            connectedPath = path;
            reader.clear();
            phase = Phase.HANDSHAKE;
            handshakeDeadline = now + HANDSHAKE_TIMEOUT_MILLIS;
            state = EDiscordState.CONNECTING;
            return now + POLL_MILLIS;
        }

        unavailable(now, "Discord is not running (" + candidates.size() + " paths tried)");
        return nextAttempt;
    }

    private long sendIfDue(long now, DiscordActivity activity, long version) {
        if (version == sentVersion)
            return now + POLL_MILLIS;
        if (activity == null && shown == null) {
            // Nothing shown, nothing to clear
            sentVersion = version;
            return now + POLL_MILLIS;
        }
        if (lastSendAt != NEVER && now < lastSendAt + minIntervalMillis)
            return Math.min(lastSendAt + minIntervalMillis, now + POLL_MILLIS);

        if (!sendActivity(now, activity))
            return nextAttempt;
        sentVersion = version;
        return now + POLL_MILLIS;
    }

    // Sends SET_ACTIVITY (null clears); false when the connection was lost
    private boolean sendActivity(long now, DiscordActivity activity) {
        String nonce = nextNonce();
        JSONObject args = new JSONObject().put("pid", pid)
                .put("activity", activity == null ? JSONObject.NULL : activity.toJson());
        JSONObject command = new JSONObject().put("cmd", "SET_ACTIVITY").put("args", args).put("nonce", nonce);
        try {
            connection.write(DiscordFrames.encode(DiscordFrames.FRAME, command.toString()));
        } catch (IOException e) {
            lost(now, "Discord closed the connection");
            return false;
        }
        shown = activity;
        lastSendAt = now;
        lastNonce = nonce;
        if (unansweredSince == NEVER)
            unansweredSince = now;
        sendCount.incrementAndGet();
        if (activity == null)
            clearNonce = nonce;
        return true;
    }

    private String nextNonce() {
        return "mightylib-" + ++nonceCounter;
    }

    // The stop or the disable: the activity shown cleared (its answer awaited until the deadline), then CLOSE
    private long close(long now, boolean stop) {
        if (phase == Phase.READY && shown != null) {
            clearAnswered = false;
            if (sendActivity(now, null)) {
                phase = Phase.CLOSING;
                closeDeadline = now + CLOSE_TIMEOUT_MILLIS;
                return Math.min(closeDeadline, now + POLL_MILLIS / 4);
            }
        }
        if (phase == Phase.CLOSING && connection != null && !clearAnswered && now < closeDeadline)
            return Math.min(closeDeadline, now + POLL_MILLIS / 4);

        if (connection != null) {
            try {
                connection.write(DiscordFrames.encode(DiscordFrames.CLOSE, "{}"));
            } catch (IOException ignored) {
                // Closed anyway just after
            }
            closeConnection();
        }
        state = EDiscordState.DISABLED;
        if (stop) {
            phase = Phase.STOPPED;
            return -1;
        }
        phase = Phase.DISABLED;
        return now + IDLE_MILLIS;
    }

    private void receive(long now) {
        try {
            int count;
            while ((count = connection.read(readBuffer)) > 0)
                reader.feed(readBuffer, 0, count);
            if (count < 0) {
                lost(now, "Discord closed the connection");
                return;
            }
        } catch (IOException e) {
            lost(now, "Discord closed the connection");
            return;
        }

        try {
            DiscordFrames.Frame frame;
            while (connection != null && (frame = reader.next()) != null)
                handle(now, frame);
        } catch (IOException | JSONException e) {
            Logger.Warn(CATEGORY, "Unreadable frame from Discord, connection closed: " + e.getMessage());
            lost(now, null);
        }
    }

    private void handle(long now, DiscordFrames.Frame frame) throws IOException {
        switch (frame.opcode()) {
            case DiscordFrames.PING:
                try {
                    connection.write(DiscordFrames.encode(DiscordFrames.PONG, frame.payload()));
                } catch (IOException e) {
                    lost(now, "Discord closed the connection");
                }
                return;
            case DiscordFrames.CLOSE:
                closedByDiscord(now, frame.payload());
                return;
            case DiscordFrames.FRAME:
                handleMessage(new JSONObject(frame.payload()));
                return;
            default:
                // HANDSHAKE, PONG: nothing to do
        }
    }

    private void closedByDiscord(long now, String payload) {
        String message = null;
        try {
            JSONObject json = new JSONObject(payload);
            message = json.optString("message", null);
            if (message != null && json.has("code"))
                message += " (code " + json.opt("code") + ")";
        } catch (JSONException ignored) {
            // No reason given
        }
        // Refused at the handshake: a wrong application identifier, a data error of the game
        if (phase == Phase.HANDSHAKE && message != null && warnOnce(message))
            Logger.Warn(CATEGORY, "Discord refused the connection: " + message);
        lost(now, "Discord closed the connection");
    }

    private void handleMessage(JSONObject message) {
        String cmd = message.optString("cmd");
        String evt = message.optString("evt", null);
        if ("DISPATCH".equals(cmd) && "READY".equals(evt)) {
            JSONObject data = message.optJSONObject("data");
            JSONObject account = data == null ? null : data.optJSONObject("user");
            user = account == null ? null : copyUser(account);
            phase = Phase.READY;
            state = EDiscordState.CONNECTED;
            backoff = 0;
            nextAttempt = NEVER;
            absenceLogged = false;
            // Discord shows nothing for this new connection: the activity wanted is sent at once
            sentVersion = -1;
            lastSendAt = NEVER;
            Logger.Info(CATEGORY, "Connected to Discord (" + connectedPath + ")");
            return;
        }

        String nonce = message.optString("nonce", null);
        if (nonce == null)
            return;
        if (nonce.equals(clearNonce))
            clearAnswered = true;
        if (nonce.equals(lastNonce))
            unansweredSince = NEVER;
        if ("ERROR".equals(evt)) {
            errorCount.incrementAndGet();
            JSONObject data = message.optJSONObject("data");
            String error = data == null ? message.toString() : data.optString("message", data.toString());
            lastError = error;
            if (warnOnce(error))
                Logger.Warn(CATEGORY, "Discord refused the activity: " + error);
        }
    }

    private static JSONObject copyUser(JSONObject account) {
        JSONObject copy = new JSONObject();
        for (String key : new String[]{"id", "username", "global_name", "discriminator"}) {
            if (account.has(key))
                copy.put(key, account.get(key));
        }
        return copy;
    }

    private boolean warnOnce(String message) {
        if (warnedMessages.size() >= MAX_WARNED_MESSAGES)
            return false;
        return warnedMessages.add(message);
    }

    // The connection is gone: tried again after the backoff (reason null: already reported)
    private void lost(long now, String reason) {
        closeConnection();
        unavailable(now, reason);
    }

    private void unavailable(long now, String reason) {
        phase = Phase.IDLE;
        state = EDiscordState.UNAVAILABLE;
        backoff = backoff == 0 ? FIRST_RETRY_MILLIS : Math.min(backoff * 2, MAX_RETRY_MILLIS);
        nextAttempt = now + backoff;
        if (!absenceLogged) {
            absenceLogged = true;
            if (reason != null)
                Logger.Info(CATEGORY, reason + ": no presence until it is back, tried again in the background");
        }
    }

    private void closeConnection() {
        if (connection != null)
            connection.close();
        connection = null;
        connectedPath = null;
        shown = null;
        clearNonce = null;
        lastNonce = null;
        unansweredSince = NEVER;
        reader.clear();
    }
}
