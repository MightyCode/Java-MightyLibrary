package io.github.mightycode.mightylib.integrations.discord;

import io.github.mightycode.mightylib.integrations.discord.internal.DiscordClient;
import io.github.mightycode.mightylib.integrations.discord.internal.DiscordPaths;
import io.github.mightycode.mightylib.integrations.discord.internal.DiscordTransports;
import io.github.mightycode.mightylib.integrations.discord.internal.IDiscordTransport;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.EngineThreads;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

// The service of DiscordPlugin: a client on its own thread (MightyLibrary-Discord) when the presence runs; otherwise
// (test kit, property off, another engine has it, fallback) the values set are only kept
final class DiscordPresenceService implements IDiscordService {
    static final String THREAD_NAME = "MightyLibrary-Discord";
    // The wait for the thread at the unload: the clear of the activity and the close, with some margin
    static final long STOP_WAIT_MILLIS = DiscordClient.CLOSE_TIMEOUT_MILLIS + 500;

    private final String applicationId;
    // Null when the presence does not run
    private final DiscordClient client;
    private final Thread thread;
    // By the first tick, on the main thread
    private boolean threadStarted;
    // When the presence does not run: its state and why
    private final EDiscordState idleState;
    private final String reason;
    private final Object lock = new Object();
    private DiscordActivity wanted;
    private boolean enabled = true;

    private DiscordPresenceService(String applicationId, DiscordClient client, Thread thread, EDiscordState idleState,
                                   String reason, DiscordActivity startActivity) {
        this.applicationId = applicationId;
        this.client = client;
        this.thread = thread;
        this.idleState = idleState;
        this.reason = reason;
        this.wanted = startActivity;
    }

    static DiscordPresenceService create(Engine engine, String applicationId, DiscordActivity startActivity,
                                         long minIntervalMillis, IDiscordTransport transport,
                                         Supplier<List<String>> paths) {
        String property = System.getProperty(DiscordPlugin.PROPERTY, "on");
        if ("off".equalsIgnoreCase(property) || "false".equalsIgnoreCase(property)) {
            Logger.Info(DiscordPlugin.LOG_CATEGORY, DiscordPlugin.PROPERTY + "=" + property + ": no Discord presence");
            return disabled(applicationId, "property " + DiscordPlugin.PROPERTY + "=" + property, startActivity);
        }
        if (transport == null && MainAccess.engine().isUnderTest(engine)) {
            Logger.Info(DiscordPlugin.LOG_CATEGORY, "Run by the test kit: no Discord presence");
            return disabled(applicationId, "run by the test kit", startActivity);
        }
        if (!MainAccess.engine().claimDiscord(engine)) {
            Logger.Info(DiscordPlugin.LOG_CATEGORY, "Another engine of the process has the Discord presence: none for "
                    + engine.name());
            return disabled(applicationId, "another engine of the process has it", startActivity);
        }

        DiscordClient client = new DiscordClient(applicationId,
                transport == null ? DiscordTransports.current() : transport,
                paths == null ? DiscordPaths::current : paths,
                minIntervalMillis, DiscordClient::monotonicMillis, ProcessHandle.current().pid());
        client.setActivity(startActivity);
        // Started by the first tick: nothing reaches Discord before the options of the player are applied
        Thread thread = EngineThreads.daemon(client::run, THREAD_NAME);
        return new DiscordPresenceService(applicationId, client, thread, null, null, null);
    }

    static DiscordPresenceService disabled(String applicationId, String reason, DiscordActivity startActivity) {
        return new DiscordPresenceService(applicationId, null, null, EDiscordState.DISABLED, reason, startActivity);
    }

    // Tests: a client stepped by the test, without thread nor claim
    static DiscordPresenceService forClient(DiscordClient client) {
        return new DiscordPresenceService(client.applicationId(), client, null, null, null, null);
    }

    // The fallback when the factory failed
    static DiscordPresenceService inert(String applicationId, DiscordActivity startActivity) {
        return new DiscordPresenceService(applicationId, null, null, EDiscordState.UNAVAILABLE,
                "the service failed at its creation", startActivity);
    }

    @Override
    public void setActivity(DiscordActivity activity) {
        if (client != null) {
            client.setActivity(activity);
            return;
        }
        synchronized (lock) {
            wanted = activity;
        }
    }

    @Override
    public DiscordActivity activity() {
        if (client != null)
            return client.activity();
        synchronized (lock) {
            return wanted;
        }
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (client != null) {
            client.setEnabled(enabled);
            return;
        }
        synchronized (lock) {
            this.enabled = enabled;
        }
    }

    @Override
    public boolean isEnabled() {
        if (client != null)
            return client.isEnabled();
        synchronized (lock) {
            return enabled;
        }
    }

    @Override
    public EDiscordState state() {
        return client == null ? idleState : client.state();
    }

    boolean isRunning() {
        return client != null;
    }

    Thread thread() {
        return thread;
    }

    // The first tick comes after the effects of the options and the launch of the first scene: a player who switched the
    // presence off is never connected, and the start activity never shows on the profile
    @Override
    public void update() {
        if (thread == null || threadStarted)
            return;
        threadStarted = true;
        thread.start();
    }

    // The activity cleared and the connection closed, the thread awaited. Nothing to do when no tick started it
    @Override
    public void unload() {
        if (!threadStarted)
            return;
        client.requestStop();
        boolean interrupted = false;
        try {
            thread.join(STOP_WAIT_MILLIS);
        } catch (InterruptedException e) {
            // The stop goes on: noted, the flag set again at the end
            interrupted = true;
            try {
                thread.join(STOP_WAIT_MILLIS);
            } catch (InterruptedException ignored) {
                // Given up: the thread is a daemon
            }
        }
        if (thread.isAlive()) {
            Logger.Warn(DiscordPlugin.LOG_CATEGORY, "The thread of the Discord presence did not stop in "
                    + STOP_WAIT_MILLIS + " ms: interrupted");
            thread.interrupt();
        }
        if (interrupted)
            Thread.currentThread().interrupt();
    }

    // The data of the command discord; the account of the player only there (never logged)
    JSONObject describe() {
        JSONObject data = new JSONObject();
        data.put("state", state().name().toLowerCase(Locale.ROOT));
        data.put("enabled", isEnabled());
        data.put("applicationId", applicationId);
        data.put("running", client != null);
        if (reason != null)
            data.put("reason", reason);
        data.put("unixSocketAvailable", DiscordTransports.isUnixSocketAvailable());
        DiscordActivity activity = activity();
        data.put("wanted", activity == null ? JSONObject.NULL : activity.toJson());
        if (client != null) {
            data.put("transport", client.transport().name());
            data.put("path", client.connectedPath() == null ? JSONObject.NULL : client.connectedPath());
            DiscordActivity shown = client.shown();
            data.put("shown", shown == null ? JSONObject.NULL : shown.toJson());
            long next = client.nextDeadline();
            data.put("nextStepInMs", next < 0 || next == Long.MAX_VALUE ? JSONObject.NULL
                    : Math.max(0, next - client.now()));
            data.put("minIntervalMs", client.minIntervalMillis());
            data.put("sent", client.sendCount());
            data.put("errors", client.errorCount());
            data.put("lastError", client.lastError() == null ? JSONObject.NULL : client.lastError());
            JSONObject user = client.user();
            data.put("user", user == null ? JSONObject.NULL : user);
        }
        return data;
    }
}
